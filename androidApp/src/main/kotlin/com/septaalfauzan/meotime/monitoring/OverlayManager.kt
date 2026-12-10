package com.septaalfauzan.meotime.monitoring

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.DisplayCutout
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.septaalfauzan.meotime.EXTRA_REQUESTED_PACKAGE
import com.septaalfauzan.meotime.domain.AppIconProvider
import com.septaalfauzan.meotime.presentation.i18n.AppLanguage
import com.septaalfauzan.meotime.presentation.i18n.LocalAppStrings
import com.septaalfauzan.meotime.presentation.i18n.stringsFor
import com.septaalfauzan.meotime.presentation.overlay.CutoutOutlineSize
import com.septaalfauzan.meotime.presentation.overlay.CutoutTrackerOutline
import com.septaalfauzan.meotime.presentation.overlay.OverlayScreen
import com.septaalfauzan.meotime.presentation.overlay.SleepingCatOverlayAnimation
import com.septaalfauzan.meotime.presentation.overlay.UsageTrackerOverlayScreen
import com.septaalfauzan.meotime.presentation.settings.TrackerDesign
import com.septaalfauzan.meotime.presentation.theme.MonochromeTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class OverlayManager(
    private val context: Context,
    private val appIconProvider: AppIconProvider,
    private val scope: CoroutineScope,
    private val appLanguageFlow: Flow<String> = flowOf(AppLanguage.EN.code),
    private val trackerDesignFlow: Flow<TrackerDesign> = flowOf(TrackerDesign.PILL),
) {

    private class OverlayLifecycleOwner :
        LifecycleOwner,
        SavedStateRegistryOwner,
        ViewModelStoreOwner {
        private val registry = LifecycleRegistry(this)
        private val controller = SavedStateRegistryController.create(this)
        private val store = ViewModelStore()

        init {
            controller.performRestore(null)
            registry.currentState = Lifecycle.State.CREATED
            registry.currentState = Lifecycle.State.RESUMED
        }

        override val lifecycle: Lifecycle get() = registry
        override val savedStateRegistry: SavedStateRegistry get() = controller.savedStateRegistry
        override val viewModelStore: ViewModelStore get() = store
    }

    private val lifecycleOwner = OverlayLifecycleOwner()
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private var overlayView: ComposeView? = null

    /** Set by the container after construction; read on the main thread inside Compose's tap. */
    var onTrackerTap: () -> Unit = {}

    // Compose state, not plain fields: the tracker's ComposeView is created and given its content
    // once. Every subsequent tick only writes these values, so a 1s tick recomposes the pill
    // instead of rebuilding a window or a composition.
    private var trackerFrame by mutableStateOf<TrackerFrame?>(null)
    private var trackerIcon by mutableStateOf<ImageBitmap?>(null)
    private var trackerDesign by mutableStateOf(TrackerDesign.PILL)
    private var trackerCutoutSize by mutableStateOf<CutoutOutlineSize?>(null)
    private var trackerView: ComposeView? = null
    private var trackerParams: WindowManager.LayoutParams? = null
    /** Also records the size of the currently attached window, before the frame is published. */
    private var trackerExpanded: Boolean? = null

    /** Last applied anchor Y (physical px); null while hidden, also the log-dedup state. */
    private var appliedAnchorYpx: Int? = null

    /** Last applied outline placement; null in line mode or while hidden. */
    private var appliedPlacement: CutoutOutlinePlacement? = null
    private var appliedLineMode = false

    /**
     * Today's visual top expressed physical-from-top: status frame + fixed 10dp.
     * Computed fresh each call: the dimen is orientation-qualified and density can change,
     * so a cached value could go stale across rotation/display-size changes.
     */
    private fun fallbackAnchorYpx(): Int {
        val id = context.resources.getIdentifier("status_bar_height", "dimen", "android")
        val statusPx = if (id > 0) context.resources.getDimensionPixelSize(id) else 0
        return statusPx + dpToPx(10f)
    }
    /**
     * Host-level design collector: keeps [trackerDesign] current even while
     * no tracker is visible, so the first window is created with the right
     * params (no pill flash + recreate). The view-level collection in
     * setContent then only matters for live switch while visible; its
     * dedup check makes steady-state emissions no-ops here.
     */
    private val designCollectorJob = scope.launch {
        trackerDesignFlow.collect { design ->
            runOnMain { applyTrackerDesignOnMain(design) }
        }
    }

    /** The package whose icon is current; null while the tracker is hidden. */
    private var iconPackageName: String? = null
    private var iconJob: Job? = null

    fun show(decision: MonitoringCore.OverlayDecision) {
        // Hiding the pill is queued ahead of the blocker: the handler keeps post order, so the
        // handoff is the same on a main call and on a core coroutine posting in from another thread.
        renderTracker(null)
        runOnMain { showOnMain(decision) }
    }

    fun dismiss() {
        runOnMain { dismissOnMain() }
    }

    private fun showOnMain(decision: MonitoringCore.OverlayDecision) {
        if (overlayView != null) return

        val params = WindowManager.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        val view = ComposeView(context).apply {
            // No background here on purpose: this is a TRANSLUCENT overlay window, and OverlayScreen
            // paints colorScheme.background over the whole surface. Setting one here would be an
            // Android-side copy of the theme that follows the system on one platform only.
            isFocusableInTouchMode = true
            // BACK is an exit, not a dismissal. With both buttons leaving as well, no action
            // closes the overlay while leaving the user inside the restricted app, which is what
            // makes "one notice per entry" enforceable rather than advisory. Still consumed, so
            // the app underneath never sees it.
            setOnKeyListener { _, keyCode, _ ->
                if (keyCode == KeyEvent.KEYCODE_BACK) {
                    leaveApp()
                    true
                } else {
                    false
                }
            }
            setViewTreeLifecycleOwner(lifecycleOwner)
            setViewTreeSavedStateRegistryOwner(lifecycleOwner)
            setViewTreeViewModelStoreOwner(lifecycleOwner)
            setContent {
                val languageCode by appLanguageFlow.collectAsState(initial = AppLanguage.EN.code)
                val strings = stringsFor(AppLanguage.fromCode(languageCode))
                CompositionLocalProvider(LocalAppStrings provides strings) {
                    MonochromeTheme {
                        OverlayScreen(
                            appName = decision.appName,
                            usageSeconds = decision.usageSeconds,
                            limitSeconds = decision.limitSeconds,
                            onLeave = { leaveApp() },
                            onManage = { openMeotime(decision.packageName) },
                            sleepingCatComposition = SleepingCatOverlayAnimation.composition,
                        )
                    }
                }
            }
        }
        try {
            windowManager.addView(view, params)
        } catch (e: Exception) {
            // Usually SYSTEM_ALERT_WINDOW revoked in system settings after onboarding granted it.
            // Not retried: this runs on the main thread via a handler post, so a success signal
            // would need a two-way handshake back into the core, and a user who revoked the
            // permission has said what they want. Logged so it is at least answerable when
            // someone reports the app is not stopping them.
            Log.w(TAG, "Overlay not shown for ${decision.packageName}", e)
            return
        }
        view.requestFocus()
        overlayView = view
    }

    private fun dismissOnMain() {
        val view = overlayView ?: return
        overlayView = null
        try {
            windowManager.removeView(view)
        } catch (_: Exception) {
        }
    }

    fun renderTracker(frame: TrackerFrame?) {
        runOnMain { renderTrackerOnMain(frame) }
    }

    private fun renderTrackerOnMain(frame: TrackerFrame?) {
        if (frame == null) {
            removeTrackerOnMain()
            return
        }
        val currentView = trackerView
        if (currentView != null && !currentView.isAttachedToWindow) {
            Log.w(TAG, "Tracker view stale, recreating for ${frame.packageName}")
            clearStaleTrackerViewOnMain(currentView)
        }
        if (trackerView == null && !createTrackerViewOnMain(frame)) return
        trackerFrame = frame
        syncTrackerIconOnMain(frame)
        if (trackerDesign == TrackerDesign.CUTOUT) {
            applyOutlinePlacementOnMain(frame.packageName)
            return
        }
        if (trackerExpanded != frame.expanded) {
            trackerExpanded = frame.expanded
            val view = trackerView
            val params = trackerParams
            val anchorY = currentTrackerAnchorYpx()
            if (view != null && params != null) {
                val previousWidth = params.width
                val previousHeight = params.height
                val previousY = params.y
                params.width = dpToPx(if (frame.expanded) 358f else 250f)
                params.height = dpToPx(if (frame.expanded) 110f else 40f)
                params.y = anchorY
                try {
                    windowManager.updateViewLayout(view, params)
                    if (appliedAnchorYpx != anchorY) {
                        appliedAnchorYpx = anchorY
                        Log.i(TAG, "Tracker anchor y=$anchorY for ${frame.packageName}")
                    }
                } catch (e: Exception) {
                    params.width = previousWidth
                    params.height = previousHeight
                    params.y = previousY
                    Log.w(TAG, "Tracker resize failed for ${frame.packageName}", e)
                }
            }
        } else {
            val view = trackerView
            val params = trackerParams
            val anchorY = currentTrackerAnchorYpx()
            if (view != null && params != null && params.y != anchorY) {
                val previousY = params.y
                params.y = anchorY
                try {
                    windowManager.updateViewLayout(view, params)
                    appliedAnchorYpx = anchorY
                    Log.i(TAG, "Tracker anchor y=$anchorY for ${frame.packageName}")
                } catch (e: Exception) {
                    params.y = previousY
                    Log.w(TAG, "Tracker anchor update failed for ${frame.packageName}", e)
                }
            }
        }
    }

    /** Icon loads once per package; pill consumes it, outline ignores it. */
    private fun syncTrackerIconOnMain(frame: TrackerFrame) {
        if (iconPackageName != frame.packageName) {
            iconJob?.cancel()
            iconPackageName = frame.packageName
            trackerIcon = null
            val packageName = frame.packageName
            iconJob = scope.launch {
                val icon = appIconProvider.getIcon(packageName)
                runOnMain {
                    // Only the package still on screen may publish its icon. A slow result from a
                    // previous package, or one arriving after the pill was hidden, is dropped.
                    if (trackerView != null && iconPackageName == packageName) {
                        trackerIcon = icon
                    }
                }
            }
        }
    }

    /** Adds the one small tracker window. Content is set once; ticks only write Compose state. */
    private fun createTrackerViewOnMain(frame: TrackerFrame): Boolean {
        trackerExpanded = frame.expanded
        val params = trackerLayoutParams(frame.expanded)
        trackerParams = params
        val view = ComposeView(context).apply {
            // The composable paints the pill; an Android-side background would paint over the
            // app behind it. No key listener: BACK stays with the app underneath.
            background = null
            addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) = Unit
                override fun onViewDetachedFromWindow(v: View) {
                    // Normal hides null trackerView before removeView, and the design-switch
                    // recreate suppresses its own detach via recreatingTrackerView, so
                    // identity-confirmed clears here are system-initiated (e.g. recents).
                    if (!recreatingTrackerView && clearStaleTrackerViewOnMain(v as ComposeView)) {
                        Log.w(TAG, "Tracker window detached for ${trackerFrame?.packageName}")
                    }
                }
            })
            setViewTreeLifecycleOwner(lifecycleOwner)
            setViewTreeSavedStateRegistryOwner(lifecycleOwner)
            setViewTreeViewModelStoreOwner(lifecycleOwner)
            setContent {
                val languageCode by appLanguageFlow.collectAsState(initial = AppLanguage.EN.code)
                val strings = stringsFor(AppLanguage.fromCode(languageCode))
                // Seed from current host state, not PILL: a fresh composition that
                // starts at PILL would fire the effect below, flip the host to
                // PILL, then the flow's real value flips it back — an endless
                // recreate ping-pong leaking one window per round trip.
                val design by trackerDesignFlow.collectAsState(initial = trackerDesign)
                LaunchedEffect(design) { applyTrackerDesignOnMain(design) }
                val current = trackerFrame
                if (current != null) {
                    CompositionLocalProvider(LocalAppStrings provides strings) {
                        MonochromeTheme {
                            when (trackerDesign) {
                                TrackerDesign.PILL -> UsageTrackerOverlayScreen(
                                    frame = current,
                                    appIcon = trackerIcon,
                                    onTap = { onTrackerTap() },
                                )
                                TrackerDesign.CUTOUT -> CutoutTrackerOutline(
                                    frame = current,
                                    cutoutSize = trackerCutoutSize,
                                    onTap = { onTrackerTap() },
                                )
                            }
                        }
                    }
                }
            }
        }
        try {
            windowManager.addView(view, params)
        } catch (e: Exception) {
            Log.w(TAG, "Tracker not shown for ${frame.packageName}", e)
            trackerExpanded = null
            trackerParams = null
            appliedAnchorYpx = null
            appliedPlacement = null
            appliedLineMode = false
            return false
        }
        trackerView = view
        appliedAnchorYpx = params.y
        if (trackerDesign == TrackerDesign.CUTOUT) {
            appliedPlacement = currentOutlinePlacementPx()
            appliedLineMode = appliedPlacement == null
            trackerCutoutSize = currentCutoutSizeDp(appliedPlacement)
            Log.i(
                TAG,
                if (appliedLineMode) {
                    "Tracker outline top-line for ${frame.packageName}"
                } else {
                    "Tracker outline x=${params.x} y=${params.y} for ${frame.packageName}"
                },
            )
        } else {
            Log.i(TAG, "Tracker anchor y=${params.y} for ${frame.packageName}")
        }
        return true
    }

    /**
     * Style switch while visible: rebuild the window so params match the new design.
     *
     * Preserve-recreate must NOT go through [removeTrackerOnMain] alone: that
     * nulls the tracker identity fields, then restores them, but the old
     * view's detach listener still runs and clears the NEW view's identity —
     * the next tick then creates a second window and orphans the first.
     * Remove + recreate here with the detach listener suppressed via the
     * [recreatingTrackerView] guard, identity fields rebuilt by create.
     */
    private var recreatingTrackerView = false

    private fun applyTrackerDesignOnMain(design: TrackerDesign) {
        if (design == trackerDesign) return
        val frame = trackerFrame
        trackerDesign = design
        if (frame == null || trackerView == null) return
        val savedIcon = trackerIcon
        val oldView = trackerView
        recreatingTrackerView = true
        val removed = try {
            if (oldView != null) windowManager.removeView(oldView)
            true
        } catch (_: Exception) {
            false
        } finally {
            recreatingTrackerView = false
        }
        if (!removed) {
            // Old view still attached: abort recreate, keep its identity so
            // exactly one tracker window exists. Host design state stays at
            // the new value; the visible window keeps the old design until
            // the next successful switch/hide.
            Log.w(TAG, "Tracker window remove failed during design switch for ${frame.packageName}")
            return
        }
        trackerView = null
        trackerParams = null
        trackerExpanded = null
        appliedAnchorYpx = null
        appliedPlacement = null
        appliedLineMode = false
        trackerCutoutSize = null
        trackerFrame = frame
        trackerIcon = savedIcon
        iconPackageName = frame.packageName
        if (!createTrackerViewOnMain(frame)) {
            trackerFrame = null
        }
    }

    /** Recompute outline window per tick; only relayouts when placement changed. */
    private fun applyOutlinePlacementOnMain(packageName: String) {
        val placement = currentOutlinePlacementPx()
        val size = currentCutoutSizeDp(placement)
        if (size != trackerCutoutSize) trackerCutoutSize = size
        val lineMode = placement == null
        if (placement == appliedPlacement && lineMode == appliedLineMode) return
        val view = trackerView ?: return
        val params = trackerParams ?: return
        val previous = paramsSnapshot(params)
        applyOutlineParams(params, placement)
        try {
            windowManager.updateViewLayout(view, params)
        } catch (e: Exception) {
            restoreParams(params, previous)
            Log.w(TAG, "Tracker outline update failed for $packageName", e)
            return
        }
        appliedPlacement = placement
        appliedLineMode = lineMode
        Log.i(
            TAG,
            if (lineMode) {
                "Tracker outline top-line for $packageName"
            } else {
                "Tracker outline x=${params.x} y=${params.y} for $packageName"
            },
        )
    }

    private data class ParamsSnapshot(
        val width: Int,
        val height: Int,
        val x: Int,
        val y: Int,
        val gravity: Int,
    )

    private fun paramsSnapshot(params: WindowManager.LayoutParams) = ParamsSnapshot(
        width = params.width,
        height = params.height,
        x = params.x,
        y = params.y,
        gravity = params.gravity,
    )

    private fun restoreParams(params: WindowManager.LayoutParams, snapshot: ParamsSnapshot) {
        params.width = snapshot.width
        params.height = snapshot.height
        params.x = snapshot.x
        params.y = snapshot.y
        params.gravity = snapshot.gravity
    }

    private fun applyOutlineParams(
        params: WindowManager.LayoutParams,
        placement: CutoutOutlinePlacement?,
    ) {
        val spec = cutoutOutlineWindowSpec(
            placement = placement,
            boxExtraPx = dpToPx(3f),
            lineWidthPx = ViewGroup.LayoutParams.MATCH_PARENT,
            lineHeightPx = dpToPx(3f),
        )
        params.gravity = Gravity.TOP or Gravity.START
        params.width = spec.widthPx
        params.height = spec.heightPx
        params.x = spec.xPx
        params.y = spec.yPx
    }

    private fun trackerLayoutParams(expanded: Boolean): WindowManager.LayoutParams {
        if (trackerDesign == TrackerDesign.CUTOUT) {
            val placement = currentOutlinePlacementPx()
            val extraPx = dpToPx(3f)
            val width = placement?.let { it.holeWidthPx + 2 * extraPx }
                ?: ViewGroup.LayoutParams.MATCH_PARENT
            val height = placement?.let { it.holeHeightPx + 2 * extraPx } ?: dpToPx(3f)
            return WindowManager.LayoutParams(
                width,
                height,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT,
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = placement?.xPx ?: 0
                y = placement?.yPx ?: 0
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        return WindowManager.LayoutParams(
        dpToPx(if (expanded) 358f else 250f),
        dpToPx(if (expanded) 110f else 40f),
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        // Not focusable keeps the app behind in charge of BACK; not touch-modal sends touches
        // outside this small window to that app. Touches inside it still reach the pill.
        // Layout-in-screen so y measures from physical screen top, matching display-space
        // cutout rects used for the anchor.
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
        y = currentTrackerAnchorYpx()
        layoutInDisplayCutoutMode =
            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
    }
    }

    private fun clearStaleTrackerViewOnMain(detachedView: ComposeView): Boolean {
        if (trackerView !== detachedView) return false
        trackerView = null
        trackerParams = null
        trackerExpanded = null
        return true
    }

    private fun removeTrackerOnMain() {
        iconJob?.cancel()
        iconJob = null
        iconPackageName = null
        trackerFrame = null
        trackerIcon = null
        trackerParams = null
        trackerExpanded = null
        appliedAnchorYpx = null
        appliedPlacement = null
        appliedLineMode = false
        trackerCutoutSize = null
        val view = trackerView ?: return
        trackerView = null
        try {
            windowManager.removeView(view)
        } catch (_: Exception) {
        }
    }

    @Suppress("DEPRECATION")
    private fun currentDisplayCutout(): DisplayCutout? = windowManager.defaultDisplay.cutout

    /** Physical-from-top pill Y. Portrait top-edge cutout anchors on camera; else fallback. */
    private fun currentTrackerAnchorYpx(): Int {
        if (context.resources.configuration.orientation != Configuration.ORIENTATION_PORTRAIT) {
            return fallbackAnchorYpx()
        }
        val cutout = currentDisplayCutout() ?: return fallbackAnchorYpx()
        return trackerAnchorYpx(
            rects = cutout.boundingRects.map { CutoutRectPx(it.left, it.top, it.right, it.bottom) },
            safeInsetTopPx = cutout.safeInsetTop,
            fallbackYPx = fallbackAnchorYpx(),
            topOffsetPx = dpToPx(-20f),
            maxAnchorCenterYPx = dpToPx(48f),
        )
    }

    /** Portrait top-edge hole placement for outline style; null = top-line mode. */
    private fun currentOutlinePlacementPx(): CutoutOutlinePlacement? {
        if (context.resources.configuration.orientation != Configuration.ORIENTATION_PORTRAIT) {
            return null
        }
        val cutout = currentDisplayCutout() ?: return null
        val metrics = context.resources.displayMetrics
        return cutoutOutlinePlacementPx(
            rects = cutout.boundingRects.map { CutoutRectPx(it.left, it.top, it.right, it.bottom) },
            safeInsetTopPx = cutout.safeInsetTop,
            boxExtraPx = dpToPx(3f),
            maxTopCenterYPx = dpToPx(48f),
            maxXPx = metrics.widthPixels,
            maxYPx = metrics.heightPixels,
        )
    }

    /** Hole size for the outline composable; density conversion at the Android edge. */
    private fun currentCutoutSizeDp(placement: CutoutOutlinePlacement?): CutoutOutlineSize? {
        if (placement == null) return null
        val density = context.resources.displayMetrics.density
        return CutoutOutlineSize(
            width = (placement.holeWidthPx / density).dp,
            height = (placement.holeHeightPx / density).dp,
        )
    }

    private fun dpToPx(dp: Float): Int = (dp * context.resources.displayMetrics.density).roundToInt()

    private fun leaveApp() {
        runOnMain {
            dismissOnMain()
            val home = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(home)
        }
    }

    private fun openMeotime(packageName: String) {
        runOnMain {
            dismissOnMain()
            val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)
                ?: Intent(Intent.ACTION_MAIN).apply {
                    setPackage(context.packageName)
                    addCategory(Intent.CATEGORY_LAUNCHER)
                }
            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            intent.putExtra(EXTRA_REQUESTED_PACKAGE, packageName)
            context.startActivity(intent)
        }
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    private companion object {
        const val TAG = "MeotimeOverlay"
    }
}
