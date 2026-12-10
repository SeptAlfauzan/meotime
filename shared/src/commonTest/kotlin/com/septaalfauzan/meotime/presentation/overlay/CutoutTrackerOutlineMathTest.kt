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
        // Box = hole bounds + 2 * (2dp gap + 3dp stroke) per dimension.
        assertEquals(
            CutoutOutlineSize(38.dp, 38.dp),
            cutoutOutlineBoxSize(CutoutOutlineSize(28.dp, 28.dp)),
        )
        assertEquals(
            CutoutOutlineSize(94.dp, 38.dp),
            cutoutOutlineBoxSize(CutoutOutlineSize(84.dp, 28.dp)),
        )
        assertEquals(
            CutoutOutlineSize(170.dp, 42.dp),
            cutoutOutlineBoxSize(CutoutOutlineSize(160.dp, 32.dp)),
        )
    }

    @Test fun outlineGeometryIsSharpRectOutsideHoleBounds() {
        // Punch: 38dp box, stroke centreline rect 35dp, sharp corners.
        val punch = cutoutOutlineGeometry(canvasWidth = 38.dp, canvasHeight = 38.dp, stroke = 3.dp)
        assertEquals(1.5.dp, punch.left)
        assertEquals(1.5.dp, punch.top)
        assertEquals(36.5.dp, punch.right)
        assertEquals(36.5.dp, punch.bottom)
        assertEquals(0.dp, punch.cornerRadius)
        assertEquals(19.dp, punch.startX)
        assertEquals(1.5.dp, punch.startY)

        val pill = cutoutOutlineGeometry(canvasWidth = 94.dp, canvasHeight = 38.dp, stroke = 3.dp)
        assertEquals(1.5.dp, pill.left)
        assertEquals(92.5.dp, pill.right)
        assertEquals(0.dp, pill.cornerRadius)

        val notch = cutoutOutlineGeometry(canvasWidth = 170.dp, canvasHeight = 42.dp, stroke = 3.dp)
        assertEquals(0.dp, notch.cornerRadius)
    }

    @Test fun outlineGeometryClampsDegenerateCanvas() {
        val tiny = cutoutOutlineGeometry(canvasWidth = 2.dp, canvasHeight = 2.dp, stroke = 3.dp)
        assertEquals(0.dp, tiny.cornerRadius)
        assertEquals(tiny.left, tiny.right)
        assertEquals(tiny.top, tiny.bottom)
    }
}
