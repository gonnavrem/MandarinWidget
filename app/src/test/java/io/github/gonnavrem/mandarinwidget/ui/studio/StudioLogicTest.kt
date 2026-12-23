package io.github.gonnavrem.mandarinwidget.ui.studio

import io.github.gonnavrem.mandarinwidget.data.repository.PoolSelector
import io.github.gonnavrem.mandarinwidget.domain.model.SelectedListScope
import io.github.gonnavrem.mandarinwidget.domain.model.WidgetBreakpoint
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
}
