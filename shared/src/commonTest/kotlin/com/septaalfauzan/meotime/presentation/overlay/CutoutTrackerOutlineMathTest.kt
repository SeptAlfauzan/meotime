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

    @Test fun outlineBoxSizeLeavesGapPlusStrokeAroundHole() {
        // Box = hole bounds + 2 * (1dp gap + 3dp stroke) per dimension.
        assertEquals(
            CutoutOutlineSize(36.dp, 36.dp),
            cutoutOutlineBoxSize(CutoutOutlineSize(28.dp, 28.dp)),
        )
        assertEquals(
            CutoutOutlineSize(92.dp, 36.dp),
            cutoutOutlineBoxSize(CutoutOutlineSize(84.dp, 28.dp)),
        )
        assertEquals(
            CutoutOutlineSize(168.dp, 40.dp),
            cutoutOutlineBoxSize(CutoutOutlineSize(160.dp, 32.dp)),
        )
    }

    @Test fun outlineGeometryRoundsCornersOutsideHoleBounds() {
        // Punch: 36dp box, stroke centreline rect 33dp, radius 32dp clamped to half smaller side.
        val punch = cutoutOutlineGeometry(canvasWidth = 36.dp, canvasHeight = 36.dp, stroke = 3.dp)
        assertEquals(1.5.dp, punch.left)
        assertEquals(1.5.dp, punch.top)
        assertEquals(34.5.dp, punch.right)
        assertEquals(34.5.dp, punch.bottom)
        assertEquals(16.5.dp, punch.cornerRadius)
        assertEquals(18.dp, punch.startX)
        assertEquals(1.5.dp, punch.startY)

        val pill = cutoutOutlineGeometry(canvasWidth = 92.dp, canvasHeight = 36.dp, stroke = 3.dp)
        assertEquals(1.5.dp, pill.left)
        assertEquals(90.5.dp, pill.right)
        assertEquals(16.5.dp, pill.cornerRadius)

        val notch = cutoutOutlineGeometry(canvasWidth = 168.dp, canvasHeight = 40.dp, stroke = 3.dp)
        assertEquals(18.5.dp, notch.cornerRadius)

        // Radius clamps to half the smaller centreline dimension on tiny boxes.
        val small = cutoutOutlineGeometry(canvasWidth = 10.dp, canvasHeight = 10.dp, stroke = 3.dp)
        assertEquals(3.5.dp, small.cornerRadius)
    }

    @Test fun outlineGeometryClampsDegenerateCanvas() {
        val tiny = cutoutOutlineGeometry(canvasWidth = 2.dp, canvasHeight = 2.dp, stroke = 3.dp)
        assertEquals(0.dp, tiny.cornerRadius)
        assertEquals(tiny.left, tiny.right)
        assertEquals(tiny.top, tiny.bottom)
    }
}
