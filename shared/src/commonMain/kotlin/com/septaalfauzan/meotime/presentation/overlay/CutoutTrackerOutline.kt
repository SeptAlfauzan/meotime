package com.septaalfauzan.meotime.presentation.overlay

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.septaalfauzan.meotime.monitoring.TrackerFrame
import com.septaalfauzan.meotime.presentation.i18n.LocalAppStrings
import com.septaalfauzan.meotime.presentation.theme.MonochromeTheme

data class CutoutOutlineSize(val width: Dp, val height: Dp)

internal fun cutoutProgressFraction(percent: Int): Float =
    percent.coerceIn(0, 100) / 100f

internal data class CutoutOutlineGeometry(
    val left: Dp,
    val top: Dp,
    val right: Dp,
    val bottom: Dp,
    val cornerRadius: Dp,
    val startX: Dp,
    val startY: Dp,
)

/**
 * Box around the hole: per side, gap between hole edge and stroke inner
 * edge ([OutlinePadding]) plus the stroke itself, so the painted outline
 * sits entirely outside the physical cutout.
 */
internal fun cutoutOutlineBoxSize(cutoutSize: CutoutOutlineSize): CutoutOutlineSize {
    val extra = OutlinePadding + OutlineStroke
    return CutoutOutlineSize(
        width = cutoutSize.width + extra * 2,
        height = cutoutSize.height + extra * 2,
    )
}

/**
 * Stroke-centreline rect inside a box of [canvasWidth]×[canvasHeight]:
 * inset by half the stroke, corner radius clamped to half the smaller
 * centreline dimension, start at top-centre.
 */
internal fun cutoutOutlineGeometry(
    canvasWidth: Dp,
    canvasHeight: Dp,
    stroke: Dp,
): CutoutOutlineGeometry {
    val inset = stroke / 2
    val rectWidth = (canvasWidth - stroke).coerceAtLeast(0.dp)
    val rectHeight = (canvasHeight - stroke).coerceAtLeast(0.dp)
    val right = inset + rectWidth
    return CutoutOutlineGeometry(
        left = inset,
        top = inset,
        right = right,
        bottom = inset + rectHeight,
        cornerRadius = minOf(OutlineCornerRadius, rectWidth / 2, rectHeight / 2),
        startX = (inset + right) / 2,
        startY = inset,
    )
}

/** Rounded-rect path starting at top-centre, clockwise. Pixel space. */
private fun cutoutOutlinePath(
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
    cornerRadius: Float,
    startX: Float,
): Path = Path().apply {
    moveTo(startX, top)
    if (cornerRadius == 0f) {
        lineTo(right, top)
        lineTo(right, bottom)
        lineTo(left, bottom)
        lineTo(left, top)
    } else {
        lineTo(right - cornerRadius, top)
        arcTo(Rect(right - 2 * cornerRadius, top, right, top + 2 * cornerRadius), -90f, 90f, false)
        lineTo(right, bottom - cornerRadius)
        arcTo(Rect(right - 2 * cornerRadius, bottom - 2 * cornerRadius, right, bottom), 0f, 90f, false)
        lineTo(left + cornerRadius, bottom)
        arcTo(Rect(left, bottom - 2 * cornerRadius, left + 2 * cornerRadius, bottom), 90f, 90f, false)
        lineTo(left, top + cornerRadius)
        arcTo(Rect(left, top, left + 2 * cornerRadius, top + 2 * cornerRadius), 180f, 90f, false)
    }
    lineTo(startX, top)
    close()
}

private object CutoutOutlinePalette {
    val Safe = Color(0xFF30D158)
    val NearLimit = Color(0xFFFF9F0A)
    val Track = Color.White.copy(alpha = 0.18f)
}

private val OutlinePadding = 1.dp
private val OutlineStroke = 3.dp
private val OutlineCornerRadius = 32.dp
private val TopLineHeight = 3.dp

/**
 * Outline-only experiment tracker. Cutout mode draws progress on an outline
 * offset outside the cutout bounds (transparent inside, camera visible);
 * null size is handled by the no-cutout line branch. No icon/text/detail
 * rendering in v1.
 */
