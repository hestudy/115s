package com.pan115.player.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class BoostSpeedHelperTest {

    @Test
    fun resolveBoostSpeed_keepsBaseSpeedWithinJitterThreshold() {
        assertEquals(2.0f, BoostSpeedHelper.resolveBoostSpeed(2.0f, 0f), 0.001f)
        assertEquals(2.0f, BoostSpeedHelper.resolveBoostSpeed(2.0f, 120f), 0.001f)
        assertEquals(2.0f, BoostSpeedHelper.resolveBoostSpeed(2.0f, -120f), 0.001f)
    }

    @Test
    fun resolveBoostSpeed_stepsUpAndDownAndClampsToBounds() {
        assertEquals(3.0f, BoostSpeedHelper.resolveBoostSpeed(2.0f, 200f), 0.001f)
        assertEquals(4.0f, BoostSpeedHelper.resolveBoostSpeed(2.0f, 400f), 0.001f)
        assertEquals(4.0f, BoostSpeedHelper.resolveBoostSpeed(2.0f, 1200f), 0.001f)
        assertEquals(1.5f, BoostSpeedHelper.resolveBoostSpeed(2.0f, -200f), 0.001f)
        assertEquals(1.5f, BoostSpeedHelper.resolveBoostSpeed(2.0f, -900f), 0.001f)
        assertEquals(3.0f, BoostSpeedHelper.resolveBoostSpeed(3.0f, 0f), 0.001f)
        assertEquals(4.0f, BoostSpeedHelper.resolveBoostSpeed(3.0f, 200f), 0.001f)
    }

    @Test
    fun formatSpeed_formatsCleanly() {
        assertEquals("2.0x", BoostSpeedHelper.formatSpeed(2.0f))
        assertEquals("3.0x", BoostSpeedHelper.formatSpeed(3.0f))
        assertEquals("1.5x", BoostSpeedHelper.formatSpeed(1.5f))
        assertEquals("1.25x", BoostSpeedHelper.formatSpeed(1.25f))
    }
}
