package io.github.gonnavrem.mandarinwidget.ui.settings

import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.SettingsVoice
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.gonnavrem.mandarinwidget.R
import io.github.gonnavrem.mandarinwidget.data.repository.MandarinRepository
import io.github.gonnavrem.mandarinwidget.domain.dictionary.DictionaryLauncher
import io.github.gonnavrem.mandarinwidget.domain.model.HanziTapAction
import io.github.gonnavrem.mandarinwidget.domain.model.SrsPreset
import io.github.gonnavrem.mandarinwidget.domain.model.WebDictionary
import io.github.gonnavrem.mandarinwidget.domain.srs.SrsEngine
import io.github.gonnavrem.mandarinwidget.widget.WidgetTtsSpeaker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.IOException
import kotlin.math.roundToInt

private const val TTS_SETTINGS_ACTION = "com.android.settings.TTS_SETTINGS"
private const val TTS_TEST_PHRASE = "你好，欢迎学习中文"

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    repository: MandarinRepository,
    onOpenQuickGuide: () -> Unit = {},
    onReplayOnboarding: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by repository.settings.collectAsState()
    val progressMap by repository.observeProgress().collectAsState(initial = emptyMap())
    val plecoInstalled = remember(context) { DictionaryLauncher.isPlecoInstalled(context) }

    var customUrlDraft by remember(settings.customDictionaryUrlTemplate) {
        mutableStateOf(settings.customDictionaryUrlTemplate)
    }
    var showResetConfirm by remember { mutableStateOf(false) }
    var showLicensesDialog by remember { mutableStateOf(false) }

    val ttsOpenFailedText = stringResource(R.string.settings_tts_open_failed)
    val srsResetDoneText = stringResource(R.string.settings_srs_reset_done)
    val licensesUnavailableText = stringResource(R.string.settings_licenses_unavailable)

    val now = System.currentTimeMillis()
    val masteredCount = remember(progressMap) { progressMap.values.count { it.isMastered } }
    val onCooldownCount = remember(progressMap) {
        progressMap.values.count { SrsEngine.isOnCooldown(it, now) }
    }
    val favoriteCount = remember(progressMap) { progressMap.values.count { it.isFavorite } }

    SettingsScreenContent(
        settings = settings,
        plecoInstalled = plecoInstalled,
        masteredCount = masteredCount,
        onCooldownCount = onCooldownCount,
        favoriteCount = favoriteCount,
        customUrlDraft = customUrlDraft,
        onCustomUrlChange = { value ->
            customUrlDraft = value
            repository.updateSettings { it.copy(customDictionaryUrlTemplate = value.trim()) }
        },
        onUpdateSettings = { transform -> repository.updateSettings(transform) },
        onTestTts = {
            WidgetTtsSpeaker.speak(
                context = context,
                text = TTS_TEST_PHRASE,
                speechRate = settings.ttsSpeechRate
            )
        },
        onOpenTtsSettings = {
            try {
                context.startActivity(Intent(TTS_SETTINGS_ACTION))
            } catch (_: ActivityNotFoundException) {
                try {
                    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                } catch (_: ActivityNotFoundException) {
                    Toast.makeText(
                        context,
                        ttsOpenFailedText,
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        },
        onRequestResetSrs = { showResetConfirm = true },
        onOpenQuickGuide = onOpenQuickGuide,
        onReplayOnboarding = {
            repository.updateSettings { it.copy(hasCompletedOnboarding = false) }
            onReplayOnboarding()
        },
        onOpenLicenses = { showLicensesDialog = true },
        modifier = modifier
    )

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text(stringResource(R.string.settings_srs_reset_confirm_title)) },
            text = { Text(stringResource(R.string.settings_srs_reset_confirm_body)) },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    onClick = {
                        showResetConfirm = false
                        scope.launch(Dispatchers.IO) {
                            repository.resetAllSrsProgress()
                        }
                        Toast.makeText(
                            context,
                            srsResetDoneText,
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                ) {
                    Text(stringResource(R.string.detail_action_reset_srs))
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text(stringResource(R.string.studio_cancel))
                }
            }
        )
    }

    if (showLicensesDialog) {
        val licensesText = remember(context, licensesUnavailableText) {
            try {
                context.assets.open("LICENSES.txt").bufferedReader(Charsets.UTF_8).use { it.readText() }
            } catch (_: IOException) {
                licensesUnavailableText
            }
        }
        AlertDialog(
            onDismissRequest = { showLicensesDialog = false },
            title = { Text(stringResource(R.string.settings_licenses)) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = licensesText,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showLicensesDialog = false }) {
                    Text(stringResource(R.string.studio_close))
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun SettingsScreenContent(
    settings: io.github.gonnavrem.mandarinwidget.domain.model.GlobalSettings,
    plecoInstalled: Boolean,
    masteredCount: Int,
    onCooldownCount: Int,
    favoriteCount: Int,
    customUrlDraft: String,
    onCustomUrlChange: (String) -> Unit,
    onUpdateSettings: ((io.github.gonnavrem.mandarinwidget.domain.model.GlobalSettings) -> io.github.gonnavrem.mandarinwidget.domain.model.GlobalSettings) -> Unit,
    onTestTts: () -> Unit,
    onOpenTtsSettings: () -> Unit,
    onRequestResetSrs: () -> Unit,
    onOpenQuickGuide: () -> Unit,
    onReplayOnboarding: () -> Unit,
    onOpenLicenses: () -> Unit,
    modifier: Modifier = Modifier
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(title = { Text(stringResource(R.string.settings_title)) })
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Dictionary & Tap Action
            SettingsSectionCard(title = stringResource(R.string.settings_section_dictionary)) {
                Text(
                    text = stringResource(R.string.settings_hanzi_tap_action),
                    style = MaterialTheme.typography.labelLarge
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val actions = listOf(
                        HanziTapAction.IN_APP_DETAIL to R.string.settings_tap_in_app,
                        HanziTapAction.DIRECT_PLECO to R.string.settings_tap_pleco,
                        HanziTapAction.DIRECT_WEB to R.string.settings_tap_web
                    )
                    actions.forEach { (action, labelRes) ->
                        FilterChip(
                            selected = settings.hanziTapAction == action,
                            onClick = {
                                onUpdateSettings { it.copy(hanziTapAction = action) }
                            },
                            label = { Text(stringResource(labelRes)) }
                        )
                    }
                }

                // Pleco status badge
                Surface(
                    color = if (plecoInstalled) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (plecoInstalled) Icons.Filled.CheckCircle else Icons.Filled.Info,
                            contentDescription = null,
                            tint = if (plecoInstalled) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(
                                if (plecoInstalled) R.string.settings_pleco_installed
                                else R.string.settings_pleco_not_installed
                            ),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }

                HorizontalDivider()

                Text(
                    text = stringResource(R.string.settings_web_dictionary),
                    style = MaterialTheme.typography.labelLarge
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val dicts = listOf(
                        WebDictionary.MDBG to R.string.settings_dict_mdbg,
                        WebDictionary.WIKTIONARY to R.string.settings_dict_wiktionary,
                        WebDictionary.DONG_CHINESE to R.string.settings_dict_dong,
                        WebDictionary.YELLOWBRIDGE to R.string.settings_dict_yellowbridge,
                        WebDictionary.CUSTOM to R.string.settings_dict_custom
                    )
                    dicts.forEach { (dict, labelRes) ->
                        FilterChip(
                            selected = settings.preferredWebDictionary == dict,
                            onClick = {
                                onUpdateSettings { it.copy(preferredWebDictionary = dict) }
                            },
                            label = { Text(stringResource(labelRes)) }
                        )
                    }
                }

                if (settings.preferredWebDictionary == WebDictionary.CUSTOM) {
                    val hasPlaceholder = customUrlDraft.contains(DictionaryLauncher.HANZI_PLACEHOLDER)
                    OutlinedTextField(
                        value = customUrlDraft,
                        onValueChange = onCustomUrlChange,
                        label = { Text(stringResource(R.string.settings_custom_url_label)) },
                        placeholder = { Text(stringResource(R.string.settings_custom_url_hint)) },
                        supportingText = {
                            Text(
                                text = stringResource(
                                    if (hasPlaceholder || customUrlDraft.isBlank()) {
                                        R.string.settings_custom_url_helper
                                    } else {
                                        R.string.settings_custom_url_missing_placeholder
                                    }
                                ),
                                color = if (!hasPlaceholder && customUrlDraft.isNotBlank()) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // 2. Spaced Repetition (SRS)
            SettingsSectionCard(title = stringResource(R.string.settings_section_srs)) {
                Text(
                    text = stringResource(R.string.settings_srs_preset),
                    style = MaterialTheme.typography.labelLarge
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val presets = listOf(
                        SrsPreset.STANDARD to R.string.settings_srs_standard,
                        SrsPreset.RELAXED to R.string.settings_srs_relaxed,
                        SrsPreset.INTENSIVE to R.string.settings_srs_intensive
                    )
                    presets.forEach { (preset, labelRes) ->
                        FilterChip(
                            selected = settings.srsPreset == preset,
                            onClick = {
                                onUpdateSettings { it.copy(srsPreset = preset) }
                            },
                            label = { Text(stringResource(labelRes)) }
                        )
                    }
                }

                val curveRes = when (settings.srsPreset) {
                    SrsPreset.STANDARD -> R.string.settings_srs_curve_standard
                    SrsPreset.RELAXED -> R.string.settings_srs_curve_relaxed
                    SrsPreset.INTENSIVE -> R.string.settings_srs_curve_intensive
                }
                Text(
                    text = stringResource(curveRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                HorizontalDivider()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    SrsStatPill(
                        label = stringResource(R.string.vocab_filter_mastered),
                        count = masteredCount
                    )
                    SrsStatPill(
                        label = stringResource(R.string.vocab_filter_cooldown),
                        count = onCooldownCount
                    )
                    SrsStatPill(
                        label = stringResource(R.string.vocab_filter_favorites),
                        count = favoriteCount
                    )
                }

                OutlinedButton(
                    onClick = onRequestResetSrs,
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteSweep,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.settings_srs_reset_btn))
                }
            }

            // 3. Pronunciation (TTS)
            SettingsSectionCard(title = stringResource(R.string.settings_section_tts)) {
                Text(
                    text = stringResource(R.string.settings_tts_rate, settings.ttsSpeechRate),
                    style = MaterialTheme.typography.labelLarge
                )
                Slider(
                    value = settings.ttsSpeechRate.coerceIn(0.6f, 1.2f),
                    onValueChange = { raw ->
                        val snapped = (raw * 20f).roundToInt() / 20f
                        onUpdateSettings { it.copy(ttsSpeechRate = snapped.coerceIn(0.6f, 1.2f)) }
                    },
                    valueRange = 0.6f..1.2f,
                    steps = 11
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FilledTonalButton(
                        onClick = onTestTts,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.settings_tts_test))
                    }

                    OutlinedButton(
                        onClick = onOpenTtsSettings,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SettingsVoice,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.settings_tts_system_settings))
                    }
                }
            }

            // 4. Help & About
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.settings_quick_guide)) },
                        supportingContent = { Text(stringResource(R.string.settings_quick_guide_desc)) },
                        leadingContent = {
                            Icon(Icons.AutoMirrored.Filled.HelpOutline, contentDescription = null)
                        },
                        modifier = Modifier.clickable(onClick = onOpenQuickGuide)
                    )
                    HorizontalDivider()
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.settings_replay_onboarding)) },
                        supportingContent = { Text(stringResource(R.string.settings_replay_onboarding_desc)) },
                        leadingContent = {
                            Icon(Icons.Filled.Replay, contentDescription = null)
                        },
                        modifier = Modifier.clickable(onClick = onReplayOnboarding)
                    )
                    HorizontalDivider()
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.settings_licenses)) },
                        supportingContent = { Text(stringResource(R.string.settings_licenses_desc)) },
                        leadingContent = {
                            Icon(Icons.Filled.Description, contentDescription = null)
                        },
                        modifier = Modifier.clickable(onClick = onOpenLicenses)
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
            content()
        }
    }
}

@Composable
private fun SrsStatPill(
    label: String,
    count: Int
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
