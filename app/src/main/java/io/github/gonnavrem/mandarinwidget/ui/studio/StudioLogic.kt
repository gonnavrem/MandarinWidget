package io.github.gonnavrem.mandarinwidget.ui.studio

import io.github.gonnavrem.mandarinwidget.data.repository.ListStructure
import io.github.gonnavrem.mandarinwidget.domain.model.SelectedListScope
import io.github.gonnavrem.mandarinwidget.domain.model.WidgetBreakpoint
import io.github.gonnavrem.mandarinwidget.widget.WidgetInteractionLogic
import kotlin.math.hypot

/**
 * The 7 supported launcher grid presets for the interactive Widget Studio preview stage.
 */
enum class GridPreset(
    val columns: Int,
    val rows: Int,
    val label: String,
    val widthDp: Float,
    val heightDp: Float
) {
    GRID_2X1(2, 1, "2×1", 148f, 76f),
    GRID_3X1(3, 1, "3×1", 224f, 76f),
    GRID_4X1(4, 1, "4×1", 304f, 76f),
    GRID_2X2(2, 2, "2×2", 164f, 160f),
    GRID_3X2(3, 2, "3×2", 236f, 160f),
    GRID_4X2(4, 2, "4×2", 312f, 168f),
    GRID_4X3(4, 3, "4×3", 312f, 240f);

    val breakpoint: WidgetBreakpoint
        get() = WidgetInteractionLogic.resolveBreakpoint(widthDp, heightDp)
}

enum class ListSelectionTriState {
    OFF,
    INDETERMINATE,
    ALL
}

object GridSnapCalculator {

    val minWidthDp: Float = GridPreset.GRID_2X1.widthDp - 16f
    val maxWidthDp: Float = GridPreset.GRID_4X3.widthDp + 24f
    val minHeightDp: Float = GridPreset.GRID_2X1.heightDp - 12f
    val maxHeightDp: Float = GridPreset.GRID_4X3.heightDp + 24f

    fun clampSize(widthDp: Float, heightDp: Float): Pair<Float, Float> {
        return widthDp.coerceIn(minWidthDp, maxWidthDp) to heightDp.coerceIn(minHeightDp, maxHeightDp)
    }

    /**
     * Snaps an arbitrary preview dimension (in dp) to the nearest of the 7 valid grid presets.
     */
    fun snapToNearest(widthDp: Float, heightDp: Float): GridPreset {
        val (clampedW, clampedH) = clampSize(widthDp, heightDp)
        return GridPreset.entries.minBy { preset ->
            hypot((clampedW - preset.widthDp).toDouble(), (clampedH - preset.heightDp).toDouble())
        }
    }

    /**
     * Snaps a starting [GridPreset] plus a drag delta in dp to the nearest valid grid preset.
     */
    fun snapFromDrag(
        startPreset: GridPreset,
        deltaWidthDp: Float,
        deltaHeightDp: Float
    ): GridPreset {
        return snapToNearest(
            widthDp = startPreset.widthDp + deltaWidthDp,
            heightDp = startPreset.heightDp + deltaHeightDp
        )
    }
}

object SourceSelectionLogic {

    /**
     * Computes the tri-state checkbox value (`OFF`, `INDETERMINATE`, `ALL`) for a vocabulary list
     * given its [ListStructure] and current [SelectedListScope].
     *
     * Flat lists only ever return `OFF` or `ALL` (never `INDETERMINATE`).
     */
    fun computeTriState(
        structure: ListStructure,
        scope: SelectedListScope?
    ): ListSelectionTriState {
        if (scope == null) return ListSelectionTriState.OFF
        if (structure.isFlat) {
            return if (scope.includeAll) ListSelectionTriState.ALL else ListSelectionTriState.OFF
        }
        if (scope.includeAll) return ListSelectionTriState.ALL

        val available = structure.selectableLevels
        if (available.isEmpty()) return ListSelectionTriState.OFF

        val selectedCount = available.count { it in scope.levels }
        return when {
            selectedCount <= 0 -> ListSelectionTriState.OFF
            selectedCount >= available.size -> ListSelectionTriState.ALL
            else -> ListSelectionTriState.INDETERMINATE
        }
    }

    fun isLevelSelected(
        structure: ListStructure,
        scope: SelectedListScope?,
        level: String
    ): Boolean {
        if (scope == null) return false
        if (scope.includeAll) return true
        return level in scope.levels && level in structure.selectableLevels
    }

    fun selectedLevelCount(
        structure: ListStructure,
        scope: SelectedListScope?
    ): Int {
        if (scope == null || structure.isFlat) return 0
        if (scope.includeAll) return structure.selectableLevels.size
        return structure.selectableLevels.count { it in scope.levels }
    }

    fun selectedWordCount(
        structure: ListStructure,
        scope: SelectedListScope?
    ): Int {
        if (scope == null) return 0
        if (scope.includeAll) return structure.totalCount
        if (structure.isFlat) return 0
        return structure.selectableLevels
            .filter { it in scope.levels }
            .sumOf { structure.levelCounts[it] ?: 0 }
    }

    /**
     * Toggles an entire list on/off.
     * - For flat lists: toggles between absent and `SelectedListScope(includeAll = true)`.
     * - For leveled/mixed lists: if `ALL` -> removes list; if `OFF` or `INDETERMINATE` -> sets `includeAll = true`.
     */
    fun toggleList(
        currentSources: Map<String, SelectedListScope>,
        listId: String,
        structure: ListStructure
    ): Map<String, SelectedListScope> {
        val next = currentSources.toMutableMap()
        val currentState = computeTriState(structure, currentSources[listId])
        if (currentState == ListSelectionTriState.ALL) {
            next.remove(listId)
        } else {
            next[listId] = SelectedListScope(includeAll = true)
        }
        return next
    }

    /**
     * Toggles a single level within a leveled or mixed list.
     * Automatically collapses to `includeAll = true` when all selectable levels are enabled,
     * and removes the list entry when the last level is deselected.
     */
    fun toggleLevel(
        currentSources: Map<String, SelectedListScope>,
        listId: String,
        structure: ListStructure,
        level: String
    ): Map<String, SelectedListScope> {
        if (structure.isFlat) {
            return toggleList(currentSources, listId, structure)
        }
        val available = structure.selectableLevels.toSet()
        if (level !in available) return currentSources

        val currentScope = currentSources[listId]
        val currentEffective: MutableSet<String> = when {
            currentScope == null -> LinkedHashSet()
            currentScope.includeAll -> available.toMutableSet()
            else -> currentScope.levels.intersect(available).toMutableSet()
        }

        if (level in currentEffective) {
            currentEffective.remove(level)
        } else {
            currentEffective.add(level)
        }

        val next = currentSources.toMutableMap()
        when {
            currentEffective.isEmpty() -> next.remove(listId)
            currentEffective.size >= available.size -> {
                next[listId] = SelectedListScope(includeAll = true)
            }
            else -> {
                next[listId] = SelectedListScope(
                    includeAll = false,
                    levels = currentEffective.toSet()
                )
            }
        }
        return next
    }
}