@Composable
fun CutoutTrackerOutline(
    frame: TrackerFrame,
    cutoutSize: CutoutOutlineSize?,
    onTap: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val fillColor = if (frame.nearLimit) {
        CutoutOutlinePalette.NearLimit
    } else {
        CutoutOutlinePalette.Safe
    }
    if (cutoutSize != null) {
        val boxSize = cutoutOutlineBoxSize(cutoutSize)
        val geometry = cutoutOutlineGeometry(boxSize.width, boxSize.height, OutlineStroke)
        Box(
            modifier = modifier
                .size(width = boxSize.width, height = boxSize.height)
                .clickable(onClick = onTap)
                .semantics {
                    contentDescription = strings.percentOfDailyLimitUsed(frame.percent)
                },
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokePx = OutlineStroke.toPx()
                val outlinePath = cutoutOutlinePath(
                    left = geometry.left.toPx(),
                    top = geometry.top.toPx(),
                    right = geometry.right.toPx(),
                    bottom = geometry.bottom.toPx(),
                    cornerRadius = geometry.cornerRadius.toPx(),
                    startX = geometry.startX.toPx(),
                )
                val strokeStyle = Stroke(width = strokePx, cap = StrokeCap.Round)
                drawPath(outlinePath, CutoutOutlinePalette.Track, style = strokeStyle)
                val fraction = cutoutProgressFraction(frame.percent)
                if (fraction > 0f) {
                    val measure = PathMeasure().apply {
                        setPath(outlinePath, false)
                    }
                    val progressPath = Path()
                    measure.getSegment(0f, fraction * measure.length, progressPath, true)
                    drawPath(progressPath, fillColor, style = strokeStyle)
                }
            }
        }
    } else {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(TopLineHeight)
                .clickable(onClick = onTap)
                .semantics {
                    contentDescription = strings.percentOfDailyLimitUsed(frame.percent)
                },
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRect(CutoutOutlinePalette.Track, size = size)
                val fraction = cutoutProgressFraction(frame.percent)
                if (fraction > 0f) {
                    drawRect(
                        color = fillColor,
                        topLeft = Offset.Zero,
                        size = Size(size.width * fraction, size.height),
                    )
                }
            }
        }
    }
}

private fun previewCutoutFrame(
    percent: Int = 70,
    nearLimit: Boolean = false,
) = TrackerFrame(
    packageName = "com.instagram.android",
    appName = "Instagram",
    usageSeconds = 2_520L,
    limitSeconds = 3_600L,
    percent = percent,
    nearLimit = nearLimit,
    expanded = false,
)

@Composable
@Preview(
    name = "Cutout · punch-hole 70%",
    group = "Cutout tracker outline",
    widthDp = 56,
    heightDp = 56,
    showBackground = true,
    backgroundColor = 0xFFF2F2F7L,
)
private fun CutoutTrackerPunchPreview() {
    MonochromeTheme {
        CutoutTrackerOutline(
            frame = previewCutoutFrame(),
            cutoutSize = CutoutOutlineSize(28.dp, 28.dp),
            onTap = {},
        )
    }
}

@Composable
@Preview(
    name = "Cutout · pill 70%",
    group = "Cutout tracker outline",
    widthDp = 112,
    heightDp = 56,
    showBackground = true,
    backgroundColor = 0xFFF2F2F7L,
)
private fun CutoutTrackerPillPreview() {
    MonochromeTheme {
        CutoutTrackerOutline(
            frame = previewCutoutFrame(),
            cutoutSize = CutoutOutlineSize(84.dp, 28.dp),
            onTap = {},
        )
    }
}

@Composable
@Preview(
    name = "Cutout · notch near limit 95%",
    group = "Cutout tracker outline",
    widthDp = 188,
    heightDp = 60,
    showBackground = true,
    backgroundColor = 0xFFF2F2F7L,
)
private fun CutoutTrackerNotchPreview() {
    MonochromeTheme {
        CutoutTrackerOutline(
            frame = previewCutoutFrame(percent = 95, nearLimit = true),
            cutoutSize = CutoutOutlineSize(160.dp, 32.dp),
            onTap = {},
        )
    }
}

@Composable
@Preview(
    name = "No cutout · top line 70%",
    group = "Cutout tracker outline",
    widthDp = 360,
    heightDp = 24,
    showBackground = true,
    backgroundColor = 0xFFF2F2F7L,
)
private fun CutoutTrackerNoLinePreview() {
    MonochromeTheme {
        CutoutTrackerOutline(
            frame = previewCutoutFrame(),
            cutoutSize = null,
            onTap = {},
        )
    }
}

@Composable
@Preview(
    name = "No cutout · top line near limit 95%",
    group = "Cutout tracker outline",
    widthDp = 360,
    heightDp = 24,
    showBackground = true,
    backgroundColor = 0xFFF2F2F7L,
)
private fun CutoutTrackerNoLineNearLimitPreview() {
    MonochromeTheme {
        CutoutTrackerOutline(
            frame = previewCutoutFrame(percent = 95, nearLimit = true),
            cutoutSize = null,
            onTap = {},
        )
    }
}
