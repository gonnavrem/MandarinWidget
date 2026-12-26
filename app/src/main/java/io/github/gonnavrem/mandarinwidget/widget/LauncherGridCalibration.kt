package io.github.gonnavrem.mandarinwidget.widget

import io.github.gonnavrem.mandarinwidget.ui.studio.GridPreset
import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Snapshot of the user's launcher grid measured when a newly placed 2×2 widget
 * first reports its real portrait dimensions from [android.appwidget.AppWidgetManager].
 */
@Serializable
data class LauncherGridCalibration(
    val measured2x2WidthDp: Float,
    val measured2x2HeightDp: Float,
    val measuredScreenWidthDp: Float,
    val measuredScreenHeightDp: Float,
    val measuredAtMillis: Long
)

/**
 * Framework-free representation of a widget's dimensions in density-independent pixels (dp).
 */
data class ResolvedWidgetSizeDp(
    val widthDp: Float,
    val heightDp: Float
)

/**
 * Pure, framework-free calibration and launcher-grid estimation engine.
 *
 * Enforces all edge-case guards:
 * 1. Portrait size selection from multi-orientation AppWidgetManager size lists.
 * 2. Initial 2×2 sanity check (aspect ratio, screen-width share, and absolute bounds).
 * 3. Screen-width change / foldable invalidation against stored calibration.
 * 4. Responsive preview visual scaling to avoid horizontal overflow/clipping.
 * 5. Gap-aware cell estimation with screen-width & maxResizeWidth/maxResizeHeight clamping.
 * 6. Non-standard launcher spawn protection.
 */
object LauncherGridEstimator {

    const val CELL_GAP_DP = 8f
    const val MIN_HORIZONTAL_MARGIN_DP = 16f
    const val MAX_WIDGET_WIDTH_DP = 420f
    const val MAX_WIDGET_HEIGHT_DP = 280f
    const val MIN_WIDGET_HEIGHT_DP = 56f
    const val MIN_CELL_SIZE_DP = 48f
    const val SCREEN_WIDTH_TOLERANCE_DP = 24f
    const val INITIAL_CAPTURE_WINDOW_MILLIS = 30_000L

    const val MIN_2X2_SIDE_DP = 100f
    const val MAX_2X2_SIDE_DP = 300f
    const val MIN_2X2_ASPECT_RATIO = 0.65f
    const val MAX_2X2_ASPECT_RATIO = 1.55f
    const val MIN_2X2_WIDTH_RATIO = 0.30f
    const val MAX_2X2_WIDTH_RATIO = 0.65f

    const val PREVIEW_HANDLE_RESERVE_DP = 22f
    const val MIN_PREVIEW_RENDER_WIDTH_DP = 120f

    const val DEFAULT_PORTRAIT_SCREEN_WIDTH_DP = 412f
    const val DEFAULT_PORTRAIT_SCREEN_HEIGHT_DP = 915f

    /**
     * Normalizes raw configuration screen dimensions to portrait orientation `(width <= height)`
     * so landscape rotation does not corrupt portrait grid calculations.
     */
    fun resolvePortraitScreenDimensions(
        rawScreenWidthDp: Float,
        rawScreenHeightDp: Float
    ): Pair<Float, Float> {
        val validW = rawScreenWidthDp.isFinite() && rawScreenWidthDp > 0f
        val validH = rawScreenHeightDp.isFinite() && rawScreenHeightDp > 0f
        return when {
            validW && validH -> min(rawScreenWidthDp, rawScreenHeightDp) to max(rawScreenWidthDp, rawScreenHeightDp)
            validW -> rawScreenWidthDp to DEFAULT_PORTRAIT_SCREEN_HEIGHT_DP
            validH -> DEFAULT_PORTRAIT_SCREEN_WIDTH_DP to rawScreenHeightDp
            else -> DEFAULT_PORTRAIT_SCREEN_WIDTH_DP to DEFAULT_PORTRAIT_SCREEN_HEIGHT_DP
        }
    }

