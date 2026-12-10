package com.septaalfauzan.meotime.monitoring

/**
 * One display-cutout bounding rect, reduced to the fields placement reads. A local type
 * rather than `android.graphics.Rect` so placement can be host-tested without Robolectric —
 * `OverlayManager` does the reduction in one place, when it reads the platform cutout.
 */
internal data class CutoutRectPx(val left: Int, val top: Int, val right: Int, val bottom: Int)

/**
 * Pill Y (physical px from screen top) for the Dynamic Island-style cutout anchor.
 *
 * Inputs are display-space reduced values: [rects] are the cutout bounding rects and
 * [safeInsetTopPx] the cutout top safe inset, both in the current orientation. The caller owns
 * the portrait gate and construction of [fallbackYPx] (today's visual top); this function only
 * decides anchor-vs-fallback and the centred maths.
 *
 * Expanded state is intentionally absent: expanded pill reuses the compact Y (top anchored,
 * grows downward), so one anchor serves both states and tapping can never jump the top edge.
 *
 * Rules: no top safe inset or no rects -> fallback. Candidate is the rect closest to the top
 * edge; centre beyond [maxAnchorCenterYPx] (stale/canonical side-hole centre mid-screen) ->
 * fallback. Else place the candidate centre [topOffsetPx] below the pill top:
 * `centerY - topOffsetPx`, clamped at 0 so notch centres near the edge keep the pill on screen.
 * Offset is small (camera near pill top, pill shifted down) so the pill bottom extends below
 * the status-bar touch zone and stays tappable; centring on the camera would bury the whole
 * pill under SystemUI touches.
 */
internal fun trackerAnchorYpx(
    rects: List<CutoutRectPx>,
    safeInsetTopPx: Int,
    fallbackYPx: Int,
    topOffsetPx: Int,
    maxAnchorCenterYPx: Int,
): Int {
    if (safeInsetTopPx <= 0 || rects.isEmpty()) return fallbackYPx
    val candidate = rects.minByOrNull { it.top } ?: return fallbackYPx
    val centerY = (candidate.top + candidate.bottom) / 2
    if (centerY > maxAnchorCenterYPx) return fallbackYPx
    return maxOf(0, centerY - topOffsetPx)
}

/** Window placement for the outline tracker: top-left physical px + hole size. */
internal data class CutoutOutlinePlacement(
    val xPx: Int,
    val yPx: Int,
    val holeWidthPx: Int,
    val holeHeightPx: Int,
)

/**
 * Outline window placement centred on the top-edge hole. Returns null (caller
 * uses the full-width top line) when there is no qualifying hole: no rects, no
 * top safe inset, or the topmost rect centre lies beyond [maxTopCenterYPx]
 * (stale side-hole centre mid-screen). Window box is the hole plus
 * [boxExtraPx] per side; x/y clamp at 0 so corner holes stay on screen.
 */
internal fun cutoutOutlinePlacementPx(
    rects: List<CutoutRectPx>,
    safeInsetTopPx: Int,
    boxExtraPx: Int,
    maxTopCenterYPx: Int,
): CutoutOutlinePlacement? {
    if (safeInsetTopPx <= 0 || rects.isEmpty()) return null
    val candidate = rects.minByOrNull { it.top } ?: return null
    val centerX = (candidate.left + candidate.right) / 2
    val centerY = (candidate.top + candidate.bottom) / 2
    if (centerY > maxTopCenterYPx) return null
    val holeWidthPx = candidate.right - candidate.left
    val holeHeightPx = candidate.bottom - candidate.top
    val boxWidthPx = holeWidthPx + 2 * boxExtraPx
    val boxHeightPx = holeHeightPx + 2 * boxExtraPx
    return CutoutOutlinePlacement(
        xPx = maxOf(0, centerX - boxWidthPx / 2),
        yPx = maxOf(0, centerY - boxHeightPx / 2),
        holeWidthPx = holeWidthPx,
        holeHeightPx = holeHeightPx,
    )
}
