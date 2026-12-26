package io.github.gonnavrem.mandarinwidget.ui.studio

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.gonnavrem.mandarinwidget.R
import io.github.gonnavrem.mandarinwidget.domain.model.BackgroundStyle
import io.github.gonnavrem.mandarinwidget.domain.model.ColorSchemeMode
import io.github.gonnavrem.mandarinwidget.domain.model.DisplayMode
import io.github.gonnavrem.mandarinwidget.domain.model.HanziFont
import io.github.gonnavrem.mandarinwidget.domain.model.ManualControlStyle
import io.github.gonnavrem.mandarinwidget.domain.model.RotationMode
import io.github.gonnavrem.mandarinwidget.domain.model.ScriptMode
import io.github.gonnavrem.mandarinwidget.domain.model.ToneColorTarget
import io.github.gonnavrem.mandarinwidget.domain.model.TonePalette
import io.github.gonnavrem.mandarinwidget.domain.model.WidgetConfig
import io.github.gonnavrem.mandarinwidget.domain.model.WidgetTemplate
import io.github.gonnavrem.mandarinwidget.domain.pinyin.PinyinUtils
import io.github.gonnavrem.mandarinwidget.domain.presets.BuiltInPresets
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val AUTO_INTERVAL_OPTIONS = listOf(15, 30, 60, 180, 360, 720, 1440)