    /**
     * Guard 1: Selects the portrait widget size from reported [sizes] (which may include both
     * portrait and landscape entries), or falls back to AppWidgetManager min/max bounds.
     */
    fun selectPortraitSize(
        sizes: List<ResolvedWidgetSizeDp>,
        minWidthDp: Int = 0,
        maxHeightDp: Int = 0,
        maxWidthDp: Int = 0,
        minHeightDp: Int = 0
    ): ResolvedWidgetSizeDp? {
        val valid = sizes.filter {
            it.widthDp.isFinite() && it.heightDp.isFinite() && it.widthDp > 0f && it.heightDp > 0f
        }
        if (valid.size == 1) return valid.first()
        if (valid.size > 1) {
            return valid.minWith(
                compareBy<ResolvedWidgetSizeDp> { it.widthDp }
                    .thenByDescending { it.heightDp }
            )
        }
        if (minWidthDp > 0 && maxHeightDp > 0) {
            return ResolvedWidgetSizeDp(minWidthDp.toFloat(), maxHeightDp.toFloat())
        }
        if (maxWidthDp > 0 && minHeightDp > 0) {
            return ResolvedWidgetSizeDp(maxWidthDp.toFloat(), minHeightDp.toFloat())
        }
        return null
    }

    /**
     * Guards 2 & 6: Verifies that a newly reported widget size plausibly represents a 2×2 widget
     * on the given portrait screen width, rejecting strips (4×1, 2×1, 1×4), wide cards (4×2),
     * or corrupt/non-standard launcher sizes.
     */
    fun isPlausibleInitial2x2(
        size: ResolvedWidgetSizeDp,
        screenWidthDp: Float
    ): Boolean {
        if (!screenWidthDp.isFinite() || screenWidthDp <= 0f) return false
        if (!size.widthDp.isFinite() || !size.heightDp.isFinite()) return false
        if (size.widthDp <= 0f || size.heightDp <= 0f) return false
        if (size.widthDp !in MIN_2X2_SIDE_DP..MAX_2X2_SIDE_DP) return false
        if (size.heightDp !in MIN_2X2_SIDE_DP..MAX_2X2_SIDE_DP) return false

        val aspect = size.widthDp / size.heightDp
        if (aspect !in MIN_2X2_ASPECT_RATIO..MAX_2X2_ASPECT_RATIO) return false

        val widthRatio = size.widthDp / screenWidthDp
        if (widthRatio !in MIN_2X2_WIDTH_RATIO..MAX_2X2_WIDTH_RATIO) return false

        return true
    }

    /**
     * Guard 2 timing gate: Calibration may only be captured during a newly created widget's
     * initial placement window and only if the reported size passes [isPlausibleInitial2x2].
     */
    fun shouldCaptureInitialCalibration(
        createdAtMillis: Long?,
        nowMillis: Long,
        portraitSize: ResolvedWidgetSizeDp?,
        portraitScreenWidthDp: Float
    ): Boolean {
        if (createdAtMillis == null || portraitSize == null) return false
        val ageMillis = nowMillis - createdAtMillis
        if (ageMillis < 0L || ageMillis > INITIAL_CAPTURE_WINDOW_MILLIS) return false
        return isPlausibleInitial2x2(portraitSize, portraitScreenWidthDp)
    }

    /**
     * Guard 3: Validates whether a persisted [LauncherGridCalibration] still matches the current
     * portrait screen width (e.g., invalidates when display size changes or a foldable unfolds).
     */
    fun isCalibrationValidForScreen(
        calibration: LauncherGridCalibration,
        currentScreenWidthDp: Float
    ): Boolean {
        if (!currentScreenWidthDp.isFinite() || currentScreenWidthDp <= 0f) return false
        if (!calibration.measuredScreenWidthDp.isFinite() || calibration.measuredScreenWidthDp <= 0f) {
            return false
        }
        if (abs(calibration.measuredScreenWidthDp - currentScreenWidthDp) > SCREEN_WIDTH_TOLERANCE_DP) {
            return false
        }
        return isPlausibleInitial2x2(
            size = ResolvedWidgetSizeDp(
                widthDp = calibration.measured2x2WidthDp,
                heightDp = calibration.measured2x2HeightDp
            ),
            screenWidthDp = currentScreenWidthDp
        )
    }

