package io.github.gonnavrem.mandarinwidget.widget

import android.content.SharedPreferences
import io.github.gonnavrem.mandarinwidget.data.prefs.SettingsStore
import io.github.gonnavrem.mandarinwidget.domain.model.WidgetBreakpoint
import io.github.gonnavrem.mandarinwidget.ui.studio.GridPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LauncherGridCalibrationTest {

    // -------------------------------------------------------------------------
    // Criterion 4.B.1 — Home Screen Resize Bounds XML Check
    // -------------------------------------------------------------------------

    @Test
    fun widgetInfoXmlDeclaresResizeBoundsAndPreservesTargetCells() {
        val candidates = listOf(
            File("src/main/res/xml/mandarin_widget_info.xml"),
            File("app/src/main/res/xml/mandarin_widget_info.xml")
        )
        val xmlFile = candidates.firstOrNull { it.exists() }
        assertNotNull("Expected mandarin_widget_info.xml to exist", xmlFile)
        val xml = xmlFile!!.readText()

        assertTrue(xml.contains("""android:maxResizeWidth="420dp""""))
        assertTrue(xml.contains("""android:maxResizeHeight="280dp""""))
        assertTrue(xml.contains("""android:targetCellWidth="2""""))
        assertTrue(xml.contains("""android:targetCellHeight="2""""))
        assertTrue(xml.contains("""android:resizeMode="horizontal|vertical""""))
        assertTrue(xml.contains("""android:widgetCategory="home_screen|keyguard""""))
    }

    // -------------------------------------------------------------------------
    // Criterion 4.B.2 — Guard 1: Portrait Selection
    // -------------------------------------------------------------------------

    @Test
    fun selectPortraitSize_prefersSmallestWidthThenTallestHeightFromMultiOrientationList() {
        val sizes = listOf(
            ResolvedWidgetSizeDp(290f, 110f),
            ResolvedWidgetSizeDp(178f, 184f)
        )
        assertEquals(
            ResolvedWidgetSizeDp(178f, 184f),
            LauncherGridEstimator.selectPortraitSize(sizes)
        )

        // Tie-break equal widths by largest height
        val tiedWidths = listOf(
            ResolvedWidgetSizeDp(180f, 120f),
            ResolvedWidgetSizeDp(180f, 184f)
        )
        assertEquals(
            ResolvedWidgetSizeDp(180f, 184f),
            LauncherGridEstimator.selectPortraitSize(tiedWidths)
        )
    }

    @Test
    fun selectPortraitSize_returnsSingleEntryDirectly() {
        assertEquals(
            ResolvedWidgetSizeDp(180f, 180f),
            LauncherGridEstimator.selectPortraitSize(listOf(ResolvedWidgetSizeDp(180f, 180f)))
        )
    }

    @Test
    fun selectPortraitSize_fallsBackToMinWidthMaxHeightWhenSizesEmpty() {
        assertEquals(
            ResolvedWidgetSizeDp(176f, 182f),
            LauncherGridEstimator.selectPortraitSize(
                sizes = emptyList(),
                minWidthDp = 176,
                maxHeightDp = 182,
                maxWidthDp = 280,
                minHeightDp = 120
            )
        )

        // Secondary fallback when minWidth/maxHeight invalid
        assertEquals(
            ResolvedWidgetSizeDp(220f, 140f),
            LauncherGridEstimator.selectPortraitSize(
                sizes = listOf(ResolvedWidgetSizeDp(0f, 100f), ResolvedWidgetSizeDp(-10f, 50f)),
                minWidthDp = 0,
                maxHeightDp = 0,
                maxWidthDp = 220,
                minHeightDp = 140
            )
        )

        assertNull(LauncherGridEstimator.selectPortraitSize(emptyList()))
    }

    // -------------------------------------------------------------------------
    // Criterion 4.B.3 — Guards 2 & 6: 2×2 Sanity Rejection & Capture Timing
    // -------------------------------------------------------------------------

    @Test
    fun isPlausibleInitial2x2_acceptsRealisticFourAndFiveColumn2x2Sizes() {
        assertTrue(
            LauncherGridEstimator.isPlausibleInitial2x2(
                size = ResolvedWidgetSizeDp(180f, 184f),
                screenWidthDp = 412f
            )
        )
        assertTrue(
            LauncherGridEstimator.isPlausibleInitial2x2(
                size = ResolvedWidgetSizeDp(148f, 160f),
                screenWidthDp = 412f
            )
        )
    }

    @Test
    fun isPlausibleInitial2x2_rejectsStripsWideCardsTallStripsAndInvalidValues() {
        // 4x1 strip
        assertFalse(
            LauncherGridEstimator.isPlausibleInitial2x2(ResolvedWidgetSizeDp(360f, 90f), 412f)
        )
        // 4x2 wide card
        assertFalse(
            LauncherGridEstimator.isPlausibleInitial2x2(ResolvedWidgetSizeDp(360f, 180f), 412f)
        )
        // 2x1 compact strip
        assertFalse(
            LauncherGridEstimator.isPlausibleInitial2x2(ResolvedWidgetSizeDp(170f, 80f), 412f)
        )
        // 1x4 tall strip
        assertFalse(
            LauncherGridEstimator.isPlausibleInitial2x2(ResolvedWidgetSizeDp(90f, 320f), 412f)
        )
        // Invalid/zero/NaN
        assertFalse(
            LauncherGridEstimator.isPlausibleInitial2x2(ResolvedWidgetSizeDp(180f, 180f), 0f)
        )
        assertFalse(
            LauncherGridEstimator.isPlausibleInitial2x2(ResolvedWidgetSizeDp(Float.NaN, 180f), 412f)
        )
    }

    @Test
    fun shouldCaptureInitialCalibration_enforcesPlacementWindowAndSanityCheck() {
        val createdAt = 10_000L
        val valid2x2 = ResolvedWidgetSizeDp(180f, 184f)
        val strip4x1 = ResolvedWidgetSizeDp(360f, 90f)

        assertTrue(
            LauncherGridEstimator.shouldCaptureInitialCalibration(
                createdAtMillis = createdAt,
                nowMillis = createdAt + 2_000L,
                portraitSize = valid2x2,
                portraitScreenWidthDp = 412f
            )
        )
        // Expired window (later user resize of an old widget)
        assertFalse(
            LauncherGridEstimator.shouldCaptureInitialCalibration(
                createdAtMillis = createdAt,
                nowMillis = createdAt + LauncherGridEstimator.INITIAL_CAPTURE_WINDOW_MILLIS + 1L,
                portraitSize = valid2x2,
                portraitScreenWidthDp = 412f
            )
        )
        // Untracked / existing widget
        assertFalse(
            LauncherGridEstimator.shouldCaptureInitialCalibration(
                createdAtMillis = null,
                nowMillis = createdAt + 1_000L,
                portraitSize = valid2x2,
                portraitScreenWidthDp = 412f
            )
        )
        // Non-standard launcher spawns 4x1
        assertFalse(
            LauncherGridEstimator.shouldCaptureInitialCalibration(
                createdAtMillis = createdAt,
                nowMillis = createdAt + 500L,
                portraitSize = strip4x1,
                portraitScreenWidthDp = 412f
            )
        )
    }

    // -------------------------------------------------------------------------
    // Criterion 4.B.4 — Guard 3: Screen-Change / Foldable Invalidation
    // -------------------------------------------------------------------------

    @Test
    fun isCalibrationValidForScreen_acceptsMinorVarianceAndInvalidatesOnFoldableUnfold() {
        val calibration = LauncherGridCalibration(
            measured2x2WidthDp = 180f,
            measured2x2HeightDp = 184f,
            measuredScreenWidthDp = 412f,
            measuredScreenHeightDp = 915f,
            measuredAtMillis = 1_000L
        )

        assertTrue(LauncherGridEstimator.isCalibrationValidForScreen(calibration, 412f))
        assertTrue(LauncherGridEstimator.isCalibrationValidForScreen(calibration, 400f))
        assertFalse(LauncherGridEstimator.isCalibrationValidForScreen(calibration, 720f))

        // On unfolded 720dp screen, estimator ignores stale phone calibration and matches fallback
        val estimatedWithStale = LauncherGridEstimator.estimatePresetDimensions(
            preset = GridPreset.GRID_2X2,
            calibration = calibration,
            screenWidthDp = 720f,
            screenHeightDp = 1280f
        )
        val estimatedFallback = LauncherGridEstimator.estimatePresetDimensions(
            preset = GridPreset.GRID_2X2,
            calibration = null,
            screenWidthDp = 720f,
            screenHeightDp = 1280f
        )
        assertEquals(estimatedFallback, estimatedWithStale)
    }

    @Test
    fun resolvePortraitScreenDimensions_normalizesLandscapeOrientation() {
        assertEquals(412f to 915f, LauncherGridEstimator.resolvePortraitScreenDimensions(915f, 412f))
        assertEquals(412f to 915f, LauncherGridEstimator.resolvePortraitScreenDimensions(412f, 915f))
    }

    // -------------------------------------------------------------------------
    // Criterion 4.B.5 — Gap-Aware Estimation Accuracy & Guard 5 (Max Clamping)
    // -------------------------------------------------------------------------

    @Test
    fun calibratedGapAwareEstimation_reproduces2x2AndComputesExactStripsAndClamps() {
        val calibration = LauncherGridCalibration(
            measured2x2WidthDp = 180f,
            measured2x2HeightDp = 184f,
            measuredScreenWidthDp = 412f,
            measuredScreenHeightDp = 915f,
            measuredAtMillis = 1_000L
        )

        val est2x2 = LauncherGridEstimator.estimatePresetDimensions(GridPreset.GRID_2X2, calibration, 412f, 915f)
        assertEquals(180f, est2x2.widthDp, 0.5f)
        assertEquals(184f, est2x2.heightDp, 0.5f)

        val est2x1 = LauncherGridEstimator.estimatePresetDimensions(GridPreset.GRID_2X1, calibration, 412f, 915f)
        assertEquals(180f, est2x1.widthDp, 0.5f)
        assertEquals(88f, est2x1.heightDp, 0.01f) // (184 - 8) / 2 = 88dp, not 92dp

        val est4x1 = LauncherGridEstimator.estimatePresetDimensions(GridPreset.GRID_4X1, calibration, 412f, 915f)
        assertEquals(368f, est4x1.widthDp, 0.01f) // 4 * 86 + 3 * 8 = 368dp
        assertTrue(est4x1.widthDp <= 412f - 16f)
        assertTrue(est4x1.widthDp <= 420f)

        val est4x3 = LauncherGridEstimator.estimatePresetDimensions(GridPreset.GRID_4X3, calibration, 412f, 915f)
        assertTrue(est4x3.heightDp <= 280f)
    }

    @Test
    fun guard5_clampsWidePresetsToNarrowScreenWidthMinusMargin() {
        val narrowCalibration = LauncherGridCalibration(
            measured2x2WidthDp = 180f,
            measured2x2HeightDp = 184f,
            measuredScreenWidthDp = 360f,
            measuredScreenHeightDp = 800f,
            measuredAtMillis = 1_000L
        )
        val est4x1Calibrated = LauncherGridEstimator.estimatePresetDimensions(
            preset = GridPreset.GRID_4X1,
            calibration = narrowCalibration,
            screenWidthDp = 360f,
            screenHeightDp = 800f
        )
        assertEquals(344f, est4x1Calibrated.widthDp, 0.01f)
        assertTrue(est4x1Calibrated.widthDp <= 360f - 16f)

        val est4x1Uncalibrated = LauncherGridEstimator.estimatePresetDimensions(
            preset = GridPreset.GRID_4X1,
            calibration = null,
            screenWidthDp = 360f,
            screenHeightDp = 800f
        )
        assertTrue(est4x1Uncalibrated.widthDp <= 344f)
    }

    // -------------------------------------------------------------------------
    // Criterion 4.B.6 — Uncalibrated Fallback
    // -------------------------------------------------------------------------

    @Test
    fun uncalibratedFallback_producesStrictlyIncreasingDimensionsAndExpectedBreakpoints() {
        val presets360 = LauncherGridEstimator.estimateAllPresets(
            calibration = null,
            screenWidthDp = 360f,
            screenHeightDp = 800f
        )
        assertTrue(presets360.getValue(GridPreset.GRID_2X1).widthDp < presets360.getValue(GridPreset.GRID_3X1).widthDp)
        assertTrue(presets360.getValue(GridPreset.GRID_3X1).widthDp < presets360.getValue(GridPreset.GRID_4X1).widthDp)
        assertTrue(presets360.getValue(GridPreset.GRID_2X1).heightDp < presets360.getValue(GridPreset.GRID_2X2).heightDp)
        assertTrue(presets360.getValue(GridPreset.GRID_2X2).heightDp < presets360.getValue(GridPreset.GRID_4X3).heightDp)

        assertEquals(
            WidgetBreakpoint.COMPACT,
            WidgetInteractionLogic.resolveBreakpoint(
                presets360.getValue(GridPreset.GRID_2X1).widthDp,
                presets360.getValue(GridPreset.GRID_2X1).heightDp
            )
        )
        assertEquals(
            WidgetBreakpoint.WIDE_STRIP,
            WidgetInteractionLogic.resolveBreakpoint(
                presets360.getValue(GridPreset.GRID_3X1).widthDp,
                presets360.getValue(GridPreset.GRID_3X1).heightDp
            )
        )
        assertEquals(
            WidgetBreakpoint.WIDE_STRIP,
            WidgetInteractionLogic.resolveBreakpoint(
                presets360.getValue(GridPreset.GRID_4X1).widthDp,
                presets360.getValue(GridPreset.GRID_4X1).heightDp
            )
        )
        assertEquals(
            WidgetBreakpoint.SQUARE,
            WidgetInteractionLogic.resolveBreakpoint(
                presets360.getValue(GridPreset.GRID_2X2).widthDp,
                presets360.getValue(GridPreset.GRID_2X2).heightDp
            )
        )
        for (expanded in listOf(GridPreset.GRID_3X2, GridPreset.GRID_4X2, GridPreset.GRID_4X3)) {
            assertEquals(
                WidgetBreakpoint.EXPANDED_CARD,
                WidgetInteractionLogic.resolveBreakpoint(
                    presets360.getValue(expanded).widthDp,
                    presets360.getValue(expanded).heightDp
                )
            )
        }

        // Also verify monotonic progression on 412dp screen
        val presets412 = LauncherGridEstimator.estimateAllPresets(
            calibration = null,
            screenWidthDp = 412f,
            screenHeightDp = 915f
        )
        assertTrue(presets412.getValue(GridPreset.GRID_2X1).widthDp < presets412.getValue(GridPreset.GRID_3X1).widthDp)
        assertTrue(presets412.getValue(GridPreset.GRID_3X1).widthDp < presets412.getValue(GridPreset.GRID_4X1).widthDp)
        assertTrue(presets412.getValue(GridPreset.GRID_2X1).heightDp < presets412.getValue(GridPreset.GRID_2X2).heightDp)
        assertTrue(presets412.getValue(GridPreset.GRID_2X2).heightDp < presets412.getValue(GridPreset.GRID_4X3).heightDp)
    }

    // -------------------------------------------------------------------------
    // Criterion 4.B.7 — Guard 4: Preview Visual Scale Calculation
    // -------------------------------------------------------------------------

    @Test
    fun computePreviewVisualScale_scalesDownOnlyWhenExceedingContainerWidth() {
        assertEquals(1f, LauncherGridEstimator.computePreviewVisualScale(180f, 290f), 0.0001f)
        assertEquals(1f, LauncherGridEstimator.computePreviewVisualScale(290f, 290f), 0.0001f)

        val scale = LauncherGridEstimator.computePreviewVisualScale(368f, 290f)
        assertEquals(290f / 368f, scale, 0.0001f)
        assertTrue(scale > 0f && scale < 1f)
        assertTrue(368f * scale <= 290f + 0.01f)

        assertEquals(290f, LauncherGridEstimator.computeMaxPreviewRenderWidthDp(312f), 0.001f)
        assertEquals(120f, LauncherGridEstimator.computeMaxPreviewRenderWidthDp(100f), 0.001f)
    }

    // -------------------------------------------------------------------------
    // Criterion 4.B.8 — SettingsStore Persistence Round-Trip & Corrupt JSON
    // -------------------------------------------------------------------------

    @Test
    fun settingsStore_persistsReloadsAndHandlesCorruptCalibrationJson() {
        val prefs = InMemorySharedPreferences()
        val store = SettingsStore(prefs)

        assertNull(store.currentLauncherGridCalibration())
        assertNull(store.launcherGridCalibration.value)

        val calibration = LauncherGridCalibration(
            measured2x2WidthDp = 176f,
            measured2x2HeightDp = 182f,
            measuredScreenWidthDp = 412f,
            measuredScreenHeightDp = 915f,
            measuredAtMillis = 1_700_000_000_000L
        )
        store.saveLauncherGridCalibration(calibration)

        assertEquals(calibration, store.currentLauncherGridCalibration())
        assertEquals(calibration, store.launcherGridCalibration.value)

        // Fresh SettingsStore instance reading from the same SharedPreferences reloads identically
        val reloadedStore = SettingsStore(prefs)
        assertEquals(calibration, reloadedStore.currentLauncherGridCalibration())

        // Corrupt JSON gracefully falls back to null without throwing
        prefs.edit()
            .putString(SettingsStore.KEY_LAUNCHER_GRID_CALIBRATION_JSON, "{not-valid-json")
            .apply()
        val corruptStore = SettingsStore(prefs)
        assertNull(corruptStore.currentLauncherGridCalibration())
        assertNull(corruptStore.launcherGridCalibration.value)
    }

    private class InMemorySharedPreferences : SharedPreferences {
        private val data = LinkedHashMap<String, Any?>()

        override fun getAll(): MutableMap<String, *> = HashMap(data)
        override fun getString(key: String?, defValue: String?): String? =
            (data[key] as? String) ?: defValue
        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? {
            @Suppress("UNCHECKED_CAST")
            return (data[key] as? MutableSet<String>) ?: defValues
        }
        override fun getInt(key: String?, defValue: Int): Int = (data[key] as? Int) ?: defValue
        override fun getLong(key: String?, defValue: Long): Long = (data[key] as? Long) ?: defValue
        override fun getFloat(key: String?, defValue: Float): Float = (data[key] as? Float) ?: defValue
        override fun getBoolean(key: String?, defValue: Boolean): Boolean = (data[key] as? Boolean) ?: defValue
        override fun contains(key: String?): Boolean = data.containsKey(key)
        override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
        override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit

        override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
            private val pending = LinkedHashMap<String, Any?>()
            private var clearAll = false

            override fun putString(key: String?, value: String?): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = value
            }
            override fun putStringSet(key: String?, values: MutableSet<String>?): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = values
            }
            override fun putInt(key: String?, value: Int): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = value
            }
            override fun putLong(key: String?, value: Long): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = value
            }
            override fun putFloat(key: String?, value: Float): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = value
            }
            override fun putBoolean(key: String?, value: Boolean): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = value
            }
            override fun remove(key: String?): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = null
            }
            override fun clear(): SharedPreferences.Editor = apply { clearAll = true }
            override fun commit(): Boolean {
                apply()
                return true
            }
            override fun apply() {
                if (clearAll) data.clear()
                for ((k, v) in pending) {
                    if (v == null) data.remove(k) else data[k] = v
                }
            }
        }
    }
}