private val CURATED_COLOR_SWATCHES = listOf(
    0xFF1C1B1F.toInt(),
    0xFF0F172A.toInt(),
    0xFF1E1B4B.toInt(),
    0xFF064E3B.toInt(),
    0xFF3F1D38.toInt(),
    0xFF000000.toInt(),
    0xFFF5F0E6.toInt(),
    0xFFFFFFFF.toInt(),
    0xFFE2E8F0.toInt(),
    0xFFD0BCFF.toInt(),
    0xFF38BDF8.toInt(),
    0xFF9E2A2B.toInt(),
    0xFFE53935.toInt(),
    0xFF43A047.toInt(),
    0xFF1E88E5.toInt(),
    0xFFF59E0B.toInt()
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WidgetStudioScreen(
    viewModel: WidgetStudioViewModel,
    onConfigureComplete: (() -> Unit)? = null,
    onConfigureCancel: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    var showTemplatesSheet by remember { mutableStateOf(false) }
    var showSaveTemplateDialog by remember { mutableStateOf(false) }
    var showPinUnsupportedDialog by remember { mutableStateOf(false) }
    var showLockScreenGuideSheet by remember { mutableStateOf(false) }

    val isConfigureMode = state.mode is StudioTargetMode.ConfigureWidget

    val tapOpenedMsg = stringResource(R.string.studio_preview_tap_opened)
    val knownSimulatedMsg = stringResource(R.string.studio_preview_known_simulated)
    val templateSavedMsg = stringResource(R.string.studio_template_saved)
    val changesSavedMsg = stringResource(R.string.studio_changes_saved)
    val pinRequestedMsg = stringResource(R.string.studio_pin_requested)

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (isConfigureMode) {
                            stringResource(R.string.studio_configure_title)
                        } else {
                            stringResource(R.string.studio_title)
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                actions = {
                    if (isConfigureMode && onConfigureCancel != null) {
                        TextButton(onClick = onConfigureCancel) {
                            Text(stringResource(R.string.studio_cancel))
                        }
                    } else {
                        TextButton(onClick = { showTemplatesSheet = true }) {
                            Icon(
                                imageVector = Icons.Rounded.Style,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.studio_templates))
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top context switcher (New Draft / Active Widgets / Templates)
            if (!isConfigureMode) {
                item(key = "switcher") {
                    StudioContextSwitcher(
                        mode = state.mode,
                        activeWidgets = state.activeWidgets,
                        onSelectNewDraft = { viewModel.selectNewDraft() },
                        onSelectActiveWidget = { viewModel.selectActiveWidget(it) },
                        onOpenTemplates = { showTemplatesSheet = true }
                    )
                }
            }

            // Contextual micro-hint when 0 widgets are placed
            if (!isConfigureMode && state.activeWidgets.isEmpty()) {
                item(key = "micro_hint") {
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.studio_micro_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                    }
                }
            }

            // Interactive Resizable Preview Stage
            item(key = "preview_canvas") {
                WidgetPreviewCanvas(
                    config = state.config,
                    word = state.previewWord,
                    revealStage = state.previewRevealStage,
                    gridPreset = state.gridPreset,
                    activeWidgetActualSizeDp = state.activeWidgetActualSizeDp,
                    useActualWidgetSize = state.useActualWidgetSize,
                    launcherCalibration = state.launcherCalibration,
                    backdrop = state.backdrop,
                    onBackdropChange = { viewModel.setBackdrop(it) },
                    onGridPresetChange = { viewModel.setGridPreset(it) },
                    onUseActualWidgetSize = { viewModel.useActualWidgetSize() },
                    onCardTap = {
                        val opened = viewModel.onPreviewCardTap()
                        if (opened) {
                            coroutineScope.launch {
                                snackbarHostState.showSnackbar(tapOpenedMsg)
                            }
                        }
                    },
                    onReroll = { viewModel.onPreviewReroll() },
                    onMarkKnown = {
                        viewModel.onPreviewMarkKnown()
                        coroutineScope.launch {
                            snackbarHostState.showSnackbar(knownSimulatedMsg)
                        }
                    },
                    onSpeakTts = { viewModel.onPreviewSpeakTts(context) }
                )
            }

            // Primary action bar (Add Widget / Save Changes / Apply Widget + Save Template + Lock Screen Help)
            item(key = "actions") {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        when (state.mode) {
                            StudioTargetMode.NewDraft -> {
                                Button(
                                    onClick = {
                                        viewModel.requestPinWidget(context) { result ->
                                            when (result) {
                                                PinAttemptResult.REQUESTED -> {
                                                    coroutineScope.launch {
                                                        snackbarHostState.showSnackbar(pinRequestedMsg)
                                                    }
                                                }
                                                PinAttemptResult.UNSUPPORTED_LAUNCHER -> {
                                                    showPinUnsupportedDialog = true
                                                }
                                            }
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.studio_add_widget))
                                }
                                FilledTonalButton(
                                    onClick = { showSaveTemplateDialog = true }
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.BookmarkAdd,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.studio_save_template))
                                }
                            }

                            is StudioTargetMode.EditingWidget -> {
                                Button(
                                    onClick = {
                                        viewModel.saveChangesToActiveWidget(context) {
                                            coroutineScope.launch {
                                                snackbarHostState.showSnackbar(changesSavedMsg)
                                            }
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.studio_save_changes))
                                }
                                FilledTonalButton(
                                    onClick = { showSaveTemplateDialog = true }
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.BookmarkAdd,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.studio_save_template))
                                }
                            }

                            is StudioTargetMode.ConfigureWidget -> {
                                Button(
                                    onClick = {
                                        viewModel.saveChangesToActiveWidget(context) {
                                            onConfigureComplete?.invoke()
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.studio_apply_widget))
                                }
                                OutlinedButton(onClick = { showTemplatesSheet = true }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Style,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.studio_templates))
                                }
                            }
                        }
                    }

                    if (!isConfigureMode) {
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            TextButton(onClick = { showLockScreenGuideSheet = true }) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.studio_lockscreen_help_link),
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }
                }
            }

            // 4 compact editor sub-tabs
            item(key = "editor_tabs") {
                PrimaryTabRow(selectedTabIndex = state.activeTab.ordinal) {
                    StudioEditorTab.entries.forEach { tab ->
                        Tab(
                            selected = state.activeTab == tab,
                            onClick = { viewModel.setActiveTab(tab) },
                            text = {
                                Text(
                                    text = when (tab) {
                                        StudioEditorTab.CONTENT -> stringResource(R.string.studio_tab_content)
                                        StudioEditorTab.ROTATION -> stringResource(R.string.studio_tab_rotation)
                                        StudioEditorTab.TEXT -> stringResource(R.string.studio_tab_text)
                                        StudioEditorTab.STYLE -> stringResource(R.string.studio_tab_style)
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                    }
                }
            }

            // Active editor sub-tab panel
            item(key = "editor_panel_${state.activeTab.name}") {
                when (state.activeTab) {
                    StudioEditorTab.CONTENT -> ContentEditorPanel(
                        state = state,
                        onToggleList = { viewModel.toggleListSource(it) },
                        onToggleLevel = { listId, level -> viewModel.toggleLevelSource(listId, level) },
                        onUpdateConfig = { viewModel.updateConfig(it) }
                    )
                    StudioEditorTab.ROTATION -> RotationEditorPanel(
                        config = state.config,
                        onUpdateConfig = { viewModel.updateConfig(it) }
                    )
                    StudioEditorTab.TEXT -> TextEditorPanel(
                        config = state.config,
                        onUpdateConfig = { viewModel.updateConfig(it) }
                    )
                    StudioEditorTab.STYLE -> StyleEditorPanel(
                        config = state.config,
                        onUpdateConfig = { viewModel.updateConfig(it) }
                    )
                }
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    if (showTemplatesSheet) {
        TemplatesBottomSheet(
            templates = state.templates,
            onApply = { template ->
                viewModel.applyTemplate(template)
                showTemplatesSheet = false
            },
            onDelete = { viewModel.deleteCustomTemplate(it) },
            onDismiss = { showTemplatesSheet = false }
        )
    }

    if (showSaveTemplateDialog) {
        SaveTemplateDialog(
            initialName = state.config.name,
            onSave = { name ->
                viewModel.saveCustomTemplate(name) {
                    coroutineScope.launch {
                        snackbarHostState.showSnackbar(templateSavedMsg)
                    }
                }
                showSaveTemplateDialog = false
            },
            onDismiss = { showSaveTemplateDialog = false }
        )
    }

    if (showPinUnsupportedDialog) {
        AlertDialog(
            onDismissRequest = { showPinUnsupportedDialog = false },
            title = { Text(stringResource(R.string.studio_pin_unsupported_title)) },
            text = { Text(stringResource(R.string.studio_pin_unsupported_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showPinUnsupportedDialog = false
                        showSaveTemplateDialog = true
                    }
                ) {
                    Text(stringResource(R.string.studio_save_template))
                }
            },
            dismissButton = {
                TextButton(onClick = { showPinUnsupportedDialog = false }) {
                    Text(stringResource(R.string.studio_close))
                }
            }
        )
    }

    if (showLockScreenGuideSheet) {
        LockScreenGuideBottomSheet(
            onApplyLockscreenPreset = {
                BuiltInPresets.byId(BuiltInPresets.ID_LOCKSCREEN_TRANSLUCENT)?.let { preset ->
                    viewModel.applyTemplate(preset)
                    viewModel.setBackdrop(PreviewBackdrop.LOCK_SCREEN)
                    viewModel.setGridPreset(GridPreset.GRID_2X1)
                }
                showLockScreenGuideSheet = false
            },
            onDismiss = { showLockScreenGuideSheet = false }
        )
    }
}

@Composable
private fun StudioContextSwitcher(
    mode: StudioTargetMode,
    activeWidgets: List<io.github.gonnavrem.mandarinwidget.domain.model.WidgetInstanceState>,
    onSelectNewDraft: () -> Unit,
    onSelectActiveWidget: (Int) -> Unit,
    onOpenTemplates: () -> Unit
) {
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(key = "new_draft") {
            FilterChip(
                selected = mode is StudioTargetMode.NewDraft,
                onClick = onSelectNewDraft,
                label = { Text(stringResource(R.string.studio_new_draft)) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                }
            )
        }
        items(activeWidgets, key = { "widget_${it.widgetId}" }) { widget ->
            val selected = mode is StudioTargetMode.EditingWidget && mode.widgetId == widget.widgetId
            val label = widget.config.name.ifBlank {
                stringResource(R.string.studio_active_widget_label, widget.widgetId)
            }
            FilterChip(
                selected = selected,
                onClick = { onSelectActiveWidget(widget.widgetId) },
                label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Widgets,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                }
            )
        }
        item(key = "templates_chip") {
            FilterChip(
                selected = false,
                onClick = onOpenTemplates,
                label = { Text(stringResource(R.string.studio_templates)) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Style,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ContentEditorPanel(
    state: WidgetStudioUiState,
    onToggleList: (String) -> Unit,
    onToggleLevel: (String, String) -> Unit,
    onUpdateConfig: ((WidgetConfig) -> WidgetConfig) -> Unit
) {
    val config = state.config
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        SourceLevelPicker(
            listsWithStructure = state.listsWithStructure,
            selectedSources = config.selectedSources,
            poolStats = state.poolStats,
            onToggleList = onToggleList,
            onToggleLevel = onToggleLevel
        )

        SectionTitle(stringResource(R.string.studio_script_mode))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ScriptMode.entries.forEach { script ->
                FilterChip(
                    selected = config.scriptMode == script,
                    onClick = { onUpdateConfig { it.copy(scriptMode = script) } },
                    label = {
                        Text(
                            when (script) {
                                ScriptMode.SIMPLIFIED -> stringResource(R.string.studio_script_simplified)
                                ScriptMode.TRADITIONAL -> stringResource(R.string.studio_script_traditional)
                                ScriptMode.SIMPLIFIED_WITH_TRADITIONAL -> stringResource(R.string.studio_script_both)
                            }
                        )
                    }
                )
            }
        }

        SectionTitle(stringResource(R.string.studio_display_mode))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DisplayMode.entries.forEach { display ->
                FilterChip(
                    selected = config.displayMode == display,
                    onClick = { onUpdateConfig { it.copy(displayMode = display) } },
                    label = {
                        Text(
                            when (display) {
                                DisplayMode.FULL_CARD -> stringResource(R.string.studio_display_full)
                                DisplayMode.HIDDEN_PROGRESSIVE -> stringResource(R.string.studio_display_hidden_progressive)
                                DisplayMode.HIDDEN_ALL_AT_ONCE -> stringResource(R.string.studio_display_hidden_all)
                            }
                        )
                    }
                )
            }
        }

        ToggleRow(
            title = stringResource(R.string.studio_show_level_badge),
            checked = config.showLevelBadge,
            onCheckedChange = { checked -> onUpdateConfig { it.copy(showLevelBadge = checked) } }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RotationEditorPanel(
    config: WidgetConfig,
    onUpdateConfig: ((WidgetConfig) -> WidgetConfig) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        SectionTitle(stringResource(R.string.studio_rotation_mode))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RotationMode.entries.forEach { rotation ->
                FilterChip(
                    selected = config.rotationMode == rotation,
                    onClick = { onUpdateConfig { it.copy(rotationMode = rotation) } },
                    label = {
                        Text(
                            when (rotation) {
                                RotationMode.MANUAL -> stringResource(R.string.studio_rotation_manual)
                                RotationMode.AUTO -> stringResource(R.string.studio_rotation_auto)
                                RotationMode.HYBRID -> stringResource(R.string.studio_rotation_hybrid)
                            }
                        )
                    }
                )
            }
        }

        if (config.rotationMode != RotationMode.MANUAL) {
            SectionTitle(stringResource(R.string.studio_auto_interval))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                AUTO_INTERVAL_OPTIONS.forEach { minutes ->
                    FilterChip(
                        selected = config.autoIntervalMinutes == minutes,
                        onClick = { onUpdateConfig { it.copy(autoIntervalMinutes = minutes) } },
                        label = {
                            Text(
                                when (minutes) {
                                    15 -> stringResource(R.string.studio_interval_15m)
                                    30 -> stringResource(R.string.studio_interval_30m)
                                    60 -> stringResource(R.string.studio_interval_1h)
                                    180 -> stringResource(R.string.studio_interval_3h)
                                    360 -> stringResource(R.string.studio_interval_6h)
                                    720 -> stringResource(R.string.studio_interval_12h)
                                    else -> stringResource(R.string.studio_interval_24h)
                                }
                            )
                        }
                    )
                }
            }
        }

        SectionTitle(stringResource(R.string.studio_manual_controls))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ManualControlStyle.entries.forEach { style ->
                FilterChip(
                    selected = config.manualControlStyle == style,
                    onClick = { onUpdateConfig { it.copy(manualControlStyle = style) } },
                    label = {
                        Text(
                            when (style) {
                                ManualControlStyle.REROLL_AND_KNOWN -> stringResource(R.string.studio_controls_reroll_known)
                                ManualControlStyle.REROLL_ONLY -> stringResource(R.string.studio_controls_reroll_only)
                                ManualControlStyle.NONE -> stringResource(R.string.studio_controls_none)
                            }
                        )
                    }
                )
            }
        }

        ToggleRow(
            title = stringResource(R.string.studio_respect_cooldown),
            subtitle = stringResource(R.string.studio_respect_cooldown_desc),
            checked = config.respectCooldown,
            onCheckedChange = { checked -> onUpdateConfig { it.copy(respectCooldown = checked) } }
        )

        ToggleRow(
            title = stringResource(R.string.studio_show_tts_button),
            subtitle = stringResource(R.string.studio_show_tts_button_desc),
            checked = config.showTtsButton,
            onCheckedChange = { checked -> onUpdateConfig { it.copy(showTtsButton = checked) } }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TextEditorPanel(
    config: WidgetConfig,
    onUpdateConfig: ((WidgetConfig) -> WidgetConfig) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SectionTitle(stringResource(R.string.studio_hanzi_font))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            HanziFont.entries.forEach { font ->
                FilterChip(
                    selected = config.hanziFont == font,
                    onClick = { onUpdateConfig { it.copy(hanziFont = font) } },
                    label = {
                        Text(
                            when (font) {
                                HanziFont.SYSTEM_SANS -> stringResource(R.string.studio_font_sans)
                                HanziFont.KAITI_WENKAI -> stringResource(R.string.studio_font_kaiti)
                                HanziFont.SONGTI_SERIF -> stringResource(R.string.studio_font_songti)
                                HanziFont.BRUSH_CALLIGRAPHY -> stringResource(R.string.studio_font_brush)
                            }
                        )
                    }
                )
            }
        }

        LabeledSlider(
            label = stringResource(R.string.studio_hanzi_size, config.hanziSizeSp.roundToInt()),
            value = config.hanziSizeSp,
            valueRange = 18f..64f,
            onValueChange = { value -> onUpdateConfig { it.copy(hanziSizeSp = value) } }
        )
        LabeledSlider(
            label = stringResource(R.string.studio_pinyin_size, config.pinyinSizeSp.roundToInt()),
            value = config.pinyinSizeSp,
            valueRange = 11f..22f,
            onValueChange = { value -> onUpdateConfig { it.copy(pinyinSizeSp = value) } }
        )
        LabeledSlider(
            label = stringResource(R.string.studio_meaning_size, config.meaningSizeSp.roundToInt()),
            value = config.meaningSizeSp,
            valueRange = 10f..18f,
            onValueChange = { value -> onUpdateConfig { it.copy(meaningSizeSp = value) } }
        )

        SectionTitle(stringResource(R.string.studio_tone_coloring))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ToneColorTarget.entries.forEach { target ->
                FilterChip(
                    selected = config.toneColorTarget == target,
                    onClick = { onUpdateConfig { it.copy(toneColorTarget = target) } },
                    label = {
                        Text(
                            when (target) {
                                ToneColorTarget.NONE -> stringResource(R.string.studio_tone_none)
                                ToneColorTarget.PINYIN_ONLY -> stringResource(R.string.studio_tone_pinyin)
                                ToneColorTarget.HANZI_ONLY -> stringResource(R.string.studio_tone_hanzi)
                                ToneColorTarget.BOTH -> stringResource(R.string.studio_tone_both)
                            }
                        )
                    }
                )
            }
        }

        if (config.toneColorTarget != ToneColorTarget.NONE) {
            SectionTitle(stringResource(R.string.studio_tone_palette))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TonePalette.entries.forEach { palette ->
                    FilterChip(
                        selected = config.tonePalette == palette,
                        onClick = { onUpdateConfig { it.copy(tonePalette = palette) } },
                        label = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    when (palette) {
                                        TonePalette.PLECO_CLASSIC -> stringResource(R.string.studio_palette_pleco)
                                        TonePalette.PASTEL_SOFT -> stringResource(R.string.studio_palette_pastel)
                                        TonePalette.HIGH_CONTRAST -> stringResource(R.string.studio_palette_high_contrast)
                                        TonePalette.INK_WARM -> stringResource(R.string.studio_palette_ink_warm)
                                    }
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    (1..4).forEach { tone ->
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(Color(PinyinUtils.toneColor(tone, palette)))
                                        )
                                    }
                                }
                            }
                        }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StyleEditorPanel(
    config: WidgetConfig,
    onUpdateConfig: ((WidgetConfig) -> WidgetConfig) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SectionTitle(stringResource(R.string.studio_color_scheme))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ColorSchemeMode.entries.forEach { scheme ->
                FilterChip(
                    selected = config.colorSchemeMode == scheme,
                    onClick = {
                        onUpdateConfig { current ->
                            if (scheme == ColorSchemeMode.MATERIAL_YOU) {
                                current.copy(
                                    colorSchemeMode = scheme,
                                    backgroundStyle = BackgroundStyle.MATERIAL_YOU_SURFACE
                                )
                            } else {
                                current.copy(
                                    colorSchemeMode = scheme,
                                    backgroundStyle = if (current.backgroundStyle == BackgroundStyle.MATERIAL_YOU_SURFACE) {
                                        BackgroundStyle.SOLID
                                    } else {
                                        current.backgroundStyle
                                    }
                                )
                            }
                        }
                    },
                    label = {
                        Text(
                            when (scheme) {
                                ColorSchemeMode.MATERIAL_YOU -> stringResource(R.string.studio_scheme_material_you)
                                ColorSchemeMode.PRESET -> stringResource(R.string.studio_scheme_preset)
                                ColorSchemeMode.CUSTOM -> stringResource(R.string.studio_scheme_custom)
                            }
                        )
                    }
                )
            }
        }

        SectionTitle(stringResource(R.string.studio_background_style))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BackgroundStyle.entries.forEach { bg ->
                FilterChip(
                    selected = config.backgroundStyle == bg,
                    onClick = {
                        onUpdateConfig { current ->
                            current.copy(
                                backgroundStyle = bg,
                                colorSchemeMode = if (bg != BackgroundStyle.MATERIAL_YOU_SURFACE &&
                                    current.colorSchemeMode == ColorSchemeMode.MATERIAL_YOU
                                ) {
                                    ColorSchemeMode.CUSTOM
                                } else {
                                    current.colorSchemeMode
                                }
                            )
                        }
                    },
                    label = {
                        Text(
                            when (bg) {
                                BackgroundStyle.MATERIAL_YOU_SURFACE -> stringResource(R.string.studio_bg_material_you)
                                BackgroundStyle.SOLID -> stringResource(R.string.studio_bg_solid)
                                BackgroundStyle.GRADIENT -> stringResource(R.string.studio_bg_gradient)
                            }
                        )
                    }
                )
            }
        }

        LabeledSlider(
            label = stringResource(R.string.studio_bg_opacity, (config.backgroundOpacity * 100f).roundToInt()),
            value = config.backgroundOpacity,
            valueRange = 0f..1f,
            onValueChange = { value -> onUpdateConfig { it.copy(backgroundOpacity = value) } }
        )

        if (config.backgroundStyle != BackgroundStyle.MATERIAL_YOU_SURFACE &&
            config.colorSchemeMode != ColorSchemeMode.MATERIAL_YOU
        ) {
            ColorSwatchPicker(
                title = stringResource(R.string.studio_bg_color),
                selectedArgb = config.backgroundColorArgb,
                onSelect = { argb -> onUpdateConfig { it.copy(backgroundColorArgb = argb) } }
            )
            if (config.backgroundStyle == BackgroundStyle.GRADIENT) {
                ColorSwatchPicker(
                    title = stringResource(R.string.studio_bg_gradient_end),
                    selectedArgb = config.backgroundGradientEndArgb,
                    onSelect = { argb -> onUpdateConfig { it.copy(backgroundGradientEndArgb = argb) } }
                )
                LabeledSlider(
                    label = stringResource(R.string.studio_gradient_angle, config.gradientAngleDegrees.roundToInt()),
                    value = config.gradientAngleDegrees,
                    valueRange = 0f..360f,
                    onValueChange = { value -> onUpdateConfig { it.copy(gradientAngleDegrees = value) } }
                )
            }
        }

        if (config.colorSchemeMode != ColorSchemeMode.MATERIAL_YOU) {
            ColorSwatchPicker(
                title = stringResource(R.string.studio_hanzi_color),
                selectedArgb = config.hanziColorArgb,
                onSelect = { argb -> onUpdateConfig { it.copy(hanziColorArgb = argb) } }
            )
            ColorSwatchPicker(
                title = stringResource(R.string.studio_pinyin_color),
                selectedArgb = config.pinyinColorArgb,
                onSelect = { argb -> onUpdateConfig { it.copy(pinyinColorArgb = argb) } }
            )
            ColorSwatchPicker(
                title = stringResource(R.string.studio_meaning_color),
                selectedArgb = config.meaningColorArgb,
                onSelect = { argb -> onUpdateConfig { it.copy(meaningColorArgb = argb) } }
            )
            ColorSwatchPicker(
                title = stringResource(R.string.studio_accent_color),
                selectedArgb = config.accentColorArgb,
                onSelect = { argb -> onUpdateConfig { it.copy(accentColorArgb = argb) } }
            )
        }

        HorizontalDivider()

        ToggleRow(
            title = stringResource(R.string.studio_show_border),
            checked = config.showBorder,
            onCheckedChange = { checked -> onUpdateConfig { it.copy(showBorder = checked) } }
        )

        if (config.showBorder) {
            if (config.colorSchemeMode != ColorSchemeMode.MATERIAL_YOU) {
                ColorSwatchPicker(
                    title = stringResource(R.string.studio_border_color),
                    selectedArgb = config.borderColorArgb,
                    onSelect = { argb -> onUpdateConfig { it.copy(borderColorArgb = argb) } }
                )
            }
            LabeledSlider(
                label = stringResource(R.string.studio_border_width, config.borderWidthDp),
                value = config.borderWidthDp,
                valueRange = 0.5f..4f,
                onValueChange = { value -> onUpdateConfig { it.copy(borderWidthDp = value) } }
            )
            LabeledSlider(
                label = stringResource(R.string.studio_border_opacity, (config.borderOpacity * 100f).roundToInt()),
                value = config.borderOpacity,
                valueRange = 0.05f..1f,
                onValueChange = { value -> onUpdateConfig { it.copy(borderOpacity = value) } }
            )
        }

        HorizontalDivider()

        ToggleRow(
            title = stringResource(R.string.studio_adaptive_corners),
            checked = config.useAdaptiveCornerRadius,
            onCheckedChange = { checked -> onUpdateConfig { it.copy(useAdaptiveCornerRadius = checked) } }
        )

        if (!config.useAdaptiveCornerRadius) {
            LabeledSlider(
                label = stringResource(R.string.studio_corner_radius, config.cornerRadiusDp.roundToInt()),
                value = config.cornerRadiusDp,
                valueRange = 0f..36f,
                onValueChange = { value -> onUpdateConfig { it.copy(cornerRadiusDp = value) } }
            )
        }
    }
}

@Composable
private fun ColorSwatchPicker(
    title: String,
    selectedArgb: Int,
    onSelect: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CURATED_COLOR_SWATCHES.forEach { argb ->
                val isSelected = selectedArgb == argb
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(Color(argb))
                        .border(
                            width = if (isSelected) 2.5.dp else 1.dp,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            },
                            shape = CircleShape
                        )
                        .clickable { onSelect(argb) },
                    contentAlignment = Alignment.Center
                ) {
                    if (isSelected) {
                        val isLightColor = argb == 0xFFFFFFFF.toInt() ||
                            argb == 0xFFF5F0E6.toInt() ||
                            argb == 0xFFE2E8F0.toInt()
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = if (isLightColor) Color.Black else Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold
    )
}

@Composable
private fun LabeledSlider(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(text = label, style = MaterialTheme.typography.labelLarge)
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange
        )
    }
}

