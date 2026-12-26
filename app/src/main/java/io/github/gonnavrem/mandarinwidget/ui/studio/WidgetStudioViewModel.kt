package io.github.gonnavrem.mandarinwidget.ui.studio

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.lifecycle.ViewModel
import io.github.gonnavrem.mandarinwidget.data.repository.MandarinRepository
import io.github.gonnavrem.mandarinwidget.data.repository.PoolSelector
import io.github.gonnavrem.mandarinwidget.data.repository.PoolStats
import io.github.gonnavrem.mandarinwidget.domain.model.VocabWord
import io.github.gonnavrem.mandarinwidget.domain.model.WidgetConfig
import io.github.gonnavrem.mandarinwidget.domain.model.WidgetInstanceState
import io.github.gonnavrem.mandarinwidget.domain.model.WidgetTemplate
import io.github.gonnavrem.mandarinwidget.widget.CardTapOutcome
import io.github.gonnavrem.mandarinwidget.widget.LauncherGridCalibration
import io.github.gonnavrem.mandarinwidget.widget.LauncherGridEstimator
import io.github.gonnavrem.mandarinwidget.widget.MandarinWidgetProvider
import io.github.gonnavrem.mandarinwidget.widget.ResolvedWidgetSizeDp
import io.github.gonnavrem.mandarinwidget.widget.WidgetInteractionLogic
import io.github.gonnavrem.mandarinwidget.widget.WidgetRotationWorker
import io.github.gonnavrem.mandarinwidget.widget.WidgetTtsSpeaker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class StudioEditorTab {
    CONTENT,
    ROTATION,
    TEXT,
    STYLE
}

sealed class StudioTargetMode {
    data object NewDraft : StudioTargetMode()
    data class EditingWidget(val widgetId: Int) : StudioTargetMode()
    data class ConfigureWidget(val widgetId: Int) : StudioTargetMode()
}

enum class PinAttemptResult {
    REQUESTED,
    UNSUPPORTED_LAUNCHER
}

data class WidgetStudioUiState(
    val mode: StudioTargetMode = StudioTargetMode.NewDraft,
    val config: WidgetConfig = WidgetConfig(),
    val previewWord: VocabWord? = null,
    val previewRevealStage: Int = 0,
    val previewRecentIds: List<Long> = emptyList(),
    val gridPreset: GridPreset = GridPreset.GRID_2X2,
    val activeWidgetActualSizeDp: ResolvedWidgetSizeDp? = null,
    val useActualWidgetSize: Boolean = false,
    val launcherCalibration: LauncherGridCalibration? = null,
    val backdrop: PreviewBackdrop = PreviewBackdrop.LIGHT_HOME,
    val activeTab: StudioEditorTab = StudioEditorTab.CONTENT,
    val listsWithStructure: List<VocabListWithStructure> = emptyList(),
    val poolStats: PoolStats = PoolStats(0, 0),
    val activeWidgets: List<WidgetInstanceState> = emptyList(),
    val templates: List<WidgetTemplate> = emptyList(),
    val isSeeded: Boolean = false
)

