package com.septaalfauzan.meotime.monitoring

/**
 * One display-cutout bounding rect, reduced to the two fields the anchor reads. A local type
 * rather than `android.graphics.Rect` so the anchor can be host-tested without Robolectric —
 * `OverlayManager` does the reduction in one place, when it reads the platform cutout.
 */
internal data class CutoutRectPx(val top: Int, val bottom: Int)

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
 * fallback. Else centre the compact pill on the candidate: `centerY - compactHalfHeightPx`,
 * clamped at 0 so notch centres near the edge keep the pill on screen.
 */
internal fun trackerAnchorYpx(
    rects: List<CutoutRectPx>,
    safeInsetTopPx: Int,
    fallbackYPx: Int,
    compactHalfHeightPx: Int,
    maxAnchorCenterYPx: Int,
): Int {
    if (safeInsetTopPx <= 0 || rects.isEmpty()) return fallbackYPx
    val candidate = rects.minByOrNull { it.top } ?: return fallbackYPx
    val centerY = (candidate.top + candidate.bottom) / 2
    if (centerY > maxAnchorCenterYPx) return fallbackYPx
    return maxOf(0, centerY - compactHalfHeightPx)
}
