package com.septaalfauzan.meotime.monitoring

import kotlin.test.Test
import kotlin.test.assertEquals

class CutoutAnchorTest {

    @Test fun anchorPlacesCameraNearPillTop() {
        // Hole 20..60px, centre 40px; camera 8px below pill top -> y=32 (shift-down B anchor)
        assertEquals(32, trackerAnchorYpx(listOf(CutoutRectPx(left = 0, top = 20, right = 0, bottom = 60)), safeInsetTopPx = 60,
            fallbackYPx = 99, topOffsetPx = 8, maxAnchorCenterYPx = 96))
    }

    @Test fun anchorClampsAtScreenTop() {
        // Centre 6px above pill-top offset 8px -> clamped 0, never negative
        assertEquals(0, trackerAnchorYpx(listOf(CutoutRectPx(left = 0, top = 0, right = 0, bottom = 12)), safeInsetTopPx = 12,
            fallbackYPx = 99, topOffsetPx = 8, maxAnchorCenterYPx = 96))
    }

    @Test fun noRectsFallsBack() {
        assertEquals(99, trackerAnchorYpx(emptyList(), safeInsetTopPx = 0,
            fallbackYPx = 99, topOffsetPx = 8, maxAnchorCenterYPx = 96))
    }

    @Test fun sideCutoutWithZeroTopInsetFallsBack() {
        // Landscape hole: rect present, top inset 0 -> fallback even though rect centre near top of its band
        assertEquals(99, trackerAnchorYpx(listOf(CutoutRectPx(left = 0, top = 20, right = 0, bottom = 60)), safeInsetTopPx = 0,
            fallbackYPx = 99, topOffsetPx = 8, maxAnchorCenterYPx = 96))
    }

    @Test fun centreBeyondTopBandFallsBack() {
        // Stale/canonical side-hole centre mid-screen -> fallback, pill never parks mid-screen
        assertEquals(99, trackerAnchorYpx(listOf(CutoutRectPx(left = 0, top = 380, right = 0, bottom = 420)), safeInsetTopPx = 420,
            fallbackYPx = 99, topOffsetPx = 8, maxAnchorCenterYPx = 96))
    }

    @Test fun topmostRectWinsWhenSeveralPresent() {
        assertEquals(32, trackerAnchorYpx(
            listOf(CutoutRectPx(left = 0, top = 200, right = 0, bottom = 240), CutoutRectPx(left = 0, top = 20, right = 0, bottom = 60)), safeInsetTopPx = 60,
            fallbackYPx = 99, topOffsetPx = 8, maxAnchorCenterYPx = 96))
    }

    @Test fun outlineCentresOnHole() {
        // Hole 100..140 x 20..60, centre (120,40); box 40+36=76 wide, 40+36=76 tall; extra 18
        assertEquals(
            CutoutOutlinePlacement(xPx = 82, yPx = 2, holeWidthPx = 40, holeHeightPx = 40),
            cutoutOutlinePlacementPx(
                listOf(CutoutRectPx(left = 100, top = 20, right = 140, bottom = 60)),
                safeInsetTopPx = 60, boxExtraPx = 18, maxTopCenterYPx = 96,
            ),
        )
    }

    @Test fun outlineClampsAtLeftEdge() {
        // Corner hole centre x=20 < box half 38 -> x=0
        assertEquals(0, cutoutOutlinePlacementPx(
            listOf(CutoutRectPx(left = 0, top = 20, right = 40, bottom = 60)),
            safeInsetTopPx = 60, boxExtraPx = 18, maxTopCenterYPx = 96)?.xPx)
    }

    @Test fun outlineClampsAtRightEdge() {
        // Hole 990..1080 on 1080px screen: box 126 wide centred -> x=972, right edge 1098 > 1080.
        // Clamp to screenWidth-box = 954 so the box stays fully on screen.
        assertEquals(
            CutoutOutlinePlacement(xPx = 954, yPx = 2, holeWidthPx = 90, holeHeightPx = 40),
            cutoutOutlinePlacementPx(
                listOf(CutoutRectPx(left = 990, top = 20, right = 1080, bottom = 60)),
                safeInsetTopPx = 60, boxExtraPx = 18, maxTopCenterYPx = 96,
                maxXPx = 1080, maxYPx = 2092,
            ),
        )
    }

    @Test fun outlineWideNotchStaysOnScreen() {
        // Wide notch 300..700 x 0..80, box 436x116, centre (500,40) -> x=282 y clamped 0.
        val placement = cutoutOutlinePlacementPx(
            listOf(CutoutRectPx(left = 300, top = 0, right = 700, bottom = 80)),
            safeInsetTopPx = 80, boxExtraPx = 18, maxTopCenterYPx = 96,
            maxXPx = 1080, maxYPx = 2092,
        )
        assertEquals(282, placement?.xPx)
        assertEquals(0, placement?.yPx)
        assertEquals(400, placement?.holeWidthPx)
        assertEquals(80, placement?.holeHeightPx)
    }

    @Test fun outlineWindowSpecCentresBoxOnPlacement() {
        assertEquals(
            CutoutOutlineWindowSpec(widthPx = 76, heightPx = 76, xPx = 82, yPx = 2, lineMode = false),
            cutoutOutlineWindowSpec(
                CutoutOutlinePlacement(xPx = 82, yPx = 2, holeWidthPx = 40, holeHeightPx = 40),
                boxExtraPx = 18, lineWidthPx = 1080, lineHeightPx = 8,
            ),
        )
    }

    @Test fun outlineWindowSpecLineModeIsFullWidthTop() {
        assertEquals(
            CutoutOutlineWindowSpec(widthPx = 1080, heightPx = 8, xPx = 0, yPx = 0, lineMode = true),
            cutoutOutlineWindowSpec(null, boxExtraPx = 18, lineWidthPx = 1080, lineHeightPx = 8),
        )
    }

    @Test fun outlineFallsBackWithoutQualifyingHole() {
        assertEquals(null, cutoutOutlinePlacementPx(emptyList(), 0, 18, 96))
        assertEquals(null, cutoutOutlinePlacementPx(
            listOf(CutoutRectPx(left = 380, top = 20, right = 420, bottom = 60)), 0, 18, 96))
        assertEquals(null, cutoutOutlinePlacementPx(
            listOf(CutoutRectPx(left = 100, top = 380, right = 140, bottom = 420)), 420, 18, 96))
    }
}
