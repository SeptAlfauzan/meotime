package com.septaalfauzan.meotime.presentation.overlay

import androidx.compose.ui.unit.Dp

internal data class CutoutOutlineSize(val width: Dp, val height: Dp)

internal fun cutoutProgressFraction(percent: Int): Float =
    percent.coerceIn(0, 100) / 100f

internal fun cutoutCornerRadius(width: Dp, height: Dp): Dp =
    minOf(width, height) / 2
