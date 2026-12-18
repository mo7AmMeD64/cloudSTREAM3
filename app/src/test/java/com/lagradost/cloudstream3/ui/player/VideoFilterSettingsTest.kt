package com.lagradost.cloudstream3.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoFilterSettingsTest {
    @Test
    fun defaultIsZeroed() {
        assertTrue(VideoFilterSettings().isDefault)
        assertFalse(VideoFilterSettings(brightness = 1).isDefault)
    }

    @Test
    fun presetsMatchAniZenValues() {
        assertEquals(
            VideoFilterSettings(contrast = 5, saturation = 20, sharpen = 1),
            VideoFilterPreset.ANIME.settings,
        )
        assertEquals(
            VideoFilterSettings(brightness = -20, contrast = -10, gamma = -10),
            VideoFilterPreset.NIGHT.settings,
        )
        assertEquals(VideoFilterSettings(saturation = -100), VideoFilterPreset.GRAYSCALE.settings)
        assertEquals(
            VideoFilterSettings(brightness = -10, contrast = 30),
            VideoFilterPreset.HIGH_CONTRAST.settings,
        )
    }

    @Test
    fun matchingFindsThePresetAndNullOtherwise() {
        assertEquals(
            VideoFilterPreset.VINTAGE,
            VideoFilterPreset.matching(VideoFilterPreset.VINTAGE.settings),
        )
        assertNull(VideoFilterPreset.matching(VideoFilterSettings(brightness = 3)))
    }
}
