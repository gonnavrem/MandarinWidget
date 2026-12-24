package io.github.gonnavrem.mandarinwidget.ui.detail

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.gonnavrem.mandarinwidget.domain.model.BuiltinListIds
import io.github.gonnavrem.mandarinwidget.domain.model.GlobalSettings
import io.github.gonnavrem.mandarinwidget.domain.model.HanziFont
import io.github.gonnavrem.mandarinwidget.domain.model.ToneColorTarget
import io.github.gonnavrem.mandarinwidget.domain.model.TonePalette
import io.github.gonnavrem.mandarinwidget.domain.model.VocabWord
import io.github.gonnavrem.mandarinwidget.domain.model.WordProgress
import io.github.gonnavrem.mandarinwidget.domain.srs.SrsEngine
import io.github.gonnavrem.mandarinwidget.ui.theme.MandarinWidgetTheme

private val sampleDetailWord = VocabWord(
    id = 42L,
    listId = BuiltinListIds.HSK3,
    level = "HSK 2",
    simplified = "机场",
    traditional = "機場",
    pinyin = "jīchǎng",
    pinyinNumeric = "ji1chang3",
    meanings = listOf("airport", "airfield", "aerodrome"),
    primaryMeaning = "airport",
    radical = "木",
    classifiers = listOf("个", "座"),
    pos = listOf("n")
)

private val sampleProgressCooldown = WordProgress(
    simplified = "机场",
    knownStreak = 2,
    cooldownUntil = System.currentTimeMillis() + 2L * SrsEngine.DAY_MILLIS,
    isMastered = false,
    isFavorite = true,
    timesShown = 7
)

@Preview(name = "Word Detail — Light", showBackground = true, widthDp = 390)
@Preview(name = "Word Detail — Dark", showBackground = true, widthDp = 390, uiMode = 0x20)
@Composable
fun WordDetailContentPreview() {
    MandarinWidgetTheme(dynamicColor = false) {
        Surface(
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            modifier = Modifier.padding(top = 8.dp)
        ) {
            WordDetailContent(
                word = sampleDetailWord,
                progress = sampleProgressCooldown,
                tags = listOf("HSK 3.0 · HSK 2", "HSK 2.0 · HSK 3", "Travel"),
                settings = GlobalSettings(),
                hanziFont = HanziFont.KAITI_WENKAI,
                toneColorTarget = ToneColorTarget.BOTH,
                tonePalette = TonePalette.PLECO_CLASSIC,
                onToggleFavorite = {},
                onMarkKnown = {},
                onResetSrs = {}
            )
        }
    }
}
