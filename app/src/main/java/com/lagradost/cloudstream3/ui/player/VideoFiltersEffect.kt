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
 * Applies all six AniZen video filters in one GL pass.
 *
 * [settings] is read on every frame, so moving a slider only changes uniforms;
 * the effect pipeline is built once and never rebuilt for value changes.
 */
class VideoFiltersEffect : GlEffect {
    @Volatile
    var settings: VideoFilterSettings = VideoFilterSettings()

    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram =
        // HDR frames are linear BT.2020; the SDR maths would clip them, so pass them through.
        FiltersShaderProgram({ settings }, isPassThrough = useHdr, highPrecision = useHdr)
}

private class FiltersShaderProgram(
    private val settings: () -> VideoFilterSettings,
    isPassThrough: Boolean,
    highPrecision: Boolean,
) : BaseGlShaderProgram(highPrecision, /* texturePoolCapacity= */ 1) {
    private val glProgram = try {
        GlProgram(
            VERTEX_SHADER,
            if (isPassThrough) COPY_FRAGMENT_SHADER else FILTERS_FRAGMENT_SHADER,
        )
    } catch (e: GlUtil.GlException) {
        throw VideoFrameProcessingException(e)
    }

    private var texelWidth = 0f
    private var texelHeight = 0f
    private val passThrough = isPassThrough

    init {
        glProgram.setBufferAttribute(
            "aFramePosition",
            GlUtil.getNormalizedCoordinateBounds(),
            GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE,
        )
        val identity = GlUtil.create4x4IdentityMatrix()
        glProgram.setFloatsUniform("uTransformationMatrix", identity)
        glProgram.setFloatsUniform("uTexTransformationMatrix", identity)
    }

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        texelWidth = 1f / inputWidth
        texelHeight = 1f / inputHeight
        return Size(inputWidth, inputHeight)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        try {
            glProgram.use()
            glProgram.setSamplerTexIdUniform("uTexSampler", inputTexId, /* texUnitIndex= */ 0)
            if (!passThrough) {
                val current = settings()
                glProgram.setFloatUniform("uTexelWidth", texelWidth)
                glProgram.setFloatUniform("uTexelHeight", texelHeight)
                glProgram.setFloatUniform("uBrightness", current.brightness / 200f)
                glProgram.setFloatUniform("uContrast", 1f + current.contrast / 100f)
                glProgram.setFloatUniform("uSaturation", 1f + current.saturation / 100f)
                glProgram.setFloatUniform("uGamma", Math.pow(2.0, -current.gamma / 50.0).toFloat())
                glProgram.setFloatUniform("uHue", current.hue * Math.PI.toFloat() / 100f)
                glProgram.setFloatUniform("uSharpen", current.sharpen / 5f)
            }
            glProgram.bindAttributesAndUniforms()
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, /* first= */ 0, /* count= */ 4)
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e)
        }
    }

    override fun release() {
        super.release()
        try {
            glProgram.delete()
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e)
        }
    }

    private companion object {
        const val VERTEX_SHADER = """#version 100
            attribute vec4 aFramePosition;
            uniform mat4 uTransformationMatrix;
            uniform mat4 uTexTransformationMatrix;
            varying vec2 vTexSamplingCoord;
            void main() {
              gl_Position = uTransformationMatrix * aFramePosition;
              vec4 texturePosition = vec4(aFramePosition.x * 0.5 + 0.5,
                                          aFramePosition.y * 0.5 + 0.5, 0.0, 1.0);
              vTexSamplingCoord = (uTexTransformationMatrix * texturePosition).xy;
            }
        """

        const val COPY_FRAGMENT_SHADER = """#version 100
            precision highp float;
            uniform sampler2D uTexSampler;
            varying vec2 vTexSamplingCoord;
            void main() { gl_FragColor = texture2D(uTexSampler, vTexSamplingCoord); }
        """

        const val FILTERS_FRAGMENT_SHADER = """#version 100
            precision mediump float;
            uniform sampler2D uTexSampler;
            uniform float uTexelWidth;
            uniform float uTexelHeight;
            uniform float uBrightness;
            uniform float uContrast;
            uniform float uSaturation;
            uniform float uGamma;
            uniform float uHue;
            uniform float uSharpen;
            varying vec2 vTexSamplingCoord;

            vec3 hueRotate(vec3 color, float angle) {
              const vec3 k = vec3(0.57735027);
              float c = cos(angle);
              return color * c + cross(k, color) * sin(angle)
                     + k * dot(k, color) * (1.0 - c);
            }

            void main() {
              vec3 color = texture2D(uTexSampler, vTexSamplingCoord).rgb;
              if (abs(uSharpen) > 0.001) {
                vec3 blur = texture2D(uTexSampler,
                    vTexSamplingCoord + vec2(uTexelWidth, 0.0)).rgb
                  + texture2D(uTexSampler,
                    vTexSamplingCoord - vec2(uTexelWidth, 0.0)).rgb
                  + texture2D(uTexSampler,
                    vTexSamplingCoord + vec2(0.0, uTexelHeight)).rgb
                  + texture2D(uTexSampler,
                    vTexSamplingCoord - vec2(0.0, uTexelHeight)).rgb;
                blur *= 0.25;
                color += uSharpen * (color - blur);
              }
              color = hueRotate(color, uHue);
              float luma = dot(color, vec3(0.2126, 0.7152, 0.0722));
              color = mix(vec3(luma), color, uSaturation);
              color = (color - 0.5) * uContrast + 0.5 + uBrightness;
              color = pow(clamp(color, 0.0, 1.0), vec3(uGamma));
              gl_FragColor = vec4(color, 1.0);
            }
        """
    }
}
