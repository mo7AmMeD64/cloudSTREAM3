package com.lagradost.cloudstream3.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Anime4KPlanTest {
    private val assetDir: File by lazy {
        listOf(File("src/main/assets/anime4k"), File("app/src/main/assets/anime4k"))
            .firstOrNull { it.isDirectory }
            ?: error("anime4k assets not found")
    }

    private val sources: Map<String, String> by lazy {
        assetDir.listFiles().orEmpty()
            .filter { it.extension == "glsl" }
            .associate { it.name to it.readText() }
    }

    private fun load(name: String): String? = sources[name]

    private fun chain(mode: Anime4KMode, quality: Anime4KQuality): List<Anime4KPassInfo> =
        requireNotNull(loadAnime4KChain(mode, quality, ::load))

    private fun plan(
        mode: Anime4KMode,
        quality: Anime4KQuality,
        width: Int,
        height: Int,
        scale: Int,
        maxTextureSize: Int = 16384,
        maxTextureUnits: Int = 16,
    ): Anime4KPlan? = buildAnime4KPlan(
        orderedPasses = chain(mode, quality),
        inputWidth = width,
        inputHeight = height,
        scale = scale,
        maxTextureSize = maxTextureSize,
        maxTextureUnits = maxTextureUnits,
    )

    @Test
    fun settingsDefaultsMatchAniZen() {
        val defaults = Anime4KSettings()
        assertFalse(defaults.enabled)
        assertEquals(Anime4KMode.OFF, defaults.mode)
        assertEquals(Anime4KQuality.BALANCED, defaults.quality)
        assertFalse(defaults.isActive)
        assertTrue(defaults.copy(enabled = true, mode = Anime4KMode.A).isActive)
        assertFalse(defaults.copy(enabled = true, mode = Anime4KMode.OFF).isActive)
        assertEquals("A+", Anime4KMode.A_PLUS.label)
        assertEquals("S", Anime4KQuality.FAST.suffix)
        assertEquals("M", Anime4KQuality.BALANCED.suffix)
        assertEquals("L", Anime4KQuality.HIGH.suffix)
    }

    @Test
    fun chainFilesMatchAniZen() {
        assertEquals(
            listOf(
                "Anime4K_Clamp_Highlights.glsl",
                "Anime4K_Restore_CNN_L.glsl",
                "Anime4K_Upscale_CNN_x2_L.glsl",
                "Anime4K_AutoDownscalePre_x2.glsl",
                "Anime4K_Upscale_CNN_x2_L.glsl",
            ),
            anime4KChainFiles(Anime4KMode.A, Anime4KQuality.HIGH),
        )
        assertEquals(
            "Anime4K_Upscale_CNN_x2_M.glsl",
            anime4KChainFiles(Anime4KMode.C_PLUS, Anime4KQuality.BALANCED).last(),
        )
        assertTrue(anime4KChainFiles(Anime4KMode.OFF, Anime4KQuality.FAST).isEmpty())
    }

    @Test
    fun allShadersParse() {
        assertEquals(14, sources.size)
        assertEquals(94, sources.values.sumOf { parseAnime4KShader(it).size })
    }

    @Test
    fun planCountsAndMemoryMatchTheReferenceSimulation() {
        val aS = requireNotNull(plan(Anime4KMode.A, Anime4KQuality.FAST, 1920, 1080, 2))
        assertEquals(12, aS.passes.size)
        assertEquals(5, aS.slots.size)
        assertEquals(165_888_000L, aS.totalBytes)
        assertEquals(3840, aS.outputWidth)
        assertEquals(2160, aS.outputHeight)

        val aM = requireNotNull(plan(Anime4KMode.A, Anime4KQuality.BALANCED, 1920, 1080, 2))
        assertEquals(20, aM.passes.size)
        assertEquals(11, aM.slots.size)
        assertEquals(265_420_800L, aM.totalBytes)

        val cM = requireNotNull(plan(Anime4KMode.C, Anime4KQuality.BALANCED, 1920, 1080, 1))
        assertEquals(3, cM.passes.size)
        assertEquals(2, cM.slots.size)
        assertEquals(41_472_000L, cM.totalBytes)
        assertEquals(1920, cM.outputWidth)
        assertEquals(1080, cM.outputHeight)
    }

    @Test
    fun overBudgetTwoTimesPlanIsRejectedAndOneTimePlanFits() {
        assertNull(plan(Anime4KMode.A_PLUS, Anime4KQuality.FAST, 1920, 1080, 2))
        assertNull(plan(Anime4KMode.C_PLUS, Anime4KQuality.FAST, 1920, 1080, 2))
        val plus = requireNotNull(plan(Anime4KMode.A_PLUS, Anime4KQuality.FAST, 1920, 1080, 1))
        assertEquals(11, plus.passes.size)
        assertEquals(4, plus.slots.size)
        assertEquals(74_649_600L, plus.totalBytes)
        assertTrue(plus.totalBytes <= ANIME4K_MEMORY_BUDGET_BYTES)
    }

    @Test
    fun glLimitsRejectUnsupportedPlans() {
        assertNull(plan(Anime4KMode.A, Anime4KQuality.FAST, 1920, 1080, 2, maxTextureSize = 2048))
        assertNull(plan(Anime4KMode.A, Anime4KQuality.BALANCED, 1280, 720, 2, maxTextureUnits = 4))
        assertNotNull(plan(Anime4KMode.A, Anime4KQuality.BALANCED, 1280, 720, 2, maxTextureUnits = 8))
    }

    @Test
    fun generatedShaderReplacesDynamicIndexing() {
        val aS = requireNotNull(plan(Anime4KMode.A, Anime4KQuality.FAST, 1920, 1080, 2))
        val depthPass = aS.passes.firstOrNull {
            it.fragmentShader.contains("a4k_comp(conv2d_last_tf_tex(")
        }
        assertNotNull(depthPass)
        val shader = depthPass!!.fragmentShader
        assertTrue(
            shader.contains(
                "float c0 = a4k_comp(conv2d_last_tf_tex((vec2(0.5) - f0) * " +
                    "conv2d_last_tf_pt + conv2d_last_tf_pos), i0.y * 2 + i0.x);",
            ),
        )
        assertFalse(Regex("""\)\[i\d+\.y \* 2 \+ i\d+\.x]""").containsMatchIn(shader))
        assertTrue(shader.contains("#define MAIN_texOff(off) MAIN_tex(MAIN_pos + MAIN_pt * vec2(off))"))
        assertTrue(shader.contains("void main() { gl_FragColor = hook(); }"))
        assertEquals(1, shader.lines().count { it.trim() == "precision mediump float;" })
    }

    @Test
    fun everyModeAndQualityBuildsAtOneTimeScale() {
        for (mode in Anime4KMode.entries) {
            if (mode == Anime4KMode.OFF) continue
            for (quality in Anime4KQuality.entries) {
                val built = plan(mode, quality, 1280, 720, 1)
                assertNotNull("$mode/$quality", built)
                built!!
                assertTrue(built.totalBytes <= ANIME4K_MEMORY_BUDGET_BYTES)
                for (pass in built.passes) {
                    assertTrue(pass.fragmentShader.startsWith("#version 100"))
                    assertFalse(
                        Regex("""\)\[i\d+\.y \* 2 \+ i\d+\.x]""")
                            .containsMatchIn(pass.fragmentShader),
                    )
                }
            }
        }
    }
}
