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
        // Box = hole bounds + 2 * (0dp gap + 3dp stroke) per dimension.
        assertEquals(
            CutoutOutlineSize(34.dp, 34.dp),
            cutoutOutlineBoxSize(CutoutOutlineSize(28.dp, 28.dp)),
        )
        assertEquals(
            CutoutOutlineSize(90.dp, 34.dp),
            cutoutOutlineBoxSize(CutoutOutlineSize(84.dp, 28.dp)),
        )
        assertEquals(
            CutoutOutlineSize(166.dp, 38.dp),
            cutoutOutlineBoxSize(CutoutOutlineSize(160.dp, 32.dp)),
        )
    }

    @Test fun outlineGeometryRoundsCornersOutsideHoleBounds() {
        // Punch: 34dp box, stroke centreline rect 31dp, radius 32dp clamped to half smaller side.
        val punch = cutoutOutlineGeometry(canvasWidth = 34.dp, canvasHeight = 34.dp, stroke = 3.dp)
        assertEquals(1.5.dp, punch.left)
        assertEquals(1.5.dp, punch.top)
        assertEquals(32.5.dp, punch.right)
        assertEquals(32.5.dp, punch.bottom)
        assertEquals(15.5.dp, punch.cornerRadius)
        assertEquals(17.dp, punch.startX)
        assertEquals(1.5.dp, punch.startY)

        val pill = cutoutOutlineGeometry(canvasWidth = 90.dp, canvasHeight = 34.dp, stroke = 3.dp)
        assertEquals(1.5.dp, pill.left)
        assertEquals(88.5.dp, pill.right)
        assertEquals(15.5.dp, pill.cornerRadius)

        val notch = cutoutOutlineGeometry(canvasWidth = 166.dp, canvasHeight = 38.dp, stroke = 3.dp)
        assertEquals(17.5.dp, notch.cornerRadius)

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