@Composable
private fun ToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TemplatesBottomSheet(
    templates: List<WidgetTemplate>,
    onApply: (WidgetTemplate) -> Unit,
    onDelete: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val builtin = templates.filter { it.isBuiltin }
    val custom = templates.filter { !it.isBuiltin }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(R.string.studio_templates_sheet_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )

            Text(
                text = stringResource(R.string.studio_templates_builtin),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            builtin.forEach { tpl ->
                ListItem(
                    headlineContent = { Text(tpl.name) },
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onApply(tpl) }
                )
            }

            HorizontalDivider()

            Text(
                text = stringResource(R.string.studio_templates_custom),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            if (custom.isEmpty()) {
                Text(
                    text = stringResource(R.string.studio_templates_empty_custom),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            } else {
                custom.forEach { tpl ->
                    ListItem(
                        headlineContent = { Text(tpl.name) },
                        trailingContent = {
                            IconButton(onClick = { onDelete(tpl.id) }) {
                                Icon(
                                    imageVector = Icons.Rounded.Delete,
                                    contentDescription = stringResource(R.string.studio_delete)
                                )
                            }
                        },
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onApply(tpl) }
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun SaveTemplateDialog(
    initialName: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.studio_save_template_title)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(R.string.studio_save_template_hint)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(name) },
                enabled = name.trim().isNotEmpty()
            ) {
                Text(stringResource(R.string.studio_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.studio_cancel))
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LockScreenGuideBottomSheet(
    onApplyLockscreenPreset: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.studio_lockscreen_guide_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = stringResource(R.string.studio_lockscreen_guide_android),
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                text = stringResource(R.string.studio_lockscreen_guide_samsung),
                style = MaterialTheme.typography.bodyMedium
            )
            Button(
                onClick = onApplyLockscreenPreset,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.studio_lockscreen_apply_preset))
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
