package com.septaalfauzan.meotime.monitoring

import kotlin.test.Test
import kotlin.test.assertEquals

class CutoutAnchorTest {

    @Test fun punchHoleRectCentresPillOnCamera() {
        // Hole 20..60px, centre 40px; half compact height 20px -> y=20
        assertEquals(20, trackerAnchorYpx(listOf(CutoutRectPx(20, 60)), safeInsetTopPx = 60,
            fallbackYPx = 99, compactHalfHeightPx = 20, maxAnchorCenterYPx = 96))
    }

    @Test fun anchorClampsAtScreenTop() {
        // Notch centre 10px, half height 20px -> clamped 0, never negative
        assertEquals(0, trackerAnchorYpx(listOf(CutoutRectPx(0, 20)), safeInsetTopPx = 20,
            fallbackYPx = 99, compactHalfHeightPx = 20, maxAnchorCenterYPx = 96))
    }

    @Test fun noRectsFallsBack() {
        assertEquals(99, trackerAnchorYpx(emptyList(), safeInsetTopPx = 0,
            fallbackYPx = 99, compactHalfHeightPx = 20, maxAnchorCenterYPx = 96))
    }

    @Test fun sideCutoutWithZeroTopInsetFallsBack() {
        // Landscape hole: rect present, top inset 0 -> fallback even though rect centre near top of its band
        assertEquals(99, trackerAnchorYpx(listOf(CutoutRectPx(20, 60)), safeInsetTopPx = 0,
            fallbackYPx = 99, compactHalfHeightPx = 20, maxAnchorCenterYPx = 96))
    }

    @Test fun centreBeyondTopBandFallsBack() {
        // Stale/canonical side-hole centre mid-screen -> fallback, pill never parks mid-screen
        assertEquals(99, trackerAnchorYpx(listOf(CutoutRectPx(380, 420)), safeInsetTopPx = 420,
            fallbackYPx = 99, compactHalfHeightPx = 20, maxAnchorCenterYPx = 96))
    }

    @Test fun topmostRectWinsWhenSeveralPresent() {
        assertEquals(20, trackerAnchorYpx(
            listOf(CutoutRectPx(200, 240), CutoutRectPx(20, 60)), safeInsetTopPx = 60,
            fallbackYPx = 99, compactHalfHeightPx = 20, maxAnchorCenterYPx = 96))
    }
}
