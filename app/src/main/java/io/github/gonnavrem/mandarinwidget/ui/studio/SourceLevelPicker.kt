package io.github.gonnavrem.mandarinwidget.ui.studio

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.gonnavrem.mandarinwidget.R
import io.github.gonnavrem.mandarinwidget.data.repository.ListStructure
import io.github.gonnavrem.mandarinwidget.data.repository.PoolStats
import io.github.gonnavrem.mandarinwidget.domain.model.SelectedListScope
import io.github.gonnavrem.mandarinwidget.domain.model.VocabList
import io.github.gonnavrem.mandarinwidget.ui.theme.MandarinWidgetTheme

data class VocabListWithStructure(
    val list: VocabList,
    val structure: ListStructure
)

@Composable
fun SourceLevelPicker(
    listsWithStructure: List<VocabListWithStructure>,
    selectedSources: Map<String, SelectedListScope>,
    poolStats: PoolStats,
    onToggleList: (String) -> Unit,
    onToggleLevel: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val expandedMap = remember { mutableStateMapOf<String, Boolean>() }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = stringResource(R.string.studio_sources_header),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold
        )

        // Live pool counter banner
        val isEmptyPool = poolStats.totalUniqueWords == 0
        Surface(
            color = if (isEmptyPool) {
                MaterialTheme.colorScheme.errorContainer
            } else {
                MaterialTheme.colorScheme.secondaryContainer
            },
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = if (isEmptyPool) {
                    stringResource(R.string.studio_pool_empty_warning)
                } else {
                    stringResource(
                        R.string.studio_pool_summary,
                        poolStats.totalUniqueWords,
                        poolStats.availableTodayWords
                    )
                },
                style = MaterialTheme.typography.labelLarge,
                color = if (isEmptyPool) {
                    MaterialTheme.colorScheme.onErrorContainer
                } else {
                    MaterialTheme.colorScheme.onSecondaryContainer
                },
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
            )
        }

        val cardCornerRadius = 16.dp
        val innerInset = 8.dp
        // Concentric with the card's corner center (16dp, 16dp) when padded by innerInset from the outer edge.
        val chipCornerRadius = (cardCornerRadius - innerInset).coerceAtLeast(4.dp)
        val cardShape = RoundedCornerShape(cardCornerRadius)
        val chipShape = RoundedCornerShape(chipCornerRadius)

        listsWithStructure.forEach { item ->
            val list = item.list
            val structure = item.structure
            val scope = selectedSources[list.id]
            val triState = SourceSelectionLogic.computeTriState(structure, scope)

            if (structure.isFlat) {
                // Flat list: single clean toggle row, no expand chevron and no synthetic sub-levels.
                OutlinedCard(
                    shape = cardShape,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onToggleList(list.id) }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Checkbox(
                            checked = triState == ListSelectionTriState.ALL,
                            onCheckedChange = { onToggleList(list.id) }
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = list.name,
                                style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 17.sp),
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = stringResource(R.string.studio_list_word_count, structure.totalCount),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                // Leveled or mixed list: expandable card with tri-state checkbox and concentric level chips.
                val defaultExpanded = triState == ListSelectionTriState.INDETERMINATE
                val isExpanded = expandedMap[list.id] ?: defaultExpanded
                val selectedCount = SourceSelectionLogic.selectedLevelCount(structure, scope)
                val selectedWords = SourceSelectionLogic.selectedWordCount(structure, scope)
                val totalLevels = structure.selectableLevels.size

                OutlinedCard(
                    shape = cardShape,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { expandedMap[list.id] = !isExpanded }
                                .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TriStateCheckbox(
                                state = when (triState) {
                                    ListSelectionTriState.OFF -> ToggleableState.Off
                                    ListSelectionTriState.INDETERMINATE -> ToggleableState.Indeterminate
                                    ListSelectionTriState.ALL -> ToggleableState.On
                                },
                                onClick = { onToggleList(list.id) }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = list.name,
                                    style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 17.sp),
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = stringResource(
                                        R.string.studio_list_levels_selected,
                                        selectedCount,
                                        totalLevels,
                                        selectedWords,
                                        structure.totalCount
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { expandedMap[list.id] = !isExpanded }) {
                                Icon(
                                    imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = if (isExpanded) {
                                        stringResource(R.string.studio_cd_collapse_levels)
                                    } else {
                                        stringResource(R.string.studio_cd_expand_levels)
                                    }
                                )
                            }
                        }

                        AnimatedVisibility(visible = isExpanded) {
                            AdaptiveJustifiedFlowLayout(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = innerInset, end = innerInset, bottom = innerInset),
                                horizontalSpacing = 6.dp,
                                verticalSpacing = 6.dp,
                                maxStretchPerItem = 28.dp
                            ) {
                                structure.selectableLevels.forEach { level ->
                                    val count = structure.levelCounts[level] ?: 0
                                    val displayLevel = if (level.isEmpty()) {
                                        stringResource(R.string.studio_level_unleveled)
                                    } else {
                                        level
                                    }
                                    val selected = SourceSelectionLogic.isLevelSelected(structure, scope, level)
                                    LevelChip(
                                        label = stringResource(
                                            R.string.studio_level_chip_label,
                                            displayLevel,
                                            count
                                        ),
                                        selected = selected,
                                        shape = chipShape,
                                        onClick = { onToggleLevel(list.id, level) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LevelChip(
    label: String,
    selected: Boolean,
    shape: Shape,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = shape,
        color = if (selected) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surface
        },
        contentColor = if (selected) {
            MaterialTheme.colorScheme.onSecondaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        border = if (selected) {
            null
        } else {
            BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        },
        modifier = modifier
            .heightIn(min = 36.dp)
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Packs items greedily into rows based on each item's natural width.
 * When a row's leftover horizontal space can be absorbed without adding more than
 * [maxStretchPerItem] to each item, that leftover space is distributed equally across
 * the items in the row so the row fills the full width flush to both edges.
 * Otherwise items keep their natural widths and stay start-aligned.
 */
@Composable
private fun AdaptiveJustifiedFlowLayout(
    horizontalSpacing: Dp,
    verticalSpacing: Dp,
    maxStretchPerItem: Dp,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Layout(
        content = content,
        modifier = modifier
    ) { measurables, constraints ->
        if (measurables.isEmpty()) {
            return@Layout layout(constraints.minWidth, constraints.minHeight) {}
        }

        val hSpacingPx = horizontalSpacing.roundToPx()
        val vSpacingPx = verticalSpacing.roundToPx()
        val maxStretchPx = maxStretchPerItem.roundToPx()
        val maxWidth = if (constraints.hasBoundedWidth) constraints.maxWidth else Int.MAX_VALUE

        data class IndexedItem(val measurable: Measurable, val naturalWidth: Int)

        val rows = mutableListOf<MutableList<IndexedItem>>()
        var currentRow = mutableListOf<IndexedItem>()
        var currentRowWidth = 0

        for (measurable in measurables) {
            val naturalWidth = measurable
                .maxIntrinsicWidth(Constraints.Infinity)
                .coerceAtMost(maxWidth)
            val neededWidth = if (currentRow.isEmpty()) naturalWidth else hSpacingPx + naturalWidth

            if (currentRow.isNotEmpty() && currentRowWidth + neededWidth > maxWidth) {
                rows.add(currentRow)
                currentRow = mutableListOf(IndexedItem(measurable, naturalWidth))
                currentRowWidth = naturalWidth
            } else {
                currentRow.add(IndexedItem(measurable, naturalWidth))
                currentRowWidth += neededWidth
            }
        }
        if (currentRow.isNotEmpty()) {
            rows.add(currentRow)
        }

        val placedRows = mutableListOf<List<Placeable>>()
        var totalHeight = 0
        var widestRowWidth = 0

        for (row in rows) {
            val gapsWidth = hSpacingPx * (row.size - 1)
            val naturalSum = row.sumOf { it.naturalWidth }
            val usedWidth = naturalSum + gapsWidth
            val remaining = if (maxWidth != Int.MAX_VALUE) {
                (maxWidth - usedWidth).coerceAtLeast(0)
            } else {
                0
            }

            val shouldStretch = remaining > 0 && remaining <= maxStretchPx * row.size
            val placeables = if (shouldStretch) {
                val baseExtra = remaining / row.size
                val remainder = remaining % row.size
                row.mapIndexed { index, item ->
                    val extra = baseExtra + if (index < remainder) 1 else 0
                    val targetWidth = (item.naturalWidth + extra).coerceAtLeast(0)
                    item.measurable.measure(
                        constraints.copy(
                            minWidth = targetWidth,
                            maxWidth = targetWidth,
                            minHeight = 0
                        )
                    )
                }
            } else {
                row.map { item ->
                    item.measurable.measure(
                        constraints.copy(
                            minWidth = 0,
                            maxWidth = item.naturalWidth.coerceAtMost(maxWidth),
                            minHeight = 0
                        )
                    )
                }
            }

            val rowWidth = placeables.sumOf { it.width } + gapsWidth
            val rowHeight = placeables.maxOf { it.height }
            widestRowWidth = maxOf(widestRowWidth, rowWidth)
            totalHeight += rowHeight
            placedRows.add(placeables)
        }

        if (placedRows.size > 1) {
            totalHeight += vSpacingPx * (placedRows.size - 1)
        }

        val layoutWidth = if (constraints.hasBoundedWidth) {
            maxWidth.coerceIn(constraints.minWidth, constraints.maxWidth)
        } else {
            widestRowWidth.coerceAtLeast(constraints.minWidth)
        }
        val layoutHeight = totalHeight.coerceIn(constraints.minHeight, constraints.maxHeight)

        layout(layoutWidth, layoutHeight) {
            var y = 0
            for (row in placedRows) {
                var x = 0
                val rowHeight = row.maxOf { it.height }
                for (placeable in row) {
                    placeable.placeRelative(x, y + (rowHeight - placeable.height) / 2)
                    x += placeable.width + hSpacingPx
                }
                y += rowHeight + vSpacingPx
            }
        }
    }
}

@Preview(name = "Level Grid Cases - Light", showBackground = true, widthDp = 390, heightDp = 920)
@Preview(name = "Level Grid Cases - Dark", showBackground = true, widthDp = 390, heightDp = 920, uiMode = 0x20)
@Composable
private fun SourceLevelPickerCasesPreview() {
    val previewLists = listOf(
        VocabListWithStructure(
            list = VocabList(id = "hsk3", name = "HSK 3.0 (7 levels · justified + tail)"),
            structure = ListStructure(
                isFlat = false,
                namedLevels = listOf("HSK 1", "HSK 2", "HSK 3", "HSK 4", "HSK 5", "HSK 6", "HSK 7-9"),
                hasUnleveled = false,
                levelCounts = mapOf(
                    "HSK 1" to 500,
                    "HSK 2" to 772,
                    "HSK 3" to 973,
                    "HSK 4" to 1000,
                    "HSK 5" to 1071,
                    "HSK 6" to 1140,
                    "HSK 7-9" to 5636
                ),
                totalCount = 11092
            )
        ),
        VocabListWithStructure(
            list = VocabList(id = "two_short", name = "2 short levels (cap prevents stretch)"),
            structure = ListStructure(
                isFlat = false,
                namedLevels = listOf("A1", "A2"),
                hasUnleveled = false,
                levelCounts = mapOf("A1" to 45, "A2" to 60),
                totalCount = 105
            )
        ),
        VocabListWithStructure(
            list = VocabList(id = "three_fit", name = "3 medium levels (stretched equally)"),
            structure = ListStructure(
                isFlat = false,
                namedLevels = listOf("Unit 1", "Unit 2", "Unit 3"),
                hasUnleveled = false,
                levelCounts = mapOf("Unit 1" to 120, "Unit 2" to 95, "Unit 3" to 110),
                totalCount = 325
            )
        ),
        VocabListWithStructure(
            list = VocabList(id = "mixed", name = "Mixed lengths + unleveled"),
            structure = ListStructure(
                isFlat = false,
                namedLevels = listOf("Ch. 1", "Elementary", "Ch. 3", "Intermediate Speaking", "HSK 5"),
                hasUnleveled = true,
                levelCounts = mapOf(
                    "Ch. 1" to 42,
                    "Elementary" to 180,
                    "Ch. 3" to 38,
                    "Intermediate Speaking" to 96,
                    "HSK 5" to 1071,
                    "" to 18
                ),
                totalCount = 1445
            )
        ),
        VocabListWithStructure(
            list = VocabList(id = "flat", name = "Custom Flat List (no levels)"),
            structure = ListStructure(
                isFlat = true,
                namedLevels = emptyList(),
                hasUnleveled = true,
                levelCounts = mapOf("" to 64),
                totalCount = 64
            )
        )
    )

    val selectedSources = mapOf(
        "hsk3" to SelectedListScope(includeAll = false, levels = setOf("HSK 1", "HSK 2")),
        "two_short" to SelectedListScope(includeAll = false, levels = setOf("A1")),
        "three_fit" to SelectedListScope(includeAll = false, levels = setOf("Unit 1", "Unit 3")),
        "mixed" to SelectedListScope(includeAll = false, levels = setOf("Ch. 1", "Elementary", "")),
        "flat" to SelectedListScope(includeAll = true)
    )

    MandarinWidgetTheme(dynamicColor = false) {
        Surface(color = MaterialTheme.colorScheme.background) {
            SourceLevelPicker(
                listsWithStructure = previewLists,
                selectedSources = selectedSources,
                poolStats = PoolStats(totalUniqueWords = 1861, availableTodayWords = 1640),
                onToggleList = {},
                onToggleLevel = { _, _ -> },
                modifier = Modifier.padding(16.dp)
            )
        }
    }
}
