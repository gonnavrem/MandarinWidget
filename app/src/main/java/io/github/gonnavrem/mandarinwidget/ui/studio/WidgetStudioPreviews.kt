package io.github.gonnavrem.mandarinwidget.ui.studio

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.gonnavrem.mandarinwidget.data.repository.PoolSelector
import io.github.gonnavrem.mandarinwidget.data.repository.PoolStats
import io.github.gonnavrem.mandarinwidget.domain.model.BuiltinListIds
import io.github.gonnavrem.mandarinwidget.domain.model.DisplayMode
import io.github.gonnavrem.mandarinwidget.domain.model.SelectedListScope
import io.github.gonnavrem.mandarinwidget.domain.model.VocabList
import io.github.gonnavrem.mandarinwidget.domain.model.VocabWord
import io.github.gonnavrem.mandarinwidget.domain.presets.BuiltInPresets
import io.github.gonnavrem.mandarinwidget.ui.theme.MandarinWidgetTheme

private val sampleWord = VocabWord(
    id = 1L,
    listId = BuiltinListIds.HSK3,
    level = "HSK 1",
    simplified = "学习",
    traditional = "學習",
    pinyin = "xuéxí",
    pinyinNumeric = "xue2xi2",
    meanings = listOf("to learn", "to study"),
    primaryMeaning = "to learn; to study"
)

@Preview(name = "Studio Preview — Ink & Paper (2x2)", showBackground = true, widthDp = 390)
@Composable
fun WidgetPreviewCanvasLightPreview() {
    val config = BuiltInPresets.byId(BuiltInPresets.ID_INK_PAPER_KAITI)?.config
        ?: BuiltInPresets.all.first().config
    MandarinWidgetTheme(darkTheme = false, dynamicColor = false) {
        Surface {
            WidgetPreviewCanvas(
                config = config,
                word = sampleWord,
                revealStage = 2,
                gridPreset = GridPreset.GRID_2X2,
                backdrop = PreviewBackdrop.LIGHT_HOME,
                onBackdropChange = {},
                onGridPresetChange = {},
                onCardTap = {},
                onReroll = {},
                onMarkKnown = {},
                onSpeakTts = {},
                modifier = Modifier.padding(16.dp)
            )
        }
    }
}

@Preview(name = "Studio Preview — Midnight Neon Hidden Step 0 (4x2)", showBackground = true, widthDp = 390)
@Composable
fun WidgetPreviewCanvasDarkHiddenStep0Preview() {
    val base = BuiltInPresets.byId(BuiltInPresets.ID_MIDNIGHT_NEON_TONES)?.config
        ?: BuiltInPresets.all.first().config
    val config = base.copy(displayMode = DisplayMode.HIDDEN_PROGRESSIVE)
    MandarinWidgetTheme(darkTheme = true, dynamicColor = false) {
        Surface {
            WidgetPreviewCanvas(
                config = config,
                word = sampleWord,
                revealStage = 0,
                gridPreset = GridPreset.GRID_4X2,
                backdrop = PreviewBackdrop.DARK_HOME,
                onBackdropChange = {},
                onGridPresetChange = {},
                onCardTap = {},
                onReroll = {},
                onMarkKnown = {},
                onSpeakTts = {},
                modifier = Modifier.padding(16.dp)
            )
        }
    }
}

@Preview(name = "Studio Preview — Midnight Neon Hidden Step 1 (4x2)", showBackground = true, widthDp = 390)
@Composable
fun WidgetPreviewCanvasDarkPreview() {
    val base = BuiltInPresets.byId(BuiltInPresets.ID_MIDNIGHT_NEON_TONES)?.config
        ?: BuiltInPresets.all.first().config
    val config = base.copy(displayMode = DisplayMode.HIDDEN_PROGRESSIVE)
    MandarinWidgetTheme(darkTheme = true, dynamicColor = false) {
        Surface {
            WidgetPreviewCanvas(
                config = config,
                word = sampleWord,
                revealStage = 1,
                gridPreset = GridPreset.GRID_4X2,
                backdrop = PreviewBackdrop.DARK_HOME,
                onBackdropChange = {},
                onGridPresetChange = {},
                onCardTap = {},
                onReroll = {},
                onMarkKnown = {},
                onSpeakTts = {},
                modifier = Modifier.padding(16.dp)
            )
        }
    }
}

@Preview(name = "Studio Preview — Long Text Stress (2x2)", showBackground = true, widthDp = 390)
@Composable
fun WidgetPreviewCanvasLongTextPreview() {
    val config = BuiltInPresets.byId(BuiltInPresets.ID_INK_PAPER_KAITI)?.config
        ?: BuiltInPresets.all.first().config
    val longWord = VocabWord(
        id = 2L,
        listId = "custom_idioms",
        level = "Business & Daily Negotiations",
        simplified = "一举两得",
        traditional = "一舉兩得",
        pinyin = "yī jǔ liǎng dé",
        pinyinNumeric = "yi1 ju3 liang3 de2",
        meanings = listOf("to kill two birds with one stone", "to achieve two things at one stroke"),
        primaryMeaning = "to kill two birds with one stone; to achieve two things at one stroke"
    )
    MandarinWidgetTheme(darkTheme = false, dynamicColor = false) {
        Surface {
            WidgetPreviewCanvas(
                config = config,
                word = longWord,
                revealStage = 2,
                gridPreset = GridPreset.GRID_2X2,
                backdrop = PreviewBackdrop.LIGHT_HOME,
                onBackdropChange = {},
                onGridPresetChange = {},
                onCardTap = {},
                onReroll = {},
                onMarkKnown = {},
                onSpeakTts = {},
                modifier = Modifier.padding(16.dp)
            )
        }
    }
}

@Preview(name = "Source & Level Picker", showBackground = true, widthDp = 390)
@Composable
fun SourceLevelPickerPreview() {
    val lists = listOf(
        VocabListWithStructure(
            list = VocabList(id = BuiltinListIds.HSK3, name = "HSK 3.0", isBuiltin = true),
            structure = PoolSelector.analyzeLevelCounts(
                mapOf("HSK 1" to 500, "HSK 2" to 772, "HSK 3" to 973)
            )
        ),
        VocabListWithStructure(
            list = VocabList(id = "custom_mixed", name = "Travel & Dining", isBuiltin = false),
            structure = PoolSelector.analyzeLevelCounts(
                mapOf("Airport" to 18, "Food" to 24, "" to 7)
            )
        ),
        VocabListWithStructure(
            list = VocabList(id = "custom_flat", name = "Daily Phrases", isBuiltin = false),
            structure = PoolSelector.analyzeLevelCounts(mapOf("" to 35))
        )
    )
    val selectedSources = mapOf(
        BuiltinListIds.HSK3 to SelectedListScope(includeAll = false, levels = setOf("HSK 1")),
        "custom_flat" to SelectedListScope(includeAll = true)
    )
    MandarinWidgetTheme(darkTheme = false, dynamicColor = false) {
        Surface {
            SourceLevelPicker(
                listsWithStructure = lists,
                selectedSources = selectedSources,
                poolStats = PoolStats(totalUniqueWords = 535, availableTodayWords = 492),
                onToggleList = {},
                onToggleLevel = { _, _ -> },
                modifier = Modifier.padding(16.dp)
            )
        }
    }
}