class WidgetStudioViewModel(
    private val repository: MandarinRepository,
    initialConfigureWidgetId: Int? = null,
    private val resolveWidgetSizeDp: (Int) -> ResolvedWidgetSizeDp? = { null },
    private val resolvePortraitScreenSizeDp: () -> Pair<Float, Float> = {
        LauncherGridEstimator.DEFAULT_PORTRAIT_SCREEN_WIDTH_DP to
            LauncherGridEstimator.DEFAULT_PORTRAIT_SCREEN_HEIGHT_DP
    }
) : ViewModel() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _uiState = MutableStateFlow(
        WidgetStudioUiState(
            mode = if (initialConfigureWidgetId != null) {
                StudioTargetMode.ConfigureWidget(initialConfigureWidgetId)
            } else {
                StudioTargetMode.NewDraft
            },
            launcherCalibration = repository.currentLauncherGridCalibration()
        )
    )
    val uiState: StateFlow<WidgetStudioUiState> = _uiState.asStateFlow()

    init {
        scope.launch {
            repository.launcherGridCalibration.collect { calibration ->
                _uiState.update { it.copy(launcherCalibration = calibration) }
            }
        }
        scope.launch {
            withContext(Dispatchers.IO) {
                repository.ensureSeededBlocking()
            }
            if (initialConfigureWidgetId != null) {
                loadWidgetForConfigure(initialConfigureWidgetId)
            } else {
                refreshAllFromRepository(forceRefreshPreviewWord = true)
            }
            repository.dataVersion.collect {
                refreshAllFromRepository(forceRefreshPreviewWord = false)
            }
        }
    }

    private fun currentEstimatedPresetSizes(
        calibration: LauncherGridCalibration? = _uiState.value.launcherCalibration
    ): Map<GridPreset, ResolvedWidgetSizeDp> {
        val (screenW, screenH) = resolvePortraitScreenSizeDp()
        return LauncherGridEstimator.estimateAllPresets(
            calibration = calibration,
            screenWidthDp = screenW,
            screenHeightDp = screenH
        )
    }

    private suspend fun loadWidgetForConfigure(widgetId: Int) {
        val existing = withContext(Dispatchers.IO) {
            repository.getWidgetInstance(widgetId)
        }
        val actualSize = resolveWidgetSizeDp(widgetId)
        val presetSizes = currentEstimatedPresetSizes()
        if (existing != null) {
            val existingWord = existing.currentWordId?.let { wordId ->
                withContext(Dispatchers.IO) { repository.getWordById(wordId) }
            }
            _uiState.update { state ->
                StudioPreviewSizeLogic.applyActiveWidgetSelection(
                    state = state.copy(
                        config = existing.config,
                        previewWord = existingWord,
                        previewRevealStage = 0,
                        previewRecentIds = existing.recentWordIds
                    ),
                    mode = StudioTargetMode.ConfigureWidget(widgetId),
                    actualSizeDp = actualSize,
                    presetSizes = presetSizes
                )
            }
        } else {
            _uiState.update { state ->
                StudioPreviewSizeLogic.applyActiveWidgetSelection(
                    state = state,
                    mode = StudioTargetMode.ConfigureWidget(widgetId),
                    actualSizeDp = actualSize,
                    presetSizes = presetSizes
                )
            }
        }
        refreshAllFromRepository(forceRefreshPreviewWord = existing == null)
    }

    private suspend fun refreshAllFromRepository(forceRefreshPreviewWord: Boolean) {
        val currentConfig = _uiState.value.config
        val currentPreviewWord = _uiState.value.previewWord
        val recentIds = _uiState.value.previewRecentIds

        val snapshot = withContext(Dispatchers.IO) {
            val lists = repository.getAllLists().map { list ->
                VocabListWithStructure(list = list, structure = repository.getListStructure(list.id))
            }
            val activeWidgets = repository.getAllWidgetInstances()
            val templates = repository.getAllTemplates()
            val pool = repository.getDeduplicatedPool(currentConfig.selectedSources)
            val progress = repository.getAllProgress()
            val stats = PoolSelector.computePoolStats(
                deduplicatedPool = pool,
                progressBySimplified = progress,
                respectCooldown = currentConfig.respectCooldown,
                nowMillis = System.currentTimeMillis()
            )
            val keepCurrent = !forceRefreshPreviewWord &&
                currentPreviewWord != null &&
                pool.any { it.id == currentPreviewWord.id }
            val nextWord = if (keepCurrent) {
                currentPreviewWord
            } else {
                PoolSelector.selectNextWord(
                    deduplicatedPool = pool,
                    progressBySimplified = progress,
                    respectCooldown = currentConfig.respectCooldown,
                    recentWordIds = recentIds,
                    nowMillis = System.currentTimeMillis()
                )
            }
            RepositorySnapshot(
                lists = lists,
                activeWidgets = activeWidgets,
                templates = templates,
                poolStats = stats,
                previewWord = nextWord
            )
        }

        _uiState.update { state ->
            val modeStillValid = when (val mode = state.mode) {
                is StudioTargetMode.EditingWidget -> snapshot.activeWidgets.any { it.widgetId == mode.widgetId }
                else -> true
            }
            val nextBase = if (modeStillValid) {
                state
            } else {
                StudioPreviewSizeLogic.applySelectNewDraft(state)
            }
            nextBase.copy(
                listsWithStructure = snapshot.lists,
                activeWidgets = snapshot.activeWidgets,
                templates = snapshot.templates,
                poolStats = snapshot.poolStats,
                previewWord = snapshot.previewWord,
                isSeeded = true
            )
        }
    }

    fun refreshActiveWidgetSize() {
        val widgetId = when (val mode = _uiState.value.mode) {
            is StudioTargetMode.EditingWidget -> mode.widgetId
            is StudioTargetMode.ConfigureWidget -> mode.widgetId
            StudioTargetMode.NewDraft -> return
        }
        val refreshedSize = resolveWidgetSizeDp(widgetId)
        val presetSizes = currentEstimatedPresetSizes()
        _uiState.update { state ->
            val currentModeId = when (val mode = state.mode) {
                is StudioTargetMode.EditingWidget -> mode.widgetId
                is StudioTargetMode.ConfigureWidget -> mode.widgetId
                StudioTargetMode.NewDraft -> null
            }
            if (currentModeId != widgetId) return@update state
            StudioPreviewSizeLogic.applyRefreshedActiveWidgetSize(
                state = state,
                refreshedSizeDp = refreshedSize,
                presetSizes = presetSizes
            )
        }
    }

    fun selectNewDraft() {
        _uiState.update { state ->
            StudioPreviewSizeLogic.applySelectNewDraft(state).copy(
                config = WidgetConfig(),
                previewRevealStage = 0,
                previewRecentIds = emptyList()
            )
        }
        recomputePoolAndPreview(forceNewWord = true)
    }

    fun selectActiveWidget(widgetId: Int) {
        val instance = _uiState.value.activeWidgets.firstOrNull { it.widgetId == widgetId } ?: return
        val actualSize = resolveWidgetSizeDp(widgetId)
        val presetSizes = currentEstimatedPresetSizes()
        scope.launch {
            val word = instance.currentWordId?.let { id ->
                withContext(Dispatchers.IO) { repository.getWordById(id) }
            }
            _uiState.update { state ->
                StudioPreviewSizeLogic.applyActiveWidgetSelection(
                    state = state.copy(
                        config = instance.config,
                        previewWord = word,
                        previewRevealStage = 0,
                        previewRecentIds = instance.recentWordIds
                    ),
                    mode = StudioTargetMode.EditingWidget(widgetId),
                    actualSizeDp = actualSize,
                    presetSizes = presetSizes
                )
            }
            recomputePoolAndPreview(forceNewWord = word == null)
        }
    }

    fun applyTemplate(template: WidgetTemplate) {
        _uiState.update {
            it.copy(
                config = template.config.copy(
                    selectedSources = if (template.config.selectedSources.isNotEmpty()) {
                        template.config.selectedSources
                    } else {
                        it.config.selectedSources
                    }
                ),
                previewRevealStage = 0
            )
        }
        recomputePoolAndPreview(forceNewWord = false)
    }

    fun updateConfig(transform: (WidgetConfig) -> WidgetConfig) {
        val oldConfig = _uiState.value.config
        val newConfig = transform(oldConfig)
        val poolChanged = oldConfig.selectedSources != newConfig.selectedSources ||
            oldConfig.respectCooldown != newConfig.respectCooldown
        val displayChanged = oldConfig.displayMode != newConfig.displayMode

        _uiState.update {
            it.copy(
                config = newConfig,
                previewRevealStage = if (displayChanged) 0 else it.previewRevealStage
            )
        }
        if (poolChanged) {
            recomputePoolAndPreview(forceNewWord = false)
        }
    }

    fun toggleListSource(listId: String) {
        val structure = _uiState.value.listsWithStructure.firstOrNull { it.list.id == listId }?.structure
            ?: return
        updateConfig { cfg ->
            cfg.copy(
                selectedSources = SourceSelectionLogic.toggleList(
                    currentSources = cfg.selectedSources,
                    listId = listId,
                    structure = structure
                )
            )
        }
    }

    fun toggleLevelSource(listId: String, level: String) {
        val structure = _uiState.value.listsWithStructure.firstOrNull { it.list.id == listId }?.structure
            ?: return
        updateConfig { cfg ->
            cfg.copy(
                selectedSources = SourceSelectionLogic.toggleLevel(
                    currentSources = cfg.selectedSources,
                    listId = listId,
                    structure = structure,
                    level = level
                )
            )
        }
    }

    fun setGridPreset(preset: GridPreset) {
        _uiState.update { StudioPreviewSizeLogic.applySelectGridPreset(it, preset) }
    }

    fun useActualWidgetSize() {
        _uiState.update { StudioPreviewSizeLogic.applyUseActualWidgetSize(it) }
    }

    fun setBackdrop(backdrop: PreviewBackdrop) {
        _uiState.update { it.copy(backdrop = backdrop) }
    }

    fun setActiveTab(tab: StudioEditorTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    /**
     * Handles a tap on the preview card. Returns true if the tap reached [CardTapOutcome.OpenTarget]
     * so the UI can show a brief informational snackbar.
     */
    fun onPreviewCardTap(): Boolean {
        val state = _uiState.value
        return when (val outcome = WidgetInteractionLogic.resolveCardTap(state.config.displayMode, state.previewRevealStage)) {
            is CardTapOutcome.AdvanceReveal -> {
                _uiState.update { it.copy(previewRevealStage = outcome.newRevealStage) }
                false
            }
            CardTapOutcome.OpenTarget -> true
        }
    }

    fun onPreviewReroll() {
        val currentWord = _uiState.value.previewWord
        val updatedRecent = if (currentWord != null) {
            PoolSelector.appendRecentWordId(_uiState.value.previewRecentIds, currentWord.id)
        } else {
            _uiState.value.previewRecentIds
        }
        _uiState.update {
            it.copy(
                previewRevealStage = 0,
                previewRecentIds = updatedRecent
            )
        }
        recomputePoolAndPreview(forceNewWord = true)
    }

    fun onPreviewMarkKnown() {
        // Non-destructive preview simulation: rotates to the next word without mutating real SRS.
        onPreviewReroll()
    }

    fun onPreviewSpeakTts(context: Context) {
        val word = _uiState.value.previewWord ?: return
        val speechRate = repository.currentSettings().ttsSpeechRate
        WidgetTtsSpeaker.speak(context, word.simplified, speechRate)
    }

    fun saveCustomTemplate(name: String, onSaved: () -> Unit = {}) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        val config = _uiState.value.config
        scope.launch {
            withContext(Dispatchers.IO) {
                repository.saveCustomTemplate(trimmed, config)
            }
            onSaved()
        }
    }

    fun deleteCustomTemplate(templateId: String) {
        scope.launch {
            withContext(Dispatchers.IO) {
                repository.deleteCustomTemplate(templateId)
            }
        }
    }

    fun saveChangesToActiveWidget(context: Context, onSaved: () -> Unit = {}) {
        val mode = _uiState.value.mode
        val widgetId = when (mode) {
            is StudioTargetMode.EditingWidget -> mode.widgetId
            is StudioTargetMode.ConfigureWidget -> mode.widgetId
            StudioTargetMode.NewDraft -> return
        }
        val state = _uiState.value
        scope.launch {
            withContext(Dispatchers.IO) {
                val existing = repository.getWidgetInstance(widgetId)
                val now = System.currentTimeMillis()
                val wordId = state.previewWord?.id ?: existing?.currentWordId
                val updated = WidgetInstanceState(
                    widgetId = widgetId,
                    config = state.config,
                    currentWordId = wordId,
                    revealStage = 0,
                    lastRotatedAt = existing?.lastRotatedAt ?: now,
                    recentWordIds = existing?.recentWordIds ?: state.previewRecentIds
                )
                repository.upsertWidgetInstance(updated)
                if (existing == null) {
                    MandarinWidgetProvider.markWidgetNewlyCreated(widgetId, now)
                }
                MandarinWidgetProvider.updateWidget(context, widgetId)
                WidgetRotationWorker.syncSchedule(context, repository.getAllWidgetInstances())
            }
            onSaved()
        }
    }

    fun requestPinWidget(context: Context, onResult: (PinAttemptResult) -> Unit) {
        val appWidgetManager = AppWidgetManager.getInstance(context)
        if (!appWidgetManager.isRequestPinAppWidgetSupported) {
            onResult(PinAttemptResult.UNSUPPORTED_LAUNCHER)
            return
        }
        val config = _uiState.value.config
        val previewWordId = _uiState.value.previewWord?.id
        scope.launch {
            val pin = withContext(Dispatchers.IO) {
                repository.savePendingPin(config, previewWordId)
            }
            val provider = ComponentName(context, MandarinWidgetProvider::class.java)
            val callbackIntent = Intent(context, MandarinWidgetProvider::class.java).apply {
                action = MandarinWidgetProvider.ACTION_PIN_SUCCESS
                putExtra(MandarinWidgetProvider.EXTRA_PENDING_PIN_TOKEN, pin.token)
            }
            val successCallback = PendingIntent.getBroadcast(
                context,
                pin.token.hashCode(),
                callbackIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            )
            val requested = appWidgetManager.requestPinAppWidget(provider, null, successCallback)
            onResult(
                if (requested) PinAttemptResult.REQUESTED else PinAttemptResult.UNSUPPORTED_LAUNCHER
            )
        }
    }

    private fun recomputePoolAndPreview(forceNewWord: Boolean) {
        val state = _uiState.value
        scope.launch {
            val (stats, nextWord) = withContext(Dispatchers.IO) {
                val pool = repository.getDeduplicatedPool(state.config.selectedSources)
                val progress = repository.getAllProgress()
                val now = System.currentTimeMillis()
                val computedStats = PoolSelector.computePoolStats(
                    deduplicatedPool = pool,
                    progressBySimplified = progress,
                    respectCooldown = state.config.respectCooldown,
                    nowMillis = now
                )
                val keepCurrent = !forceNewWord &&
                    state.previewWord != null &&
                    pool.any { it.id == state.previewWord.id }
                val word = if (keepCurrent) {
                    state.previewWord
                } else {
                    PoolSelector.selectNextWord(
                        deduplicatedPool = pool,
                        progressBySimplified = progress,
                        respectCooldown = state.config.respectCooldown,
                        recentWordIds = state.previewRecentIds,
                        nowMillis = now
                    )
                }
                computedStats to word
            }
            _uiState.update {
                it.copy(
                    poolStats = stats,
                    previewWord = nextWord
                )
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        scope.cancel()
    }

    private data class RepositorySnapshot(
        val lists: List<VocabListWithStructure>,
        val activeWidgets: List<WidgetInstanceState>,
        val templates: List<WidgetTemplate>,
        val poolStats: PoolStats,
        val previewWord: VocabWord?
    )
}
