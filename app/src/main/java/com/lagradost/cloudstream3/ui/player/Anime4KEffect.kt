package com.lagradost.cloudstream3.ui.player

import android.content.Context
import android.opengl.GLES20
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram

/**
 * Anime4K upscaling for ExoPlayer: runs the mpv shader chain as a sequence of
 * RGBA16F framebuffer passes and writes the last pass straight to Media3's
 * output texture. HDR frames pass through untouched.
 */
class Anime4KEffect : GlEffect {
    @Volatile
    var settings: Anime4KSettings = Anime4KSettings()

    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram =
        Anime4KShaderProgram(
            settings = { settings },
            loadShader = { name ->
                try {
                    context.assets.open("anime4k/$name").bufferedReader().use { it.readText() }
                } catch (e: Exception) {
                    null
                }
            },
            hdrPassThrough = useHdr,
            highPrecision = useHdr,
        )
}

private class Anime4KShaderProgram(
    private val settings: () -> Anime4KSettings,
    private val loadShader: (String) -> String?,
    private val hdrPassThrough: Boolean,
    highPrecision: Boolean,
) : BaseGlShaderProgram(highPrecision, /* texturePoolCapacity= */ 1) {
    private val copyProgram: GlProgram = try {
        GlProgram(VERTEX_SHADER, COPY_FRAGMENT_SHADER).apply {
            setBufferAttribute(
                "aFramePosition",
                GlUtil.getNormalizedCoordinateBounds(),
                GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE,
            )
            setFloatsUniform("uTransformationMatrix", GlUtil.create4x4IdentityMatrix())
        }
    } catch (e: GlUtil.GlException) {
        throw VideoFrameProcessingException(e)
    }

    private var plan: Anime4KPlan? = null
    private val programs = ArrayList<GlProgram>()
    private val slotTextures = ArrayList<Int>()
    private val slotFramebuffers = ArrayList<Int>()

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        releasePlan()
        val fallback = Size(inputWidth, inputHeight)
        if (hdrPassThrough || inputWidth <= 0 || inputHeight <= 0) return fallback
        val current = settings()
        if (!current.isActive) return fallback

        val passes = try {
            loadAnime4KChain(current.mode, current.quality, loadShader)
        } catch (e: Exception) {
            null
        } ?: return fallback

        val maxTextureSize = glLimit(GLES20.GL_MAX_TEXTURE_SIZE, 2048)
        val maxTextureUnits = glLimit(GLES20.GL_MAX_TEXTURE_IMAGE_UNITS, 8)
        // Prefer a full 2x upscale; fall back to the in-place 1x chain, then pass-through.
        for (scale in intArrayOf(2, 1)) {
            val candidate = try {
                buildAnime4KPlan(
                    orderedPasses = passes,
                    inputWidth = inputWidth,
                    inputHeight = inputHeight,
                    scale = scale,
                    maxTextureSize = maxTextureSize,
                    maxTextureUnits = maxTextureUnits,
                )
            } catch (e: Exception) {
                null
            } ?: continue
            if (applyPlan(candidate)) {
                return Size(candidate.outputWidth, candidate.outputHeight)
            }
        }
        return fallback
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        try {
            val activePlan = plan
            if (activePlan == null) {
                drawCopy(inputTexId)
            } else {
                drawPlan(activePlan, inputTexId)
            }
            GlUtil.checkGlError()
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e)
        }
    }

    override fun release() {
        releasePlan()
        try {
            copyProgram.delete()
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e)
        } finally {
            super.release()
        }
    }

    private fun drawCopy(inputTexId: Int) {
        copyProgram.use()
        copyProgram.setSamplerTexIdUniform("uTexSampler", inputTexId, /* texUnitIndex= */ 0)
        copyProgram.bindAttributesAndUniforms()
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, /* first= */ 0, /* count= */ 4)
    }

    private fun drawPlan(activePlan: Anime4KPlan, inputTexId: Int) {
        val boundFramebuffer = IntArray(1)
        GLES20.glGetIntegerv(GLES20.GL_FRAMEBUFFER_BINDING, boundFramebuffer, 0)
        val outputFramebuffer = boundFramebuffer[0]
        val lastIndex = activePlan.passes.size - 1
        for ((index, pass) in activePlan.passes.withIndex()) {
            if (index == lastIndex) {
                GlUtil.focusFramebufferUsingCurrentContext(
                    outputFramebuffer,
                    activePlan.outputWidth,
                    activePlan.outputHeight,
                )
            } else {
                GlUtil.focusFramebufferUsingCurrentContext(
                    slotFramebuffers[pass.outSlot],
                    pass.targetWidth,
                    pass.targetHeight,
                )
            }
            val program = programs[index]
            program.use()
            for ((unit, input) in pass.inputs.withIndex()) {
                val textureId = if (input.sourceSlot < 0) inputTexId else slotTextures[input.sourceSlot]
                program.setSamplerTexIdUniform("uTex_$unit", textureId, unit)
                program.setFloatsUniformIfPresent(
                    "uSize_$unit",
                    floatArrayOf(input.width.toFloat(), input.height.toFloat()),
                )
                program.setFloatsUniformIfPresent(
                    "uPt_$unit",
                    floatArrayOf(1f / input.width, 1f / input.height),
                )
            }
            program.bindAttributesAndUniforms()
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, /* first= */ 0, /* count= */ 4)
        }
    }

    private fun applyPlan(candidate: Anime4KPlan): Boolean {
        val createdPrograms = ArrayList<GlProgram>()
        val createdTextures = ArrayList<Int>()
        val createdFramebuffers = ArrayList<Int>()
        try {
            for (slot in candidate.slots) {
                val textureId = GlUtil.createTexture(slot.width, slot.height, /* useHighPrecisionColorComponents= */ true)
                createdTextures.add(textureId)
                val framebufferId = GlUtil.createFboForTexture(textureId)
                createdFramebuffers.add(framebufferId)
                // createFboForTexture binds the new FBO; half-float rendering is not universal.
                val status = GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER)
                if (status != GLES20.GL_FRAMEBUFFER_COMPLETE) {
                    throw GlUtil.GlException(
                        "Anime4K framebuffer is incomplete: 0x" + Integer.toHexString(status),
                    )
                }
                GlUtil.checkGlError()
            }
            val bounds = GlUtil.getNormalizedCoordinateBounds()
            val identity = GlUtil.create4x4IdentityMatrix()
            for (pass in candidate.passes) {
                val program = GlProgram(VERTEX_SHADER, pass.fragmentShader)
                createdPrograms.add(program)
                program.setBufferAttribute(
                    "aFramePosition",
                    bounds,
                    GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE,
                )
                program.setFloatsUniform("uTransformationMatrix", identity)
            }
            GlUtil.checkGlError()
            plan = candidate
            programs.addAll(createdPrograms)
            slotTextures.addAll(createdTextures)
            slotFramebuffers.addAll(createdFramebuffers)
            return true
        } catch (e: Exception) {
            for (program in createdPrograms) {
                try {
                    program.delete()
                } catch (ignored: Exception) {
                }
            }
            for (framebuffer in createdFramebuffers) {
                try {
                    GlUtil.deleteFbo(framebuffer)
                } catch (ignored: Exception) {
                }
            }
            for (texture in createdTextures) {
                try {
                    GlUtil.deleteTexture(texture)
                } catch (ignored: Exception) {
                }
            }
            while (GLES20.glGetError() != GLES20.GL_NO_ERROR) {
                // Drain errors left by the unsupported format or failed compile.
            }
            return false
        }
    }

    private fun releasePlan() {
        plan = null
        for (program in programs) {
            try {
                program.delete()
            } catch (ignored: Exception) {
            }
        }
        programs.clear()
        for (framebuffer in slotFramebuffers) {
            try {
                GlUtil.deleteFbo(framebuffer)
            } catch (ignored: Exception) {
            }
        }
        slotFramebuffers.clear()
        for (texture in slotTextures) {
            try {
                GlUtil.deleteTexture(texture)
            } catch (ignored: Exception) {
            }
        }
        slotTextures.clear()
    }

    private fun glLimit(name: Int, fallback: Int): Int {
        val value = IntArray(1)
        GLES20.glGetIntegerv(name, value, 0)
        return if (value[0] > 0) value[0] else fallback
    }

    private companion object {
        const val VERTEX_SHADER = """#version 100
            attribute vec4 aFramePosition;
            uniform mat4 uTransformationMatrix;
            varying vec2 vTexSamplingCoord;
            void main() {
              gl_Position = uTransformationMatrix * aFramePosition;
              vTexSamplingCoord = aFramePosition.xy * 0.5 + 0.5;
            }
        """

        const val COPY_FRAGMENT_SHADER = """#version 100
            #ifdef GL_FRAGMENT_PRECISION_HIGH
            precision highp float;
            #else
            precision mediump float;
            #endif
            uniform sampler2D uTexSampler;
            varying vec2 vTexSamplingCoord;
            void main() { gl_FragColor = texture2D(uTexSampler, vTexSamplingCoord); }
        """
    }
}
