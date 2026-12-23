package io.github.gonnavrem.mandarinwidget.widget

import io.github.gonnavrem.mandarinwidget.domain.model.DisplayMode
import io.github.gonnavrem.mandarinwidget.domain.model.RotationMode
import io.github.gonnavrem.mandarinwidget.domain.model.ScriptMode
import io.github.gonnavrem.mandarinwidget.domain.model.VocabWord
import io.github.gonnavrem.mandarinwidget.domain.model.WidgetBreakpoint
import io.github.gonnavrem.mandarinwidget.domain.model.WidgetConfig
import io.github.gonnavrem.mandarinwidget.domain.model.WidgetInstanceState

sealed class CardTapOutcome {
    data class AdvanceReveal(val newRevealStage: Int) : CardTapOutcome()
    data object OpenTarget : CardTapOutcome()
}

enum class WidgetRotationTrigger {
    REROLL,
    MARK_KNOWN,
    AUTO_ROTATE
}

/**
 * Pure, framework-free state machine for widget breakpoints, hidden-mode reveal stages,
 * rotation triggers, and periodic rotation scheduling.
 */
object WidgetInteractionLogic {

    const val COMPACT_MAX_WIDTH_DP = 160f
    const val COMPACT_MAX_HEIGHT_DP = 95f
    const val SQUARE_MAX_WIDTH_DP = 190f
    const val MAX_REVEAL_STAGE = 2

    fun resolveBreakpoint(widthDp: Float, heightDp: Float): WidgetBreakpoint {
        return when {
            widthDp <= COMPACT_MAX_WIDTH_DP && heightDp <= COMPACT_MAX_HEIGHT_DP ->
                WidgetBreakpoint.COMPACT
            widthDp > COMPACT_MAX_WIDTH_DP && heightDp <= COMPACT_MAX_HEIGHT_DP ->
                WidgetBreakpoint.WIDE_STRIP
            widthDp <= SQUARE_MAX_WIDTH_DP && heightDp > COMPACT_MAX_HEIGHT_DP ->
                WidgetBreakpoint.SQUARE
            else ->
                WidgetBreakpoint.EXPANDED_CARD
        }
    }

    fun resolveCardTap(displayMode: DisplayMode, currentRevealStage: Int): CardTapOutcome {
        return when (displayMode) {
            DisplayMode.FULL_CARD -> CardTapOutcome.OpenTarget
            DisplayMode.HIDDEN_PROGRESSIVE -> when {
                currentRevealStage <= 0 -> CardTapOutcome.AdvanceReveal(1)
                currentRevealStage == 1 -> CardTapOutcome.AdvanceReveal(2)
                else -> CardTapOutcome.OpenTarget
            }
            DisplayMode.HIDDEN_ALL_AT_ONCE -> when {
                currentRevealStage < MAX_REVEAL_STAGE -> CardTapOutcome.AdvanceReveal(MAX_REVEAL_STAGE)
                else -> CardTapOutcome.OpenTarget
            }
        }
    }

    fun isPinyinVisible(displayMode: DisplayMode, revealStage: Int): Boolean {
        return displayMode == DisplayMode.FULL_CARD || revealStage >= 1
    }

    fun isMeaningVisible(displayMode: DisplayMode, revealStage: Int): Boolean {
        return displayMode == DisplayMode.FULL_CARD || revealStage >= MAX_REVEAL_STAGE
    }

    fun shouldShowRevealHint(displayMode: DisplayMode, revealStage: Int): Boolean {
        return displayMode != DisplayMode.FULL_CARD && revealStage < MAX_REVEAL_STAGE
    }

    /**
     * Gives the Hanzi extra visual prominence in hidden mode before pinyin/meaning are revealed.
     */
    fun hanziScaleBoost(
        displayMode: DisplayMode,
        revealStage: Int,
        breakpoint: WidgetBreakpoint
    ): Float {
        if (displayMode == DisplayMode.FULL_CARD || revealStage > 0) return 1.0f
        return when (breakpoint) {
            WidgetBreakpoint.SQUARE, WidgetBreakpoint.EXPANDED_CARD -> 1.18f
            WidgetBreakpoint.COMPACT, WidgetBreakpoint.WIDE_STRIP -> 1.10f
        }
    }

    fun applyRotationTransition(
        state: WidgetInstanceState,
        @Suppress("UNUSED_PARAMETER") trigger: WidgetRotationTrigger,
        newWordId: Long?,
        nowMillis: Long,
        nextRecentWordIds: List<Long>
    ): WidgetInstanceState {
        return state.copy(
            currentWordId = newWordId,
            revealStage = 0,
            lastRotatedAt = nowMillis,
            recentWordIds = nextRecentWordIds
        )
    }

    fun isRotationDue(
        config: WidgetConfig,
        lastRotatedAt: Long,
        nowMillis: Long
    ): Boolean {
        if (config.rotationMode == RotationMode.MANUAL) return false
        val intervalMs = config.autoIntervalMinutes.coerceAtLeast(1).toLong() * 60_000L
        return (nowMillis - lastRotatedAt) >= intervalMs
    }

    fun requiresPeriodicRotation(widgets: Collection<WidgetInstanceState>): Boolean {
        return widgets.any {
            it.config.rotationMode == RotationMode.AUTO ||
                it.config.rotationMode == RotationMode.HYBRID
        }
    }

    fun primaryHanziText(word: VocabWord, scriptMode: ScriptMode): String {
        return when (scriptMode) {
            ScriptMode.SIMPLIFIED -> word.simplified
            ScriptMode.TRADITIONAL -> word.traditional.ifBlank { word.simplified }
            ScriptMode.SIMPLIFIED_WITH_TRADITIONAL -> word.simplified
        }
    }

    fun secondaryTraditionalText(word: VocabWord, scriptMode: ScriptMode): String? {
        if (scriptMode != ScriptMode.SIMPLIFIED_WITH_TRADITIONAL) return null
        val trad = word.traditional.trim()
        return if (trad.isNotEmpty() && trad != word.simplified.trim()) trad else null
    }
}
