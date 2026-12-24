package io.github.gonnavrem.mandarinwidget.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.SizeF
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import io.github.gonnavrem.mandarinwidget.MandarinApplication
import io.github.gonnavrem.mandarinwidget.R
import io.github.gonnavrem.mandarinwidget.ui.detail.WordDetailActivity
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

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        if (appWidgetIds.isEmpty()) return
        val pendingResult = goAsync()
        val container = MandarinApplication.from(context).container
        container.applicationScope.launch {
            try {
                for (widgetId in appWidgetIds) {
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
                if (initialWord != null) {
                    container.repository.recordWordShown(initialWord.simplified, now)
                }
                pushWidgetViews(
                    context,
                    AppWidgetManager.getInstance(context),
                    state,
                    initialWord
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
            widgetId: Int
        ) {
            val state = ensureWidgetState(repository, widgetId)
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
            pushWidgetViews(context, appWidgetManager, finalState, word)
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
            if (initialWord != null) {
                repository.recordWordShown(initialWord.simplified, now)
            }
            return newState
        }

        private fun pushWidgetViews(
            context: Context,
            appWidgetManager: AppWidgetManager,
            state: WidgetInstanceState,
            word: VocabWord?
        ) {
            val sizeMap: Map<SizeF, RemoteViews> = mapOf(
                SizeF(100f, 40f) to buildBreakpointViews(
                    context, state, word, WidgetBreakpoint.COMPACT, 150f, 80f
                ),
                SizeF(161f, 40f) to buildBreakpointViews(
                    context, state, word, WidgetBreakpoint.WIDE_STRIP, 280f, 80f
                ),
                SizeF(100f, 96f) to buildBreakpointViews(
                    context, state, word, WidgetBreakpoint.SQUARE, 180f, 180f
                ),
                SizeF(191f, 96f) to buildBreakpointViews(
                    context, state, word, WidgetBreakpoint.EXPANDED_CARD, 300f, 200f
                )
            )
            appWidgetManager.updateAppWidget(state.widgetId, RemoteViews(sizeMap))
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

            // 5. Level badge (clean typographic label, no box) & optional traditional form
            if (breakpoint != WidgetBreakpoint.COMPACT) {
                val badgeText = word.level.trim()
                if (config.showLevelBadge && badgeText.isNotEmpty()) {
                    views.setViewVisibility(R.id.widget_badge, View.VISIBLE)
                    views.setTextViewText(R.id.widget_badge, badgeText)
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

            // 6. Hanzi bitmap rendering (with extra focus scale in hidden-mode stage 0)
            val (hanziMaxWDp, hanziMaxHDp, baseHanziScale) = when (breakpoint) {
                WidgetBreakpoint.COMPACT -> Triple(112f, 34f, 0.76f)
                WidgetBreakpoint.WIDE_STRIP -> Triple(112f, 44f, 0.86f)
                WidgetBreakpoint.SQUARE -> Triple(156f, 58f, 0.96f)
                WidgetBreakpoint.EXPANDED_CARD -> Triple(264f, 84f, 1.08f)
            }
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
                maxWidthPx = (hanziMaxWDp * density).roundToInt(),
                maxHeightPx = (hanziMaxHDp * density).roundToInt(),
                scaleMultiplier = baseHanziScale * hanziBoost
            )
            views.setViewVisibility(R.id.widget_hanzi_image, View.VISIBLE)
            views.setImageViewBitmap(R.id.widget_hanzi_image, hanziBitmap)

            // 7. Pinyin, Meaning & Hidden Mode reveal hint
            val showPinyin = WidgetInteractionLogic.isPinyinVisible(config.displayMode, state.revealStage) &&
                word.pinyin.isNotBlank()
            val showMeaning = WidgetInteractionLogic.isMeaningVisible(config.displayMode, state.revealStage) &&
                word.primaryMeaning.isNotBlank()
            val showHint = WidgetInteractionLogic.shouldShowRevealHint(config.displayMode, state.revealStage)

            val (pinyinSp, meaningSp) = when (breakpoint) {
                WidgetBreakpoint.COMPACT -> Pair(
                    config.pinyinSizeSp.coerceIn(10f, 14f),
                    config.meaningSizeSp.coerceIn(9f, 12f)
                )
                WidgetBreakpoint.WIDE_STRIP -> Pair(
                    config.pinyinSizeSp.coerceIn(11f, 16f),
                    config.meaningSizeSp.coerceIn(10f, 14f)
                )
                WidgetBreakpoint.SQUARE -> Pair(
                    config.pinyinSizeSp.coerceIn(12f, 18f),
                    config.meaningSizeSp.coerceIn(11f, 15f)
                )
                WidgetBreakpoint.EXPANDED_CARD -> Pair(
                    config.pinyinSizeSp.coerceIn(13f, 22f),
                    config.meaningSizeSp.coerceIn(11f, 18f)
                )
            }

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
