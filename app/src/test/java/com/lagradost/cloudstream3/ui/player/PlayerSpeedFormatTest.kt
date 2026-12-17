package com.lagradost.cloudstream3.ui.player

import org.junit.Assert.assertEquals
import org.junit.Test

class PlayerSpeedFormatTest {
    @Test
    fun trimsTrailingZerosForWholeAndFractionalSpeeds() {
        assertEquals("1x", formatSpeedValue(1.0f))
        assertEquals("2x", formatSpeedValue(2.0f))
        assertEquals("2.5x", formatSpeedValue(2.5f))
        assertEquals("3.5x", formatSpeedValue(3.5f))
        assertEquals("1.25x", formatSpeedValue(1.25f))
    }
}
