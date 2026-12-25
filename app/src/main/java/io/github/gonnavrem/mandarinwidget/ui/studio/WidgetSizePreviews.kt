package io.github.gonnavrem.mandarinwidget.ui.studio

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.gonnavrem.mandarinwidget.domain.model.BuiltinListIds
import io.github.gonnavrem.mandarinwidget.domain.model.VocabWord
import io.github.gonnavrem.mandarinwidget.domain.model.WidgetBreakpoint
import io.github.gonnavrem.mandarinwidget.domain.presets.BuiltInPresets
import io.github.gonnavrem.mandarinwidget.ui.theme.MandarinWidgetTheme
import kotlin.math.roundToInt

private val sizePreviewSampleWord = VocabWord(
    id = 1L,
    listId = BuiltinListIds.HSK3,
    level = "HSK 4",
    simplified = "一举两得",
    traditional = "一舉兩得",
    pinyin = "yī jǔ liǎng dé",
    pinyinNumeric = "yi1 ju3 liang3 de2",
    meanings = listOf("to kill two birds with one stone"),
    primaryMeaning = "to kill two birds with one stone"
)

private val LightHomeBackdrop = Brush.linearGradient(
    colors = listOf(Color(0xFFDCEEFB), Color(0xFFF3E5F5), Color(0xFFFFF3E0))
)

@Composable
private fun WidgetSizePreviewFrame(
    preset: GridPreset,
    word: VocabWord = sizePreviewSampleWord,
    forceDarkMode: Boolean = false
) {
    val config = BuiltInPresets.byId(BuiltInPresets.ID_INK_PAPER_KAITI)?.config
        ?: BuiltInPresets.all.first().config
    val breakpointName = when (preset.breakpoint) {
        WidgetBreakpoint.COMPACT -> "COMPACT"
        WidgetBreakpoint.WIDE_STRIP -> "WIDE_STRIP"
        WidgetBreakpoint.SQUARE -> "SQUARE"
        WidgetBreakpoint.EXPANDED_CARD -> "EXPANDED_CARD"
    }
    MandarinWidgetTheme(darkTheme = forceDarkMode, dynamicColor = false) {
        Box(
            modifier = Modifier
                .background(LightHomeBackdrop)
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color.White.copy(alpha = 0.78f)
                ) {
                    Text(
                        text = "${preset.label} · $breakpointName · ${preset.widthDp.roundToInt()}×${preset.heightDp.roundToInt()} dp",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = Color(0xFF1E293B),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                WidgetSurfacePreviewCard(
                    config = config,
                    word = word,
                    revealStage = 2,
                    widthDp = preset.widthDp,
                    heightDp = preset.heightDp,
                    breakpoint = preset.breakpoint,
                    forceDarkMode = forceDarkMode,
                    onCardTap = {},
                    onReroll = {},
                    onMarkKnown = {},
                    onSpeakTts = {},
                    modifier = Modifier
                        .width(preset.widthDp.dp)
                        .height(preset.heightDp.dp)
                )
            }
        }
    }
}

@Preview(name = "2x1 — COMPACT (148x76 dp)", showBackground = true)
@Composable
fun WidgetSize2x1Preview() {
    WidgetSizePreviewFrame(GridPreset.GRID_2X1)
}

@Preview(name = "3x1 — WIDE_STRIP (224x76 dp)", showBackground = true)
@Composable
fun WidgetSize3x1Preview() {
    WidgetSizePreviewFrame(GridPreset.GRID_3X1)
}

@Preview(name = "4x1 — WIDE_STRIP (304x76 dp)", showBackground = true)
@Composable
fun WidgetSize4x1Preview() {
    WidgetSizePreviewFrame(GridPreset.GRID_4X1)
}

@Preview(name = "2x2 — SQUARE (164x160 dp)", showBackground = true)
@Composable
fun WidgetSize2x2Preview() {
    WidgetSizePreviewFrame(GridPreset.GRID_2X2)
}

@Preview(name = "3x2 — EXPANDED_CARD (236x160 dp)", showBackground = true)
@Composable
fun WidgetSize3x2Preview() {
    WidgetSizePreviewFrame(GridPreset.GRID_3X2)
}

@Preview(name = "4x2 — EXPANDED_CARD (312x168 dp)", showBackground = true)
@Composable
fun WidgetSize4x2Preview() {
    WidgetSizePreviewFrame(GridPreset.GRID_4X2)
}

@Preview(name = "4x3 — EXPANDED_CARD (312x240 dp)", showBackground = true)
@Composable
fun WidgetSize4x3Preview() {
    WidgetSizePreviewFrame(GridPreset.GRID_4X3)
}
