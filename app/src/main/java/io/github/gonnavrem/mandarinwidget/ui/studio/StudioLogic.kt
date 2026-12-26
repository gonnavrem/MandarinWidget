package io.github.gonnavrem.mandarinwidget.ui.studio

import io.github.gonnavrem.mandarinwidget.data.repository.ListStructure
import io.github.gonnavrem.mandarinwidget.domain.model.SelectedListScope
import io.github.gonnavrem.mandarinwidget.domain.model.WidgetBreakpoint
import io.github.gonnavrem.mandarinwidget.widget.LauncherGridEstimator
import io.github.gonnavrem.mandarinwidget.widget.ResolvedWidgetSizeDp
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

    fun clampSize(
        widthDp: Float,
        heightDp: Float,
        presetSizes: Map<GridPreset, ResolvedWidgetSizeDp>? = null
    ): Pair<Float, Float> {
        if (presetSizes.isNullOrEmpty()) {
            return widthDp.coerceIn(minWidthDp, maxWidthDp) to heightDp.coerceIn(minHeightDp, maxHeightDp)
        }
        val dynamicMinW = (presetSizes.values.minOf { it.widthDp } - 16f).coerceAtLeast(80f)
        val dynamicMaxW = (presetSizes.values.maxOf { it.widthDp } + 24f)
            .coerceAtMost(LauncherGridEstimator.MAX_WIDGET_WIDTH_DP)
            .coerceAtLeast(dynamicMinW)
        val dynamicMinH = (presetSizes.values.minOf { it.heightDp } - 12f)
            .coerceAtLeast(LauncherGridEstimator.MIN_WIDGET_HEIGHT_DP)
        val dynamicMaxH = (presetSizes.values.maxOf { it.heightDp } + 24f)
            .coerceAtMost(LauncherGridEstimator.MAX_WIDGET_HEIGHT_DP)
            .coerceAtLeast(dynamicMinH)
        return widthDp.coerceIn(dynamicMinW, dynamicMaxW) to heightDp.coerceIn(dynamicMinH, dynamicMaxH)
    }

    /**
     * Snaps an arbitrary preview dimension (in dp) to the nearest of the 7 valid grid presets.
     */
    fun snapToNearest(
        widthDp: Float,
        heightDp: Float,
        presetSizes: Map<GridPreset, ResolvedWidgetSizeDp>? = null
    ): GridPreset {
        val (clampedW, clampedH) = clampSize(widthDp, heightDp, presetSizes)
        return GridPreset.entries.minBy { preset ->
            val target = presetSizes?.get(preset)
                ?: ResolvedWidgetSizeDp(preset.widthDp, preset.heightDp)
            hypot((clampedW - target.widthDp).toDouble(), (clampedH - target.heightDp).toDouble())
        }
    }

    /**
     * Snaps a starting [GridPreset] plus a drag delta in dp to the nearest valid grid preset.
     */
    fun snapFromDrag(
        startPreset: GridPreset,
        deltaWidthDp: Float,
        deltaHeightDp: Float,
        presetSizes: Map<GridPreset, ResolvedWidgetSizeDp>? = null
    ): GridPreset {
        val start = presetSizes?.get(startPreset)
            ?: ResolvedWidgetSizeDp(startPreset.widthDp, startPreset.heightDp)
        return snapToNearest(
            widthDp = start.widthDp + deltaWidthDp,
            heightDp = start.heightDp + deltaHeightDp,
            presetSizes = presetSizes
        )
    }
}

/**
 * Pure state-transition helpers governing active-widget exact preview sizing vs. preset sizing
 * in [WidgetStudioUiState]. Shared between [WidgetStudioViewModel] and JVM unit tests.
 */
object StudioPreviewSizeLogic {

    fun applyActiveWidgetSelection(
        state: WidgetStudioUiState,
        mode: StudioTargetMode,
        actualSizeDp: ResolvedWidgetSizeDp?,
        presetSizes: Map<GridPreset, ResolvedWidgetSizeDp>
    ): WidgetStudioUiState {
        val snappedPreset = if (actualSizeDp != null) {
            GridSnapCalculator.snapToNearest(actualSizeDp.widthDp, actualSizeDp.heightDp, presetSizes)
        } else {
            state.gridPreset
        }
        return state.copy(
            mode = mode,
            gridPreset = snappedPreset,
            activeWidgetActualSizeDp = actualSizeDp,
            useActualWidgetSize = actualSizeDp != null
        )
    }

    fun applySelectNewDraft(state: WidgetStudioUiState): WidgetStudioUiState {
        return state.copy(
            mode = StudioTargetMode.NewDraft,
            activeWidgetActualSizeDp = null,
            useActualWidgetSize = false
        )
    }

    fun applySelectGridPreset(
        state: WidgetStudioUiState,
        preset: GridPreset
    ): WidgetStudioUiState {
        return state.copy(
            gridPreset = preset,
            useActualWidgetSize = false
        )
    }

    fun applyUseActualWidgetSize(state: WidgetStudioUiState): WidgetStudioUiState {
        return if (state.activeWidgetActualSizeDp != null) {
            state.copy(useActualWidgetSize = true)
        } else {
            state
        }
    }

    fun applyRefreshedActiveWidgetSize(
        state: WidgetStudioUiState,
        refreshedSizeDp: ResolvedWidgetSizeDp?,
        presetSizes: Map<GridPreset, ResolvedWidgetSizeDp>
    ): WidgetStudioUiState {
        val nextUseActual = when {
            refreshedSizeDp == null -> false
            state.activeWidgetActualSizeDp == null -> true
            else -> state.useActualWidgetSize
        }
        val snappedPreset = if (refreshedSizeDp != null && nextUseActual) {
            GridSnapCalculator.snapToNearest(
                refreshedSizeDp.widthDp,
                refreshedSizeDp.heightDp,
                presetSizes
            )
        } else {
            state.gridPreset
        }
        return state.copy(
            activeWidgetActualSizeDp = refreshedSizeDp,
            useActualWidgetSize = nextUseActual,
            gridPreset = snappedPreset
        )
    }

    fun resolvePreviewDimensions(
        useActualWidgetSize: Boolean,
        activeWidgetActualSizeDp: ResolvedWidgetSizeDp?,
        gridPreset: GridPreset,
        presetSizes: Map<GridPreset, ResolvedWidgetSizeDp>
    ): ResolvedWidgetSizeDp {
        if (useActualWidgetSize && activeWidgetActualSizeDp != null) {
            return activeWidgetActualSizeDp
        }
        return presetSizes[gridPreset]
            ?: ResolvedWidgetSizeDp(gridPreset.widthDp, gridPreset.heightDp)
    }

    fun resolvePreviewDimensions(
        state: WidgetStudioUiState,
        presetSizes: Map<GridPreset, ResolvedWidgetSizeDp>
    ): ResolvedWidgetSizeDp {
        return resolvePreviewDimensions(
            useActualWidgetSize = state.useActualWidgetSize,
            activeWidgetActualSizeDp = state.activeWidgetActualSizeDp,
            gridPreset = state.gridPreset,
            presetSizes = presetSizes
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