    /**
     * Estimates `(widthDp, heightDp)` for a widget spanning [columns] × [rows] cells using
     * gap-aware cell math derived from a valid [calibration] or a screen-aware 4×5 phone fallback,
     * clamped by screen width minus horizontal margin and home screen resize bounds (Guard 5).
     */
    fun estimateDimensionsForCells(
        columns: Int,
        rows: Int,
        calibration: LauncherGridCalibration?,
        screenWidthDp: Float,
        screenHeightDp: Float
    ): ResolvedWidgetSizeDp {
        val safeCols = columns.coerceAtLeast(1)
        val safeRows = rows.coerceAtLeast(1)
        val safeScreenW = if (screenWidthDp.isFinite() && screenWidthDp > 0f) {
            screenWidthDp
        } else {
            DEFAULT_PORTRAIT_SCREEN_WIDTH_DP
        }
        val safeScreenH = if (screenHeightDp.isFinite() && screenHeightDp > 0f) {
            screenHeightDp
        } else {
            DEFAULT_PORTRAIT_SCREEN_HEIGHT_DP
        }

        val validCalibration = calibration?.takeIf { isCalibrationValidForScreen(it, safeScreenW) }
        val (cellW, cellH) = if (validCalibration != null) {
            val w = ((validCalibration.measured2x2WidthDp - CELL_GAP_DP) / 2f)
                .coerceAtLeast(MIN_CELL_SIZE_DP)
            val h = ((validCalibration.measured2x2HeightDp - CELL_GAP_DP) / 2f)
                .coerceAtLeast(MIN_CELL_SIZE_DP)
            w to h
        } else {
            val usableW = (safeScreenW - 32f).coerceIn(280f, MAX_WIDGET_WIDTH_DP)
            val w = ((usableW - 3f * CELL_GAP_DP) / 4f).coerceIn(60f, 110f)
            val usableH = (safeScreenH * 0.62f).coerceIn(360f, 640f)
            val h = ((usableH - 4f * CELL_GAP_DP) / 5f).coerceIn(64f, 115f)
            w to h
        }

        val rawW = safeCols * cellW + (safeCols - 1) * CELL_GAP_DP
        val rawH = safeRows * cellH + (safeRows - 1) * CELL_GAP_DP

        val maxScreenWidthCap = (safeScreenW - MIN_HORIZONTAL_MARGIN_DP).coerceAtLeast(120f)
        val clampedW = min(min(rawW, maxScreenWidthCap), MAX_WIDGET_WIDTH_DP)
        val clampedH = rawH.coerceIn(MIN_WIDGET_HEIGHT_DP, MAX_WIDGET_HEIGHT_DP)

        return ResolvedWidgetSizeDp(widthDp = clampedW, heightDp = clampedH)
    }

    /**
     * Estimates the `(widthDp, heightDp)` for a given [GridPreset].
     */
    fun estimatePresetDimensions(
        preset: GridPreset,
        calibration: LauncherGridCalibration?,
        screenWidthDp: Float,
        screenHeightDp: Float
    ): ResolvedWidgetSizeDp {
        return estimateDimensionsForCells(
            columns = preset.columns,
            rows = preset.rows,
            calibration = calibration,
            screenWidthDp = screenWidthDp,
            screenHeightDp = screenHeightDp
        )
    }

    /**
     * Estimates dimensions for all 7 [GridPreset] entries.
     */
    fun estimateAllPresets(
        calibration: LauncherGridCalibration?,
        screenWidthDp: Float,
        screenHeightDp: Float
    ): Map<GridPreset, ResolvedWidgetSizeDp> {
        return GridPreset.entries.associateWith { preset ->
            estimatePresetDimensions(
                preset = preset,
                calibration = calibration,
                screenWidthDp = screenWidthDp,
                screenHeightDp = screenHeightDp
            )
        }
    }

    /**
     * Guard 4 helper: Computes the maximum horizontal dp budget available for rendering the
     * widget card inside the preview container after reserving room for the right-edge drag handle.
     */
    fun computeMaxPreviewRenderWidthDp(availableWidthDp: Float): Float {
        if (!availableWidthDp.isFinite()) return MIN_PREVIEW_RENDER_WIDTH_DP
        return (availableWidthDp - PREVIEW_HANDLE_RESERVE_DP).coerceAtLeast(MIN_PREVIEW_RENDER_WIDTH_DP)
    }

    /**
     * Guard 4 helper: Computes the visual scale factor `(0 < scale <= 1f)` so wide widget previews
     * never clip horizontally while preserving exact internal dp layout and aspect ratio.
     */
    fun computePreviewVisualScale(
        activeWidthDp: Float,
        maxRenderWidthDp: Float
    ): Float {
        if (!activeWidthDp.isFinite() || activeWidthDp <= 0f) return 1f
        if (!maxRenderWidthDp.isFinite() || maxRenderWidthDp <= 0f) return 1f
        return if (activeWidthDp > maxRenderWidthDp) {
            (maxRenderWidthDp / activeWidthDp).coerceIn(0.1f, 1f)
        } else {
            1f
        }
    }
}
