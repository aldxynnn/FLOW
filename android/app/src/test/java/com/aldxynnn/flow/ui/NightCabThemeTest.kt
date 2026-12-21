package com.aldxynnn.flow.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NightCabThemeTest {

    @Test
    fun `isNightCabHour activates during dusk and overnight cab hours`() {
        assertTrue(isNightCabHour(18))
        assertTrue(isNightCabHour(22))
        assertTrue(isNightCabHour(0))
        assertTrue(isNightCabHour(5))

        assertFalse(isNightCabHour(6))
        assertFalse(isNightCabHour(12))
        assertFalse(isNightCabHour(17))
    }

    @Test
    fun `palettes define distinct day Ceramic Diorama and Night-Cab modes`() {
        assertFalse(DayCargoDioramaPalette.isNightCab)
        assertTrue(NightCabDioramaPalette.isNightCab)
    }
}
