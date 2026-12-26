package io.github.gonnavrem.mandarinwidget.ui.studio

import io.github.gonnavrem.mandarinwidget.data.repository.PoolSelector
import io.github.gonnavrem.mandarinwidget.domain.model.SelectedListScope
import io.github.gonnavrem.mandarinwidget.domain.model.WidgetBreakpoint
import io.github.gonnavrem.mandarinwidget.widget.LauncherGridCalibration
import io.github.gonnavrem.mandarinwidget.widget.LauncherGridEstimator
import io.github.gonnavrem.mandarinwidget.widget.ResolvedWidgetSizeDp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StudioLogicTest {

    // -------------------------------------------------------------------------
    // GridSnapCalculator — All 7 valid grid presets & drag-delta snapping
    // -------------------------------------------------------------------------

    @Test
    fun allSevenGridPresetsSnapToThemselvesWithZeroDelta() {
        assertEquals(7, GridPreset.entries.size)
        for (preset in GridPreset.entries) {
            assertEquals(preset, GridSnapCalculator.snapToNearest(preset.widthDp, preset.heightDp))
            assertEquals(preset, GridSnapCalculator.snapFromDrag(preset, 0f, 0f))
        }
    }

    @Test
    fun dragDeltasSnapCleanlyAcrossAllSevenGridPresets() {
        // Start from 2x1 and drag to every other preset
        assertEquals(
            GridPreset.GRID_3X1,
            GridSnapCalculator.snapFromDrag(GridPreset.GRID_2X1, deltaWidthDp = 76f, deltaHeightDp = 0f)
        )
        assertEquals(
            GridPreset.GRID_4X1,
            GridSnapCalculator.snapFromDrag(GridPreset.GRID_2X1, deltaWidthDp = 156f, deltaHeightDp = 4f)
        )
        assertEquals(
            GridPreset.GRID_2X2,
            GridSnapCalculator.snapFromDrag(GridPreset.GRID_2X1, deltaWidthDp = 12f, deltaHeightDp = 84f)
        )
        assertEquals(
            GridPreset.GRID_3X2,
            GridSnapCalculator.snapFromDrag(GridPreset.GRID_2X1, deltaWidthDp = 88f, deltaHeightDp = 84f)
        )
        assertEquals(
            GridPreset.GRID_4X2,
            GridSnapCalculator.snapFromDrag(GridPreset.GRID_2X1, deltaWidthDp = 164f, deltaHeightDp = 92f)
        )
        assertEquals(
            GridPreset.GRID_4X3,
            GridSnapCalculator.snapFromDrag(GridPreset.GRID_2X1, deltaWidthDp = 164f, deltaHeightDp = 164f)
        )

        // Reverse drag from 4x3 back down to 2x1
        assertEquals(
            GridPreset.GRID_2X1,
            GridSnapCalculator.snapFromDrag(GridPreset.GRID_4X3, deltaWidthDp = -170f, deltaHeightDp = -170f)
        )
    }

    @Test
    fun extremeDragDeltasClampToSmallestAndLargestPresets() {
        assertEquals(
            GridPreset.GRID_2X1,
            GridSnapCalculator.snapFromDrag(GridPreset.GRID_2X2, deltaWidthDp = -500f, deltaHeightDp = -500f)
        )
        assertEquals(
            GridPreset.GRID_4X3,
            GridSnapCalculator.snapFromDrag(GridPreset.GRID_2X1, deltaWidthDp = 900f, deltaHeightDp = 900f)
        )
    }

    @Test
    fun gridPresetsMapToExpectedAdaptiveBreakpoints() {
        assertEquals(WidgetBreakpoint.COMPACT, GridPreset.GRID_2X1.breakpoint)
        assertEquals(WidgetBreakpoint.WIDE_STRIP, GridPreset.GRID_3X1.breakpoint)
        assertEquals(WidgetBreakpoint.WIDE_STRIP, GridPreset.GRID_4X1.breakpoint)
        assertEquals(WidgetBreakpoint.SQUARE, GridPreset.GRID_2X2.breakpoint)
        assertEquals(WidgetBreakpoint.EXPANDED_CARD, GridPreset.GRID_3X2.breakpoint)
        assertEquals(WidgetBreakpoint.EXPANDED_CARD, GridPreset.GRID_4X2.breakpoint)
        assertEquals(WidgetBreakpoint.EXPANDED_CARD, GridPreset.GRID_4X3.breakpoint)
    }

    // -------------------------------------------------------------------------
    // SourceSelectionLogic — Tri-state computation for leveled, flat & mixed lists
    // -------------------------------------------------------------------------

    @Test
    fun leveledListTriStateComputesOffIndeterminateAndAll() {
        val hsk = PoolSelector.analyzeLevelCounts(
            mapOf("HSK 1" to 300, "HSK 2" to 400, "HSK 3" to 500)
        )
        assertFalse(hsk.isFlat)

        assertEquals(
            ListSelectionTriState.OFF,
            SourceSelectionLogic.computeTriState(hsk, null)
        )
        assertEquals(
            ListSelectionTriState.OFF,
            SourceSelectionLogic.computeTriState(hsk, SelectedListScope(includeAll = false, levels = emptySet()))
        )
        assertEquals(
            ListSelectionTriState.INDETERMINATE,
            SourceSelectionLogic.computeTriState(hsk, SelectedListScope(includeAll = false, levels = setOf("HSK 1")))
        )
        assertEquals(
            ListSelectionTriState.ALL,
            SourceSelectionLogic.computeTriState(
                hsk,
                SelectedListScope(includeAll = false, levels = setOf("HSK 1", "HSK 2", "HSK 3"))
            )
        )
        assertEquals(
            ListSelectionTriState.ALL,
            SourceSelectionLogic.computeTriState(hsk, SelectedListScope(includeAll = true))
        )
    }

    @Test
    fun flatListTriStateIsStrictlyOffOrAllNeverIndeterminate() {
        val flat = PoolSelector.analyzeLevelCounts(mapOf("" to 42))
        assertTrue(flat.isFlat)
        assertTrue(flat.selectableLevels.isEmpty())

        assertEquals(
            ListSelectionTriState.OFF,
            SourceSelectionLogic.computeTriState(flat, null)
        )
        assertEquals(
            ListSelectionTriState.OFF,
            SourceSelectionLogic.computeTriState(flat, SelectedListScope(includeAll = false, levels = setOf("")))
        )
        assertEquals(
            ListSelectionTriState.ALL,
            SourceSelectionLogic.computeTriState(flat, SelectedListScope(includeAll = true))
        )

        // Toggle flat list on and off
        val enabled = SourceSelectionLogic.toggleList(emptyMap(), "custom_flat", flat)
        assertEquals(SelectedListScope(includeAll = true), enabled["custom_flat"])
        val disabled = SourceSelectionLogic.toggleList(enabled, "custom_flat", flat)
        assertNull(disabled["custom_flat"])
    }

    @Test
    fun mixedListTriStateHandlesNamedLevelsAndUnleveledEntries() {
        val mixed = PoolSelector.analyzeLevelCounts(
            mapOf("Food" to 12, "Travel" to 8, "" to 5)
        )
        assertFalse(mixed.isFlat)
        assertTrue(mixed.isMixed)
        assertEquals(listOf("Food", "Travel", ""), mixed.selectableLevels)

        // Only named levels selected (missing "" unleveled) -> INDETERMINATE
        val partialScope = SelectedListScope(includeAll = false, levels = setOf("Food", "Travel"))
        assertEquals(
            ListSelectionTriState.INDETERMINATE,
            SourceSelectionLogic.computeTriState(mixed, partialScope)
        )
        assertEquals(2, SourceSelectionLogic.selectedLevelCount(mixed, partialScope))

        // Toggling "" unleveled on completes all 3 selectable levels -> collapses to includeAll = true
        val allSelected = SourceSelectionLogic.toggleLevel(
            currentSources = mapOf("mixed_1" to partialScope),
            listId = "mixed_1",
            structure = mixed,
            level = ""
        )
        assertEquals(SelectedListScope(includeAll = true), allSelected["mixed_1"])
        assertEquals(
            ListSelectionTriState.ALL,
            SourceSelectionLogic.computeTriState(mixed, allSelected["mixed_1"])
        )

        // Toggling one level off from includeAll = true transitions cleanly to INDETERMINATE
        val backToPartial = SourceSelectionLogic.toggleLevel(
            currentSources = allSelected,
            listId = "mixed_1",
            structure = mixed,
            level = "Travel"
        )
        assertEquals(
            SelectedListScope(includeAll = false, levels = setOf("Food", "")),
            backToPartial["mixed_1"]
        )
        assertEquals(
            ListSelectionTriState.INDETERMINATE,
            SourceSelectionLogic.computeTriState(mixed, backToPartial["mixed_1"])
        )
    }

    @Test
    fun toggleListTransitionsFromIndeterminateToAllAndFromAllToOff() {
        val hsk = PoolSelector.analyzeLevelCounts(mapOf("HSK 1" to 100, "HSK 2" to 200))
        val indeterminate = mapOf("hsk3" to SelectedListScope(includeAll = false, levels = setOf("HSK 1")))

        val promoted = SourceSelectionLogic.toggleList(indeterminate, "hsk3", hsk)
        assertEquals(SelectedListScope(includeAll = true), promoted["hsk3"])

        val cleared = SourceSelectionLogic.toggleList(promoted, "hsk3", hsk)
        assertNull(cleared["hsk3"])
    }

    @Test
    fun selectedWordCountReflectsScopeAccurately() {
        val mixed = PoolSelector.analyzeLevelCounts(
            mapOf("HSK 1" to 500, "HSK 2" to 772, "HSK 3" to 973)
        )
        assertEquals(0, SourceSelectionLogic.selectedWordCount(mixed, null))
        assertEquals(
            500,
            SourceSelectionLogic.selectedWordCount(mixed, SelectedListScope(includeAll = false, levels = setOf("HSK 1")))
        )
        assertEquals(
            1272,
            SourceSelectionLogic.selectedWordCount(
                mixed,
                SelectedListScope(includeAll = false, levels = setOf("HSK 1", "HSK 2"))
            )
        )
        assertEquals(
            2245,
            SourceSelectionLogic.selectedWordCount(mixed, SelectedListScope(includeAll = true))
        )
    }

    // -------------------------------------------------------------------------
    // Dynamic Calibrated GridSnapCalculator & Active Widget Exact Size in Studio
    // -------------------------------------------------------------------------

    @Test
    fun dynamicGridSnapCalculator_snapsAccuratelyAcrossCalibratedPresetSizes() {
        val calibration = LauncherGridCalibration(
            measured2x2WidthDp = 180f,
            measured2x2HeightDp = 184f,
            measuredScreenWidthDp = 412f,
            measuredScreenHeightDp = 915f,
            measuredAtMillis = 1_000L
        )
        val presetSizes = LauncherGridEstimator.estimateAllPresets(calibration, 412f, 915f)
        for (preset in GridPreset.entries) {
            val size = presetSizes.getValue(preset)
            assertEquals(
                preset,
                GridSnapCalculator.snapToNearest(size.widthDp, size.heightDp, presetSizes)
            )
        }
        assertEquals(
            GridPreset.GRID_4X1,
            GridSnapCalculator.snapToNearest(366f, 90f, presetSizes)
        )
    }

    @Test
    fun studioPreviewSizeLogic_usesActualWidgetSizeSwitchesToPresetAndResetsOnNewDraft() {
        val calibration = LauncherGridCalibration(
            measured2x2WidthDp = 180f,
            measured2x2HeightDp = 184f,
            measuredScreenWidthDp = 412f,
            measuredScreenHeightDp = 915f,
            measuredAtMillis = 1_000L
        )
        val presetSizes = LauncherGridEstimator.estimateAllPresets(calibration, 412f, 915f)
        val actualSize = ResolvedWidgetSizeDp(184f, 188f)

        // Editing an active widget activates exact actual size
        val editingState = StudioPreviewSizeLogic.applyActiveWidgetSelection(
            state = WidgetStudioUiState(launcherCalibration = calibration),
            mode = StudioTargetMode.EditingWidget(widgetId = 7),
            actualSizeDp = actualSize,
            presetSizes = presetSizes
        )
        assertEquals(StudioTargetMode.EditingWidget(7), editingState.mode)
        assertEquals(actualSize, editingState.activeWidgetActualSizeDp)
        assertTrue(editingState.useActualWidgetSize)
        assertEquals(GridPreset.GRID_2X2, editingState.gridPreset)
        assertEquals(actualSize, StudioPreviewSizeLogic.resolvePreviewDimensions(editingState, presetSizes))

        // Selecting a grid preset turns off actual-size mode while preserving activeWidgetActualSizeDp
        val presetState = StudioPreviewSizeLogic.applySelectGridPreset(editingState, GridPreset.GRID_4X1)
        assertFalse(presetState.useActualWidgetSize)
        assertEquals(GridPreset.GRID_4X1, presetState.gridPreset)
        assertEquals(actualSize, presetState.activeWidgetActualSizeDp)
        assertEquals(
            presetSizes.getValue(GridPreset.GRID_4X1),
            StudioPreviewSizeLogic.resolvePreviewDimensions(presetState, presetSizes)
        )

        // Tapping "Actual" restores the active widget's exact launcher size
        val restoredActual = StudioPreviewSizeLogic.applyUseActualWidgetSize(presetState)
        assertTrue(restoredActual.useActualWidgetSize)
        assertEquals(actualSize, StudioPreviewSizeLogic.resolvePreviewDimensions(restoredActual, presetSizes))

        // Configuring a widget also uses actual launcher size
        val configureActual = ResolvedWidgetSizeDp(362f, 92f)
        val configureState = StudioPreviewSizeLogic.applyActiveWidgetSelection(
            state = WidgetStudioUiState(launcherCalibration = calibration),
            mode = StudioTargetMode.ConfigureWidget(widgetId = 9),
            actualSizeDp = configureActual,
            presetSizes = presetSizes
        )
        assertEquals(StudioTargetMode.ConfigureWidget(9), configureState.mode)
        assertEquals(configureActual, configureState.activeWidgetActualSizeDp)
        assertTrue(configureState.useActualWidgetSize)
        assertEquals(GridPreset.GRID_4X1, configureState.gridPreset)
        assertEquals(configureActual, StudioPreviewSizeLogic.resolvePreviewDimensions(configureState, presetSizes))

        // Switching to New Draft resets actual size and flag
        val newDraftState = StudioPreviewSizeLogic.applySelectNewDraft(configureState)
        assertEquals(StudioTargetMode.NewDraft, newDraftState.mode)
        assertNull(newDraftState.activeWidgetActualSizeDp)
        assertFalse(newDraftState.useActualWidgetSize)

        // When launcher reports null size for an active widget, falls back to preset size
        val unknownSizeState = StudioPreviewSizeLogic.applyActiveWidgetSelection(
            state = WidgetStudioUiState(gridPreset = GridPreset.GRID_2X2),
            mode = StudioTargetMode.EditingWidget(widgetId = 12),
            actualSizeDp = null,
            presetSizes = presetSizes
        )
        assertNull(unknownSizeState.activeWidgetActualSizeDp)
        assertFalse(unknownSizeState.useActualWidgetSize)
        assertEquals(
            presetSizes.getValue(GridPreset.GRID_2X2),
            StudioPreviewSizeLogic.resolvePreviewDimensions(unknownSizeState, presetSizes)
        )

        // When launcher size becomes available later on resume, actual-size mode activates automatically
        val refreshedLater = StudioPreviewSizeLogic.applyRefreshedActiveWidgetSize(
            state = unknownSizeState,
            refreshedSizeDp = ResolvedWidgetSizeDp(360f, 90f),
            presetSizes = presetSizes
        )
        assertEquals(ResolvedWidgetSizeDp(360f, 90f), refreshedLater.activeWidgetActualSizeDp)
        assertTrue(refreshedLater.useActualWidgetSize)
        assertEquals(GridPreset.GRID_4X1, refreshedLater.gridPreset)
        assertEquals(
            ResolvedWidgetSizeDp(360f, 90f),
            StudioPreviewSizeLogic.resolvePreviewDimensions(refreshedLater, presetSizes)
        )

        // If user explicitly switched to a preset, a subsequent refresh updates actualSize without hijacking preset mode
        val userPickedPreset = StudioPreviewSizeLogic.applySelectGridPreset(refreshedLater, GridPreset.GRID_2X2)
        val refreshedWhileInPreset = StudioPreviewSizeLogic.applyRefreshedActiveWidgetSize(
            state = userPickedPreset,
            refreshedSizeDp = ResolvedWidgetSizeDp(364f, 92f),
            presetSizes = presetSizes
        )
        assertEquals(ResolvedWidgetSizeDp(364f, 92f), refreshedWhileInPreset.activeWidgetActualSizeDp)
        assertFalse(refreshedWhileInPreset.useActualWidgetSize)
        assertEquals(GridPreset.GRID_2X2, refreshedWhileInPreset.gridPreset)
    }
}
