package io.github.gonnavrem.mandarinwidget.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import io.github.gonnavrem.mandarinwidget.MandarinApplication
import io.github.gonnavrem.mandarinwidget.R
import io.github.gonnavrem.mandarinwidget.ui.detail.WordDetailActivity
import io.github.gonnavrem.mandarinwidget.data.prefs.SettingsStore
import io.github.gonnavrem.mandarinwidget.data.repository.MandarinRepository
import io.github.gonnavrem.mandarinwidget.data.repository.PoolSelector
import io.github.gonnavrem.mandarinwidget.domain.dictionary.DictionaryLauncher
import io.github.gonnavrem.mandarinwidget.domain.model.DisplayMode
import io.github.gonnavrem.mandarinwidget.domain.model.HanziTapAction
import io.github.gonnavrem.mandarinwidget.domain.model.ManualControlStyle
import io.github.gonnavrem.mandarinwidget.domain.model.ToneColorTarget
import io.github.gonnavrem.mandarinwidget.domain.model.VocabWord
import io.github.gonnavrem.mandarinwidget.domain.model.WidgetBreakpoint
import io.github.gonnavrem.mandarinwidget.domain.model.WidgetConfig
import io.github.gonnavrem.mandarinwidget.domain.model.WidgetInstanceState
import io.github.gonnavrem.mandarinwidget.domain.pinyin.PinyinUtils
import io.github.gonnavrem.mandarinwidget.widget.render.HanziBitmapRenderer
import io.github.gonnavrem.mandarinwidget.widget.render.WidgetSurfaceRenderer
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

class MandarinWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        if (appWidgetIds.isEmpty()) return
        val pendingResult = goAsync()
        val container = MandarinApplication.from(context).container
        container.applicationScope.launch {
            try {
                container.repository.ensureSeededBlocking()
                for (widgetId in appWidgetIds) {
                    renderAndPushWidget(context, appWidgetManager, container.repository, widgetId)
                }
                WidgetRotationWorker.syncSchedule(context, container.repository.getAllWidgetInstances())
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        val pendingResult = goAsync()
        val container = MandarinApplication.from(context).container
        container.applicationScope.launch {
            try {
                container.repository.ensureSeededBlocking()
                renderAndPushWidget(
                    context = context,
                    appWidgetManager = appWidgetManager,
                    repository = container.repository,
                    widgetId = appWidgetId,
                    optionsOverride = newOptions
                )
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        if (appWidgetIds.isEmpty()) return
        val pendingResult = goAsync()
        val container = MandarinApplication.from(context).container
        container.applicationScope.launch {
            try {
                for (widgetId in appWidgetIds) {
                    newlyCreatedWidgetTimes.remove(widgetId)
                    container.repository.deleteWidgetInstance(widgetId)
                }
                WidgetRotationWorker.syncSchedule(context, container.repository.getAllWidgetInstances())
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_CARD_TAP -> handleCardTap(context, intent)
            ACTION_REROLL -> handleReroll(context, intent)
            ACTION_MARK_KNOWN -> handleMarkKnown(context, intent)
            ACTION_SPEAK_TTS -> handleSpeakTts(context, intent)
            ACTION_PIN_SUCCESS -> handlePinSuccess(context, intent)
            else -> super.onReceive(context, intent)
        }
    }

    private fun handleCardTap(context: Context, intent: Intent) {
        val widgetId = intent.getIntExtra(EXTRA_WIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return

        val pendingResult = goAsync()
        val container = MandarinApplication.from(context).container
        container.applicationScope.launch {
            try {
                container.repository.ensureSeededBlocking()
                val state = ensureWidgetState(container.repository, widgetId)
                val word = state.currentWordId?.let { container.repository.getWordById(it) }
                if (word == null) {
                    renderAndPushWidget(
                        context,
                        AppWidgetManager.getInstance(context),
                        container.repository,
                        widgetId
                    )
                    return@launch
                }

                when (val outcome = WidgetInteractionLogic.resolveCardTap(state.config.displayMode, state.revealStage)) {
                    is CardTapOutcome.AdvanceReveal -> {
                        val updated = state.copy(revealStage = outcome.newRevealStage)
                        container.repository.upsertWidgetInstance(updated)
                        pushWidgetViews(
                            context,
                            AppWidgetManager.getInstance(context),
                            updated,
                            word
                        )
                    }
                    CardTapOutcome.OpenTarget -> {
                        openWordTarget(context, container.repository, word, widgetId)
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun handleReroll(context: Context, intent: Intent) {
        val widgetId = intent.getIntExtra(EXTRA_WIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return

        val pendingResult = goAsync()
        val container = MandarinApplication.from(context).container
        container.applicationScope.launch {
            try {
                container.repository.ensureSeededBlocking()
                ensureWidgetState(container.repository, widgetId)
                val rotated = container.repository.rotateWidgetWord(widgetId)
                if (rotated != null) {
                    pushWidgetViews(
                        context,
                        AppWidgetManager.getInstance(context),
                        rotated.first,
                        rotated.second
                    )
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun handleMarkKnown(context: Context, intent: Intent) {
        val widgetId = intent.getIntExtra(EXTRA_WIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return

        val pendingResult = goAsync()
        val container = MandarinApplication.from(context).container
        container.applicationScope.launch {
            try {
                container.repository.ensureSeededBlocking()
                val state = ensureWidgetState(container.repository, widgetId)
                val currentWord = state.currentWordId?.let { container.repository.getWordById(it) }
                if (currentWord != null) {
                    container.repository.markWordKnown(currentWord.simplified)
                }
                val rotated = container.repository.rotateWidgetWord(widgetId)
                if (rotated != null) {
                    pushWidgetViews(
                        context,
                        AppWidgetManager.getInstance(context),
                        rotated.first,
                        rotated.second
                    )
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun handleSpeakTts(context: Context, intent: Intent) {
        val widgetId = intent.getIntExtra(EXTRA_WIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return

        val pendingResult = goAsync()
        val container = MandarinApplication.from(context).container
        container.applicationScope.launch {
            var handedOffToTts = false
            try {
                container.repository.ensureSeededBlocking()
                val state = container.repository.getWidgetInstance(widgetId)
                val word = state?.currentWordId?.let { container.repository.getWordById(it) }
                if (word != null) {
                    val speechRate = container.repository.currentSettings().ttsSpeechRate
                    handedOffToTts = true
                    WidgetTtsSpeaker.speak(
                        context = context,
                        text = word.simplified,
                        speechRate = speechRate,
                        onComplete = { pendingResult.finish() }
                    )
                }
            } finally {
                if (!handedOffToTts) {
                    pendingResult.finish()
                }
            }
        }
    }

    private fun handlePinSuccess(context: Context, intent: Intent) {
        val widgetId = intent.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        )
        val token = intent.getStringExtra(EXTRA_PENDING_PIN_TOKEN)
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID || token.isNullOrBlank()) return

        val pendingResult = goAsync()
        val container = MandarinApplication.from(context).container
        container.applicationScope.launch {
            try {
                container.repository.ensureSeededBlocking()
                val pin = container.repository.consumePendingPin(token) ?: return@launch
                val now = System.currentTimeMillis()
                val initialWord = pin.previewWordId?.let { container.repository.getWordById(it) }
                    ?: container.repository.pickNextWordForConfig(pin.config, emptyList(), now)
                val recent = if (initialWord != null) {
                    PoolSelector.appendRecentWordId(emptyList(), initialWord.id)
                } else {
                    emptyList()
                }
                val state = WidgetInstanceState(
                    widgetId = widgetId,
                    config = pin.config,
                    currentWordId = initialWord?.id,
                    revealStage = 0,
                    lastRotatedAt = now,
                    recentWordIds = recent
                )
                container.repository.upsertWidgetInstance(state)
                markWidgetNewlyCreated(widgetId, now)
                if (initialWord != null) {
                    container.repository.recordWordShown(initialWord.simplified, now)
                }
                val appWidgetManager = AppWidgetManager.getInstance(context)
                val options = appWidgetManager.getAppWidgetOptions(widgetId)
                tryCaptureInitialCalibration(context, container.settingsStore, widgetId, options)
                pushWidgetViews(
                    context,
                    appWidgetManager,
                    state,
                    initialWord,
                    optionsOverride = options
                )
                WidgetRotationWorker.syncSchedule(context, container.repository.getAllWidgetInstances())
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun openWordTarget(
        context: Context,
        repository: MandarinRepository,
        word: VocabWord,
        widgetId: Int
    ) {
        val settings = repository.currentSettings()
        when (settings.hanziTapAction) {
            HanziTapAction.DIRECT_PLECO -> {
                DictionaryLauncher.openPlecoOrFallback(context, word.simplified, settings)
            }
            HanziTapAction.DIRECT_WEB -> {
                DictionaryLauncher.openWebDictionary(
                    context = context,
                    hanzi = word.simplified,
                    dictionary = settings.preferredWebDictionary,
                    customTemplate = settings.customDictionaryUrlTemplate
                )
            }
            HanziTapAction.IN_APP_DETAIL -> {
                val launchIntent = Intent(context, WordDetailActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    putExtra(EXTRA_WORD_ID, word.id)
                    putExtra(EXTRA_WIDGET_ID, widgetId)
                }
                context.startActivity(launchIntent)
            }
        }
    }

    companion object {
        const val ACTION_CARD_TAP = "io.github.gonnavrem.mandarinwidget.action.CARD_TAP"
        const val ACTION_REROLL = "io.github.gonnavrem.mandarinwidget.action.REROLL"
        const val ACTION_MARK_KNOWN = "io.github.gonnavrem.mandarinwidget.action.MARK_KNOWN"
        const val ACTION_SPEAK_TTS = "io.github.gonnavrem.mandarinwidget.action.SPEAK_TTS"
        const val ACTION_PIN_SUCCESS = "io.github.gonnavrem.mandarinwidget.action.PIN_SUCCESS"

        const val EXTRA_WIDGET_ID = "extra_widget_id"
        const val EXTRA_PENDING_PIN_TOKEN = "extra_pending_pin_token"
        const val EXTRA_WORD_ID = "extra_word_id"

        private const val RC_CARD_TAP = 1
        private const val RC_REROLL = 2
        private const val RC_MARK_KNOWN = 3
        private const val RC_SPEAK_TTS = 4

        /**
         * Tracks newly created widget IDs and their creation timestamps so initial 2×2
         * calibration is captured once on placement and never overwritten by later user resizes.
         */
        private val newlyCreatedWidgetTimes = ConcurrentHashMap<Int, Long>()

        fun markWidgetNewlyCreated(widgetId: Int, nowMillis: Long = System.currentTimeMillis()) {
            if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                newlyCreatedWidgetTimes[widgetId] = nowMillis
            }
        }

        fun resolvePortraitScreenSizeDp(context: Context): Pair<Float, Float> {
            val configuration = context.resources.configuration
            return LauncherGridEstimator.resolvePortraitScreenDimensions(
                rawScreenWidthDp = configuration.screenWidthDp.toFloat(),
                rawScreenHeightDp = configuration.screenHeightDp.toFloat()
            )
        }

        fun resolveActiveWidgetPortraitSize(
            context: Context,
            widgetId: Int
        ): ResolvedWidgetSizeDp? {
            if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return null
            val options = AppWidgetManager.getInstance(context).getAppWidgetOptions(widgetId)
            return extractPortraitSize(options)
        }

        fun updateWidget(context: Context, widgetId: Int) {
            val container = MandarinApplication.from(context).container
            val appWidgetManager = AppWidgetManager.getInstance(context)
            renderAndPushWidget(context, appWidgetManager, container.repository, widgetId)
        }

        fun updateAllWidgets(context: Context) {
            val appWidgetManager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, MandarinWidgetProvider::class.java)
            val widgetIds = appWidgetManager.getAppWidgetIds(component)
            if (widgetIds.isEmpty()) return
            val repository = MandarinApplication.from(context).container.repository
            for (widgetId in widgetIds) {
                renderAndPushWidget(context, appWidgetManager, repository, widgetId)
            }
        }

        private fun renderAndPushWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            repository: MandarinRepository,
            widgetId: Int,
            optionsOverride: Bundle? = null
        ) {
            val state = ensureWidgetState(repository, widgetId)
            val options = optionsOverride ?: appWidgetManager.getAppWidgetOptions(widgetId)
            val settingsStore = MandarinApplication.from(context).container.settingsStore
            tryCaptureInitialCalibration(context, settingsStore, widgetId, options)

            var word = state.currentWordId?.let { repository.getWordById(it) }
            var finalState = state
            if (word == null) {
                val now = System.currentTimeMillis()
                word = repository.pickNextWordForConfig(state.config, state.recentWordIds, now)
                if (word != null) {
                    val nextRecent = PoolSelector.appendRecentWordId(state.recentWordIds, word.id)
                    finalState = state.copy(
                        currentWordId = word.id,
                        revealStage = 0,
                        lastRotatedAt = now,
                        recentWordIds = nextRecent
                    )
                    repository.upsertWidgetInstance(finalState)
                    repository.recordWordShown(word.simplified, now)
                }
            }
            pushWidgetViews(context, appWidgetManager, finalState, word, optionsOverride = options)
        }

        private fun ensureWidgetState(
            repository: MandarinRepository,
            widgetId: Int
        ): WidgetInstanceState {
            repository.getWidgetInstance(widgetId)?.let { return it }
            val now = System.currentTimeMillis()
            val defaultConfig = WidgetConfig()
            val initialWord = repository.pickNextWordForConfig(defaultConfig, emptyList(), now)
            val recent = if (initialWord != null) {
                PoolSelector.appendRecentWordId(emptyList(), initialWord.id)
            } else {
                emptyList()
            }
            val newState = WidgetInstanceState(
                widgetId = widgetId,
                config = defaultConfig,
                currentWordId = initialWord?.id,
                revealStage = 0,
                lastRotatedAt = now,
                recentWordIds = recent
            )
            repository.upsertWidgetInstance(newState)
            markWidgetNewlyCreated(widgetId, now)
            if (initialWord != null) {
                repository.recordWordShown(initialWord.simplified, now)
            }
            return newState
        }

        private fun tryCaptureInitialCalibration(
            context: Context,
            settingsStore: SettingsStore,
            widgetId: Int,
            options: Bundle?
        ) {
            val createdAt = newlyCreatedWidgetTimes[widgetId] ?: return
            val now = System.currentTimeMillis()
            if (now - createdAt > LauncherGridEstimator.INITIAL_CAPTURE_WINDOW_MILLIS) {
                newlyCreatedWidgetTimes.remove(widgetId)
                return
            }
            val portraitSize = extractPortraitSize(options) ?: return
            // Consume on the first non-empty options observation so subsequent user resizes never calibrate.
            newlyCreatedWidgetTimes.remove(widgetId)

            val (portraitScreenW, portraitScreenH) = resolvePortraitScreenSizeDp(context)
            if (LauncherGridEstimator.shouldCaptureInitialCalibration(
                    createdAtMillis = createdAt,
                    nowMillis = now,
                    portraitSize = portraitSize,
                    portraitScreenWidthDp = portraitScreenW
                )
            ) {
                settingsStore.saveLauncherGridCalibration(
                    LauncherGridCalibration(
                        measured2x2WidthDp = portraitSize.widthDp,
                        measured2x2HeightDp = portraitSize.heightDp,
                        measuredScreenWidthDp = portraitScreenW,
                        measuredScreenHeightDp = portraitScreenH,
                        measuredAtMillis = now
                    )
                )
            }
        }

        private fun extractPortraitSize(options: Bundle?): ResolvedWidgetSizeDp? {
            if (options == null) return null
            val rawSizes: List<SizeF>? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                options.getParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, SizeF::class.java)
            } else {
                @Suppress("DEPRECATION")
                options.getParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES)
            }
            val resolvedSizes = rawSizes.orEmpty().map { ResolvedWidgetSizeDp(it.width, it.height) }
            val minW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
            val maxH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)
            val maxW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0)
            val minH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
            return LauncherGridEstimator.selectPortraitSize(
                sizes = resolvedSizes,
                minWidthDp = minW,
                maxHeightDp = maxH,
                maxWidthDp = maxW,
                minHeightDp = minH
            )
        }

        private fun pushWidgetViews(
            context: Context,
            appWidgetManager: AppWidgetManager,
            state: WidgetInstanceState,
            word: VocabWord?,
            optionsOverride: Bundle? = null
        ) {
            val options = optionsOverride ?: appWidgetManager.getAppWidgetOptions(state.widgetId)
            val reportedSizes = extractReportedSizes(options)
            val sizeMap: Map<SizeF, RemoteViews> = if (reportedSizes.isNotEmpty()) {
                reportedSizes.associateWith { size ->
                    val breakpoint = WidgetInteractionLogic.resolveBreakpoint(size.width, size.height)
                    buildBreakpointViews(
                        context = context,
                        state = state,
                        word = word,
                        breakpoint = breakpoint,
                        surfaceWidthDp = size.width,
                        surfaceHeightDp = size.height
                    )
                }
            } else {
                mapOf(
                    SizeF(100f, 40f) to buildBreakpointViews(
                        context, state, word, WidgetBreakpoint.COMPACT, 148f, 76f
                    ),
                    SizeF(161f, 40f) to buildBreakpointViews(
                        context, state, word, WidgetBreakpoint.WIDE_STRIP, 304f, 76f
                    ),
                    SizeF(100f, 121f) to buildBreakpointViews(
                        context, state, word, WidgetBreakpoint.SQUARE, 164f, 160f
                    ),
                    SizeF(211f, 121f) to buildBreakpointViews(
                        context, state, word, WidgetBreakpoint.EXPANDED_CARD, 312f, 168f
                    )
                )
            }
            appWidgetManager.updateAppWidget(state.widgetId, RemoteViews(sizeMap))
        }

        private fun extractReportedSizes(options: Bundle?): List<SizeF> {
            if (options == null) return emptyList()
            val sizes: List<SizeF>? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                options.getParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, SizeF::class.java)
            } else {
                @Suppress("DEPRECATION")
                options.getParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES)
            }
            val valid = sizes.orEmpty().filter { it.width > 0f && it.height > 0f }.distinct()
            if (valid.isNotEmpty()) return valid

            val minW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
            val maxH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)
            val maxW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0)
            val minH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
            val fallback = buildList {
                if (minW > 0 && maxH > 0) add(SizeF(minW.toFloat(), maxH.toFloat()))
                if (maxW > 0 && minH > 0) add(SizeF(maxW.toFloat(), minH.toFloat()))
            }.distinct()
            return fallback
        }

        private fun buildBreakpointViews(
            context: Context,
            state: WidgetInstanceState,
            word: VocabWord?,
            breakpoint: WidgetBreakpoint,
            surfaceWidthDp: Float,
            surfaceHeightDp: Float
        ): RemoteViews {
            val layoutId = when (breakpoint) {
                WidgetBreakpoint.COMPACT -> R.layout.widget_layout_compact
                WidgetBreakpoint.WIDE_STRIP -> R.layout.widget_layout_wide_strip
                WidgetBreakpoint.SQUARE -> R.layout.widget_layout_square
                WidgetBreakpoint.EXPANDED_CARD -> R.layout.widget_layout_expanded
            }
            val views = RemoteViews(context.packageName, layoutId)
            val config = state.config
            val density = context.resources.displayMetrics.density
            val colors = WidgetSurfaceRenderer.resolveColors(context, config)

            // 1. Background surface bitmap
            val surfaceW = (surfaceWidthDp * density).roundToInt().coerceAtLeast(1)
            val surfaceH = (surfaceHeightDp * density).roundToInt().coerceAtLeast(1)
            val bgBitmap = WidgetSurfaceRenderer.renderBackgroundBitmap(
                context = context,
                config = config,
                widthPx = surfaceW,
                heightPx = surfaceH
            )
            views.setImageViewBitmap(R.id.widget_background, bgBitmap)

            // 2. Click PendingIntents
            views.setOnClickPendingIntent(
                R.id.widget_content_tap_area,
                buildActionPendingIntent(context, state.widgetId, ACTION_CARD_TAP, RC_CARD_TAP)
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_reroll,
                buildActionPendingIntent(context, state.widgetId, ACTION_REROLL, RC_REROLL)
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_known,
                buildActionPendingIntent(context, state.widgetId, ACTION_MARK_KNOWN, RC_MARK_KNOWN)
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_speak,
                buildActionPendingIntent(context, state.widgetId, ACTION_SPEAK_TTS, RC_SPEAK_TTS)
            )

            // 3. Action button visibility & tinting
            val showReroll = config.manualControlStyle != ManualControlStyle.NONE
            val showKnown = config.manualControlStyle == ManualControlStyle.REROLL_AND_KNOWN
            val showSpeak = config.showTtsButton && word != null

            views.setViewVisibility(R.id.widget_btn_reroll, if (showReroll) View.VISIBLE else View.GONE)
            views.setViewVisibility(R.id.widget_btn_known, if (showKnown) View.VISIBLE else View.GONE)
            views.setViewVisibility(R.id.widget_btn_speak, if (showSpeak) View.VISIBLE else View.GONE)

            val iconTint = WidgetSurfaceRenderer.applyAlpha(colors.accentColorArgb, 0.9f)
            views.setInt(R.id.widget_btn_reroll, "setColorFilter", iconTint)
            views.setInt(R.id.widget_btn_known, "setColorFilter", iconTint)
            views.setInt(R.id.widget_btn_speak, "setColorFilter", iconTint)
            views.setInt(R.id.widget_reveal_icon, "setColorFilter", colors.meaningColorArgb)

            val anyActionInContainer = if (breakpoint == WidgetBreakpoint.COMPACT || breakpoint == WidgetBreakpoint.WIDE_STRIP) {
                val (showSpacer1, showSpacer2) = WidgetInteractionLogic.resolveSingleRowActionSpacers(
                    showSpeak = showSpeak,
                    showReroll = showReroll,
                    showKnown = showKnown
                )
                views.setViewVisibility(
                    R.id.widget_action_spacer_1,
                    if (showSpacer1) View.VISIBLE else View.GONE
                )
                views.setViewVisibility(
                    R.id.widget_action_spacer_2,
                    if (showSpacer2) View.VISIBLE else View.GONE
                )
                showReroll || showKnown || showSpeak
            } else {
                showReroll || showKnown
            }
            views.setViewVisibility(
                R.id.widget_actions_container,
                if (anyActionInContainer) View.VISIBLE else View.GONE
            )

            // 4. Empty pool fallback state
            if (word == null) {
                if (breakpoint != WidgetBreakpoint.COMPACT) {
                    views.setViewVisibility(R.id.widget_badge, View.GONE)
                    views.setViewVisibility(R.id.widget_traditional, View.GONE)
                }
                views.setViewVisibility(R.id.widget_hanzi_image, View.GONE)
                views.setViewVisibility(R.id.widget_pinyin, View.GONE)
                views.setViewVisibility(R.id.widget_reveal_hint_row, View.GONE)
                views.setViewVisibility(R.id.widget_meaning, View.VISIBLE)
                views.setTextViewText(R.id.widget_meaning, context.getString(R.string.widget_empty_pool))
                views.setTextColor(R.id.widget_meaning, colors.meaningColorArgb)
                return views
            }

            val metrics = WidgetInteractionLogic.resolveLayoutMetrics(
                breakpoint = breakpoint,
                widthDp = surfaceWidthDp,
                heightDp = surfaceHeightDp,
                config = config,
                revealStage = state.revealStage
            )

            // 5. Level badge (clean typographic label, no box) & optional traditional form
            if (breakpoint != WidgetBreakpoint.COMPACT) {
                val badgeText = word.level.trim()
                if (config.showLevelBadge && badgeText.isNotEmpty()) {
                    views.setViewVisibility(R.id.widget_badge, View.VISIBLE)
                    views.setTextViewText(R.id.widget_badge, badgeText)
                    views.setTextViewTextSize(
                        R.id.widget_badge,
                        TypedValue.COMPLEX_UNIT_SP,
                        metrics.badgeSizeSp
                    )
                    views.setTextColor(
                        R.id.widget_badge,
                        WidgetSurfaceRenderer.applyAlpha(colors.accentColorArgb, 0.85f)
                    )
                } else {
                    views.setViewVisibility(R.id.widget_badge, View.GONE)
                }

                val secondaryTrad = WidgetInteractionLogic.secondaryTraditionalText(word, config.scriptMode)
                if (secondaryTrad != null) {
                    views.setViewVisibility(R.id.widget_traditional, View.VISIBLE)
                    views.setTextViewText(R.id.widget_traditional, secondaryTrad)
                    views.setTextColor(R.id.widget_traditional, colors.meaningColorArgb)
                } else {
                    views.setViewVisibility(R.id.widget_traditional, View.GONE)
                }
            }

            if (breakpoint == WidgetBreakpoint.WIDE_STRIP) {
                views.setViewLayoutWidth(
                    R.id.widget_hanzi_container,
                    metrics.hanziMaxWidthDp,
                    TypedValue.COMPLEX_UNIT_DIP
                )
            }

            // 6. Hanzi bitmap rendering (with extra focus scale in hidden-mode stage 0)
            val hanziBoost = WidgetInteractionLogic.hanziScaleBoost(
                config.displayMode,
                state.revealStage,
                breakpoint
            )
            val primaryHanzi = WidgetInteractionLogic.primaryHanziText(word, config.scriptMode)
            val hanziBitmap = HanziBitmapRenderer.renderHanziBitmap(
                context = context,
                hanzi = primaryHanzi,
                pinyin = word.pinyin,
                config = config,
                resolvedColors = colors,
                maxWidthPx = (metrics.hanziMaxWidthDp * density).roundToInt(),
                maxHeightPx = (metrics.hanziMaxHeightDp * density).roundToInt(),
                scaleMultiplier = metrics.baseHanziScale * hanziBoost
            )
            views.setViewVisibility(R.id.widget_hanzi_image, View.VISIBLE)
            views.setImageViewBitmap(R.id.widget_hanzi_image, hanziBitmap)

            // 7. Pinyin, Meaning & Hidden Mode reveal hint
            val showPinyin = WidgetInteractionLogic.isPinyinVisible(config.displayMode, state.revealStage) &&
                word.pinyin.isNotBlank()
            val showMeaning = WidgetInteractionLogic.isMeaningVisible(config.displayMode, state.revealStage) &&
                word.primaryMeaning.isNotBlank()
            val showHint = WidgetInteractionLogic.shouldShowRevealHint(config.displayMode, state.revealStage)

            val pinyinSp = metrics.pinyinSizeSp
            val meaningSp = metrics.meaningSizeSp

            if (showPinyin) {
                views.setViewVisibility(R.id.widget_pinyin, View.VISIBLE)
                views.setTextViewTextSize(R.id.widget_pinyin, TypedValue.COMPLEX_UNIT_SP, pinyinSp)
                val colorizePinyin = config.toneColorTarget == ToneColorTarget.PINYIN_ONLY ||
                    config.toneColorTarget == ToneColorTarget.BOTH
                if (colorizePinyin) {
                    views.setTextViewText(
                        R.id.widget_pinyin,
                        PinyinUtils.buildToneColoredSpannable(word.pinyin, config.tonePalette)
                    )
                } else {
                    views.setTextViewText(R.id.widget_pinyin, word.pinyin)
                    views.setTextColor(R.id.widget_pinyin, colors.pinyinColorArgb)
                }
            } else {
                views.setViewVisibility(R.id.widget_pinyin, View.GONE)
            }

            if (showMeaning) {
                views.setViewVisibility(R.id.widget_meaning, View.VISIBLE)
                views.setInt(R.id.widget_meaning, "setMaxLines", metrics.meaningMaxLines)
                views.setTextViewTextSize(R.id.widget_meaning, TypedValue.COMPLEX_UNIT_SP, meaningSp)
                views.setTextViewText(R.id.widget_meaning, word.primaryMeaning)
                views.setTextColor(R.id.widget_meaning, colors.meaningColorArgb)
            } else {
                views.setViewVisibility(R.id.widget_meaning, View.GONE)
            }

            if (showHint) {
                views.setViewVisibility(R.id.widget_reveal_hint_row, View.VISIBLE)
                val hintRes = when (config.displayMode) {
                    DisplayMode.HIDDEN_PROGRESSIVE -> {
                        if (state.revealStage <= 0) R.string.widget_reveal_hint_pinyin
                        else R.string.widget_reveal_hint_meaning
                    }
                    DisplayMode.HIDDEN_ALL_AT_ONCE -> R.string.widget_reveal_hint_all
                    DisplayMode.FULL_CARD -> R.string.widget_reveal_hint_all
                }
                views.setTextViewText(R.id.widget_reveal_hint, context.getString(hintRes))
                views.setTextColor(
                    R.id.widget_reveal_hint,
                    WidgetSurfaceRenderer.applyAlpha(colors.meaningColorArgb, 0.75f)
                )
            } else {
                views.setViewVisibility(R.id.widget_reveal_hint_row, View.GONE)
            }

            return views
        }

        private fun buildActionPendingIntent(
            context: Context,
            widgetId: Int,
            action: String,
            actionCode: Int
        ): PendingIntent {
            val intent = Intent(context, MandarinWidgetProvider::class.java).apply {
                this.action = action
                putExtra(EXTRA_WIDGET_ID, widgetId)
            }
            val requestCode = widgetId * 16 + actionCode
            return PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }
}
