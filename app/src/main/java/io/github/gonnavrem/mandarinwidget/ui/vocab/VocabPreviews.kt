package io.github.gonnavrem.mandarinwidget.ui.vocab

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.gonnavrem.mandarinwidget.data.repository.PoolSelector
import io.github.gonnavrem.mandarinwidget.domain.model.BuiltinListIds
import io.github.gonnavrem.mandarinwidget.domain.model.VocabList
import io.github.gonnavrem.mandarinwidget.domain.model.VocabWord
import io.github.gonnavrem.mandarinwidget.domain.model.WordProgress
import io.github.gonnavrem.mandarinwidget.domain.srs.SrsEngine
import io.github.gonnavrem.mandarinwidget.ui.theme.MandarinWidgetTheme

private val sampleWords = listOf(
    VocabWord(1L, BuiltinListIds.HSK3, "HSK 1", "你好", "你好", "nǐ hǎo", primaryMeaning = "hello; hi"),
    VocabWord(2L, BuiltinListIds.HSK3, "HSK 2", "机场", "機場", "jīchǎng", primaryMeaning = "airport"),
    VocabWord(3L, BuiltinListIds.HSK3, "HSK 2", "护照", "護照", "hùzhào", primaryMeaning = "passport")
)

private val sampleProgressMap = mapOf(
    "你好" to WordProgress("你好", knownStreak = 5, isMastered = true, isFavorite = true),
    "机场" to WordProgress("机场", knownStreak = 2, cooldownUntil = System.currentTimeMillis() + 2L * SrsEngine.DAY_MILLIS, isFavorite = false),
    "护照" to WordProgress("护照", knownStreak = 0, isFavorite = true)
)

@Preview(name = "Vocab Cards & Rows — Light", showBackground = true, widthDp = 390)
@Preview(name = "Vocab Cards & Rows — Dark", showBackground = true, widthDp = 390, uiMode = 0x20)
@Composable
fun VocabHubComponentsPreview() {
    val hsk3Card = VocabListCardModel(
        list = VocabList(BuiltinListIds.HSK3, "HSK 3.0", "Official HSK 3.0 syllabus (Levels 1–9)", isBuiltin = true),
        structure = PoolSelector.analyzeLevelCounts(mapOf("HSK 1" to 500, "HSK 2" to 772, "HSK 3" to 973)),
        summary = ListProgressSummary(totalWords = 2245, masteredCount = 310, onCooldownCount = 48, favoriteCount = 19)
    )
    val customCard = VocabListCardModel(
        list = VocabList("custom_travel", "Travel Essentials", "Airport, hotel and transit words", isBuiltin = false),
        structure = PoolSelector.analyzeLevelCounts(mapOf("" to 42)),
        summary = ListProgressSummary(totalWords = 42, masteredCount = 12, onCooldownCount = 6, favoriteCount = 8)
    )

    MandarinWidgetTheme(dynamicColor = false) {
        Surface {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                StatusFilterRow(selected = VocabStatusFilter.ALL, onSelect = {})
                VocabListCard(model = hsk3Card, onClick = {})
                VocabListCard(model = customCard, onClick = {})
                Text(
                    text = "Sample Words",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 4.dp)
                )
                Column {
                    sampleWords.forEach { word ->
                        WordListRow(
                            word = word,
                            progress = sampleProgressMap[word.simplified],
                            editable = true,
                            onClick = {},
                            onEdit = {},
                            onDelete = {}
                        )
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}

@Preview(name = "Word Editor Dialog", showBackground = true, widthDp = 390, heightDp = 640)
@Composable
fun WordEditorDialogPreview() {
    MandarinWidgetTheme(dynamicColor = false) {
        Surface {
            WordEditorDialog(
                listId = "custom_travel",
                initialWord = sampleWords[1],
                existingLevels = listOf("Airport", "Hotel", "Food"),
                onLookupHanzi = { null },
                onSave = {},
                onDismiss = {}
            )
        }
    }
}

@Preview(name = "Import Dialog", showBackground = true, widthDp = 390, heightDp = 640)
@Composable
fun ImportDialogPreview() {
    MandarinWidgetTheme(dynamicColor = false) {
        Surface {
            ImportDialog(
                customLists = listOf(
                    VocabList("custom_travel", "Travel Essentials", isBuiltin = false)
                ),
                onLookupHanzi = { null },
                onConfirmImport = { _, _, _, _ -> },
                onDismiss = {}
            )
        }
    }
}
