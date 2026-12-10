package com.septaalfauzan.meotime.presentation.overlay

import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals

class CutoutTrackerOutlineMathTest {

    @Test fun progressFractionClampsToZeroAndOne() {
        assertEquals(0f, cutoutProgressFraction(-5))
        assertEquals(0f, cutoutProgressFraction(0))
        assertEquals(0.7f, cutoutProgressFraction(70))
        assertEquals(1f, cutoutProgressFraction(100))
        assertEquals(1f, cutoutProgressFraction(140))
    }

    @Test fun cornerRadiusIsHalfOfSmallerDimension() {
        assertEquals(14.dp, cutoutCornerRadius(width = 28.dp, height = 28.dp))
        assertEquals(14.dp, cutoutCornerRadius(width = 84.dp, height = 28.dp))
        assertEquals(16.dp, cutoutCornerRadius(width = 160.dp, height = 32.dp))
    }

    @Test fun outlineBoxSizeLeavesGapPlusStrokeAroundHole() {
        // Box = hole bounds + 2 * (6dp gap + 3dp stroke) per dimension.
        assertEquals(
            CutoutOutlineSize(46.dp, 46.dp),
            cutoutOutlineBoxSize(CutoutOutlineSize(28.dp, 28.dp)),
        )
        assertEquals(
            CutoutOutlineSize(102.dp, 46.dp),
            cutoutOutlineBoxSize(CutoutOutlineSize(84.dp, 28.dp)),
        )
        assertEquals(
            CutoutOutlineSize(178.dp, 50.dp),
            cutoutOutlineBoxSize(CutoutOutlineSize(160.dp, 32.dp)),
        )
    }

    @Test fun outlineGeometryCentresStrokeOutsideHoleBounds() {
        // Punch: 46dp box, stroke centreline rect 43dp, radius half of that.
        val punch = cutoutOutlineGeometry(canvasWidth = 46.dp, canvasHeight = 46.dp, stroke = 3.dp)
        assertEquals(1.5.dp, punch.left)
        assertEquals(1.5.dp, punch.top)
        assertEquals(44.5.dp, punch.right)
        assertEquals(44.5.dp, punch.bottom)
        assertEquals(21.5.dp, punch.cornerRadius)
        assertEquals(23.dp, punch.startX)
        assertEquals(1.5.dp, punch.startY)

        // Pill: radius capped by centreline height (46-3=43dp), not hole height.
        val pill = cutoutOutlineGeometry(canvasWidth = 102.dp, canvasHeight = 46.dp, stroke = 3.dp)
        assertEquals(1.5.dp, pill.left)
        assertEquals(100.5.dp, pill.right)
        assertEquals(21.5.dp, pill.cornerRadius)

        // Notch: centreline 175x47, radius 23.5dp.
        val notch = cutoutOutlineGeometry(canvasWidth = 178.dp, canvasHeight = 50.dp, stroke = 3.dp)
        assertEquals(23.5.dp, notch.cornerRadius)
    }

    @Test fun outlineGeometryClampsDegenerateCanvas() {
        val tiny = cutoutOutlineGeometry(canvasWidth = 2.dp, canvasHeight = 2.dp, stroke = 3.dp)
        assertEquals(0.dp, tiny.cornerRadius)
        assertEquals(tiny.left, tiny.right)
        assertEquals(tiny.top, tiny.bottom)
    }
}
