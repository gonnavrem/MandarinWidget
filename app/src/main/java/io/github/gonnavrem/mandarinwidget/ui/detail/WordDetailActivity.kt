package io.github.gonnavrem.mandarinwidget.ui.detail

import android.appwidget.AppWidgetManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.github.gonnavrem.mandarinwidget.MandarinApplication
import io.github.gonnavrem.mandarinwidget.R
import io.github.gonnavrem.mandarinwidget.domain.model.BuiltinListIds
import io.github.gonnavrem.mandarinwidget.domain.model.HanziFont
import io.github.gonnavrem.mandarinwidget.domain.model.ToneColorTarget
import io.github.gonnavrem.mandarinwidget.domain.model.TonePalette
import io.github.gonnavrem.mandarinwidget.domain.model.VocabWord
import io.github.gonnavrem.mandarinwidget.ui.theme.MandarinWidgetTheme
import io.github.gonnavrem.mandarinwidget.widget.MandarinWidgetProvider

/**
 * Translucent bottom-sheet host launched when tapping a widget word under
 * [io.github.gonnavrem.mandarinwidget.domain.model.HanziTapAction.IN_APP_DETAIL].
 */
class WordDetailActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val wordId = intent.getLongExtra(MandarinWidgetProvider.EXTRA_WORD_ID, -1L)
        val widgetId = intent.getIntExtra(
            MandarinWidgetProvider.EXTRA_WIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        )

        if (wordId <= 0L) {
            finish()
            return
        }

        val repository = MandarinApplication.from(this).container.repository
        repository.ensureSeededBlocking()
        val word = repository.getWordById(wordId)
        if (word == null) {
            Toast.makeText(this, getString(R.string.detail_word_not_found), Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        val widgetConfig = if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            repository.getWidgetInstance(widgetId)?.config
        } else {
            null
        }
        val tags = buildWordTags(word, repository.findWordsByHanzi(word.simplified))

        setContent {
            MandarinWidgetTheme {
                val settings by repository.settings.collectAsState()
                var progress by remember { mutableStateOf(repository.getWordProgress(word.simplified)) }

                WordDetailSheet(
                    word = word,
                    progress = progress,
                    tags = tags,
                    settings = settings,
                    hanziFont = widgetConfig?.hanziFont ?: HanziFont.SYSTEM_SANS,
                    toneColorTarget = widgetConfig?.toneColorTarget ?: ToneColorTarget.BOTH,
                    tonePalette = widgetConfig?.tonePalette ?: TonePalette.PLECO_CLASSIC,
                    onToggleFavorite = {
                        progress = repository.toggleFavorite(word.simplified)
                    },
                    onMarkKnown = {
                        progress = repository.markWordKnown(word.simplified)
                    },
                    onResetSrs = {
                        progress = repository.resetWordProgress(word.simplified)
                    },
                    onDismiss = { finish() }
                )
            }
        }
    }

    companion object {
        fun buildWordTags(primary: VocabWord, matches: List<VocabWord>): List<String> {
            val tags = LinkedHashSet<String>()
            for (match in matches) {
                val level = match.level.trim()
                if (level.isEmpty()) continue
                when (match.listId) {
                    BuiltinListIds.HSK3 -> tags.add("HSK 3.0 · $level")
                    BuiltinListIds.HSK2 -> tags.add("HSK 2.0 · $level")
                    else -> tags.add(level)
                }
            }
            if (primary.level.isNotBlank() && tags.isEmpty()) {
                tags.add(primary.level)
            }
            return tags.toList()
        }
    }
}
