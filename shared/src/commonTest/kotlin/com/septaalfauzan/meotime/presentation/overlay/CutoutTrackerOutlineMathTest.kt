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
}
