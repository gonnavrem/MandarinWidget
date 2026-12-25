package io.github.gonnavrem.mandarinwidget.ui.detail

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.gonnavrem.mandarinwidget.R
import io.github.gonnavrem.mandarinwidget.domain.dictionary.DictionaryLauncher
import io.github.gonnavrem.mandarinwidget.domain.model.GlobalSettings
import io.github.gonnavrem.mandarinwidget.domain.model.HanziFont
import io.github.gonnavrem.mandarinwidget.domain.model.ToneColorTarget
import io.github.gonnavrem.mandarinwidget.domain.model.TonePalette
import io.github.gonnavrem.mandarinwidget.domain.model.VocabWord
import io.github.gonnavrem.mandarinwidget.domain.model.WidgetConfig
import io.github.gonnavrem.mandarinwidget.domain.model.WordProgress
import io.github.gonnavrem.mandarinwidget.domain.pinyin.PinyinUtils
import io.github.gonnavrem.mandarinwidget.domain.srs.SrsEngine
import io.github.gonnavrem.mandarinwidget.ui.vocab.CooldownUnit
import io.github.gonnavrem.mandarinwidget.ui.vocab.VocabLogic
import io.github.gonnavrem.mandarinwidget.widget.WidgetTtsSpeaker
import io.github.gonnavrem.mandarinwidget.widget.render.HanziBitmapRenderer
import io.github.gonnavrem.mandarinwidget.widget.render.ResolvedWidgetColors
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WordDetailSheet(
    word: VocabWord,
    progress: WordProgress?,
    tags: List<String>,
    settings: GlobalSettings,
    hanziFont: HanziFont = HanziFont.SYSTEM_SANS,
    toneColorTarget: ToneColorTarget = ToneColorTarget.BOTH,
    tonePalette: TonePalette = TonePalette.PLECO_CLASSIC,
    onToggleFavorite: () -> Unit,
    onMarkKnown: () -> Unit,
    onResetSrs: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        WordDetailContent(
            word = word,
            progress = progress,
            tags = tags,
            settings = settings,
            hanziFont = hanziFont,
            toneColorTarget = toneColorTarget,
            tonePalette = tonePalette,
            onToggleFavorite = onToggleFavorite,
            onMarkKnown = onMarkKnown,
            onResetSrs = onResetSrs
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WordDetailContent(
    word: VocabWord,
    progress: WordProgress?,
    tags: List<String>,
    settings: GlobalSettings,
    hanziFont: HanziFont,
    toneColorTarget: ToneColorTarget,
    tonePalette: TonePalette,
    onToggleFavorite: () -> Unit,
    onMarkKnown: () -> Unit,
    onResetSrs: () -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val onSurfaceArgb = MaterialTheme.colorScheme.onSurface.toArgb()
    val primaryArgb = MaterialTheme.colorScheme.primary.toArgb()
    val onSurfaceVariantArgb = MaterialTheme.colorScheme.onSurfaceVariant.toArgb()
    val plecoInstalled = remember(context) { DictionaryLauncher.isPlecoInstalled(context) }

    val heroBitmap = remember(word.simplified, word.pinyin, hanziFont, toneColorTarget, tonePalette, onSurfaceArgb) {
        val previewConfig = WidgetConfig(
            hanziFont = hanziFont,
            hanziSizeSp = 54f,
            toneColorTarget = toneColorTarget,
            tonePalette = tonePalette
        )
        val resolvedColors = ResolvedWidgetColors(
            backgroundStartArgb = 0,
            backgroundEndArgb = 0,
            hanziColorArgb = onSurfaceArgb,
            pinyinColorArgb = primaryArgb,
            meaningColorArgb = onSurfaceVariantArgb,
            accentColorArgb = primaryArgb,
            badgeBackgroundArgb = 0,
            badgeTextArgb = primaryArgb,
            borderColorArgb = 0
        )
        HanziBitmapRenderer.renderHanziBitmap(
            context = context,
            hanzi = word.simplified,
            pinyin = word.pinyin,
            config = previewConfig,
            resolvedColors = resolvedColors,
            maxWidthPx = with(density) { 280.dp.toPx().roundToInt() },
            maxHeightPx = with(density) { 88.dp.toPx().roundToInt() },
            scaleMultiplier = 1.0f
        ).asImageBitmap()
    }

    val pinyinAnnotated = remember(word.pinyin, toneColorTarget, tonePalette, primaryArgb) {
        val colorize = toneColorTarget == ToneColorTarget.PINYIN_ONLY ||
            toneColorTarget == ToneColorTarget.BOTH
        buildAnnotatedString {
            append(word.pinyin)
            if (colorize && word.pinyin.isNotBlank()) {
                for (span in PinyinUtils.computeToneSpans(word.pinyin, tonePalette)) {
                    addStyle(
                        style = SpanStyle(color = Color(span.colorArgb)),
                        start = span.start.coerceIn(0, word.pinyin.length),
                        end = span.end.coerceIn(0, word.pinyin.length)
                    )
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp)
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Hero Hanzi + Traditional + Pinyin + Quick Actions
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Image(
                bitmap = heroBitmap,
                contentDescription = word.simplified,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp, max = 88.dp)
            )

            if (word.traditional.isNotBlank() && word.traditional != word.simplified) {
                Text(
                    text = stringResource(R.string.detail_traditional_label, word.traditional),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (word.pinyin.isNotBlank()) {
                Text(
                    text = pinyinAnnotated,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalIconButton(
                    onClick = {
                        WidgetTtsSpeaker.speak(
                            context = context,
                            text = word.simplified,
                            speechRate = settings.ttsSpeechRate
                        )
                    }
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = stringResource(R.string.detail_cd_speak)
                    )
                }

                val copiedToastText = stringResource(R.string.detail_copied_toast, word.simplified)
                FilledTonalIconButton(
                    onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        clipboard?.setPrimaryClip(ClipData.newPlainText("Hanzi", word.simplified))
                        Toast.makeText(
                            context,
                            copiedToastText,
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                ) {
                    Icon(
                        imageVector = Icons.Filled.ContentCopy,
                        contentDescription = stringResource(R.string.detail_cd_copy)
                    )
                }

                FilledTonalIconButton(onClick = onToggleFavorite) {
                    val isFav = progress?.isFavorite == true
                    Icon(
                        imageVector = if (isFav) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = stringResource(R.string.detail_cd_favorite),
                        tint = if (isFav) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
        }

        // HSK & List Tags
        if (tags.isNotEmpty()) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                tags.forEach { tag ->
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(
                            text = tag,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        HorizontalDivider()

        // Full Meanings
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = stringResource(R.string.detail_meanings_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
            val allMeanings = remember(word.meanings, word.primaryMeaning) {
                when {
                    word.meanings.isNotEmpty() -> word.meanings
                    word.primaryMeaning.isNotBlank() -> listOf(word.primaryMeaning)
                    else -> emptyList()
                }
            }
            if (allMeanings.isEmpty()) {
                Text(
                    text = stringResource(R.string.detail_no_meanings),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                allMeanings.forEachIndexed { idx, meaning ->
                    Text(
                        text = if (allMeanings.size > 1) "${idx + 1}. $meaning" else meaning,
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            }
        }

        // Radical, Classifiers, Parts of Speech
        if (word.radical.isNotBlank() || word.classifiers.isNotEmpty() || word.pos.isNotEmpty()) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (word.radical.isNotBlank()) {
                    AssistChip(
                        onClick = {},
                        enabled = false,
                        label = { Text(stringResource(R.string.detail_radical_label, word.radical)) }
                    )
                }
                if (word.classifiers.isNotEmpty()) {
                    AssistChip(
                        onClick = {},
                        enabled = false,
                        label = {
                            Text(
                                stringResource(
                                    R.string.detail_classifiers_label,
                                    word.classifiers.joinToString(", ")
                                )
                            )
                        }
                    )
                }
                if (word.pos.isNotEmpty()) {
                    AssistChip(
                        onClick = {},
                        enabled = false,
                        label = {
                            Text(
                                stringResource(
                                    R.string.detail_pos_label,
                                    word.pos.joinToString(", ")
                                )
                            )
                        }
                    )
                }
            }
        }

        // SRS Card
        SrsStatusCard(
            progress = progress,
            onMarkKnown = onMarkKnown,
            onResetSrs = onResetSrs
        )

        // External Dictionary Buttons
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        DictionaryLauncher.openPlecoOrFallback(context, word.simplified, settings)
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Translate,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.detail_open_pleco))
                }

                OutlinedButton(
                    onClick = {
                        DictionaryLauncher.openWebDictionary(
                            context = context,
                            hanzi = word.simplified,
                            dictionary = settings.preferredWebDictionary,
                            customTemplate = settings.customDictionaryUrlTemplate
                        )
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.OpenInBrowser,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.detail_open_web))
                }
            }

            if (!plecoInstalled) {
                Text(
                    text = stringResource(R.string.detail_pleco_fallback_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SrsStatusCard(
    progress: WordProgress?,
    onMarkKnown: () -> Unit,
    onResetSrs: () -> Unit
) {
    val now = System.currentTimeMillis()
    val statusText = when {
        progress == null || (progress.knownStreak == 0 && !progress.isMastered && progress.timesShown == 0) ->
            stringResource(R.string.detail_srs_status_new)
        progress.isMastered ->
            stringResource(R.string.detail_srs_status_mastered)
        SrsEngine.isOnCooldown(progress, now) -> {
            val remaining = VocabLogic.computeRemainingCooldown(progress.cooldownUntil, now)
            val formatted = when (remaining?.unit) {
                CooldownUnit.DAYS -> stringResource(R.string.detail_cooldown_days, remaining.amount)
                CooldownUnit.HOURS -> stringResource(R.string.detail_cooldown_hours, remaining.amount)
                CooldownUnit.MINUTES, null -> stringResource(R.string.detail_cooldown_minutes, remaining?.amount ?: 1L)
            }
            stringResource(R.string.detail_srs_status_cooldown, formatted)
        }
        else -> stringResource(R.string.detail_srs_status_ready, progress.knownStreak)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(R.string.detail_srs_title),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = statusText,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = stringResource(
                    R.string.detail_srs_meta,
                    progress?.knownStreak ?: 0,
                    progress?.timesShown ?: 0
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilledTonalButton(
                    onClick = onMarkKnown,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.detail_action_mark_known))
                }

                if (progress != null && (progress.knownStreak > 0 || progress.isMastered || progress.cooldownUntil > 0L)) {
                    OutlinedButton(onClick = onResetSrs) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.detail_action_reset_srs))
                    }
                }
            }
        }
    }
}
