package io.github.gonnavrem.mandarinwidget.widget

import io.github.gonnavrem.mandarinwidget.domain.model.DisplayMode
import io.github.gonnavrem.mandarinwidget.domain.model.RotationMode
import io.github.gonnavrem.mandarinwidget.domain.model.ScriptMode
import io.github.gonnavrem.mandarinwidget.domain.model.VocabWord
import io.github.gonnavrem.mandarinwidget.domain.model.WidgetBreakpoint
import io.github.gonnavrem.mandarinwidget.domain.model.WidgetConfig
import io.github.gonnavrem.mandarinwidget.domain.model.WidgetInstanceState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetInteractionLogicTest {

    @Test
    fun resolveBreakpoint_mapsAllBoundaryPairsAccurately() {
        // COMPACT: w <= 160 && h <= 120
        assertEquals(WidgetBreakpoint.COMPACT, WidgetInteractionLogic.resolveBreakpoint(110f, 50f))
        assertEquals(WidgetBreakpoint.COMPACT, WidgetInteractionLogic.resolveBreakpoint(160f, 120f))

        // WIDE_STRIP: w > 160 && h <= 120
        assertEquals(WidgetBreakpoint.WIDE_STRIP, WidgetInteractionLogic.resolveBreakpoint(160.1f, 120f))
        assertEquals(WidgetBreakpoint.WIDE_STRIP, WidgetInteractionLogic.resolveBreakpoint(320f, 108f))

        // SQUARE: w <= 210 && h > 120
        assertEquals(WidgetBreakpoint.SQUARE, WidgetInteractionLogic.resolveBreakpoint(160f, 120.1f))
        assertEquals(WidgetBreakpoint.SQUARE, WidgetInteractionLogic.resolveBreakpoint(210f, 190f))

        // EXPANDED_CARD: w > 210 && h > 120
        assertEquals(WidgetBreakpoint.EXPANDED_CARD, WidgetInteractionLogic.resolveBreakpoint(210.1f, 120.1f))
        assertEquals(WidgetBreakpoint.EXPANDED_CARD, WidgetInteractionLogic.resolveBreakpoint(320f, 220f))
    }

    @Test
    fun resolveLayoutMetrics_adaptsHanziHeightAndMeaningLinesConsistently() {
        val fullConfig = WidgetConfig(displayMode = DisplayMode.FULL_CARD)
        val hiddenConfig = WidgetConfig(displayMode = DisplayMode.HIDDEN_PROGRESSIVE)

        val squareFull = WidgetInteractionLogic.resolveLayoutMetrics(
            WidgetBreakpoint.SQUARE, 164f, 160f, fullConfig, revealStage = 0
        )
        val squareHidden = WidgetInteractionLogic.resolveLayoutMetrics(
            WidgetBreakpoint.SQUARE, 164f, 160f, hiddenConfig, revealStage = 0
        )
        assertEquals(38f, squareFull.hanziMaxHeightDp, 0.001f)
        assertEquals(50f, squareHidden.hanziMaxHeightDp, 0.001f)

        val expandedShort = WidgetInteractionLogic.resolveLayoutMetrics(
            WidgetBreakpoint.EXPANDED_CARD, 312f, 168f, fullConfig, revealStage = 0
        )
        val expandedTall = WidgetInteractionLogic.resolveLayoutMetrics(
            WidgetBreakpoint.EXPANDED_CARD, 312f, 240f, hiddenConfig, revealStage = 0
        )
        assertEquals(54f, expandedShort.hanziMaxHeightDp, 0.001f)
        assertEquals(2, expandedShort.meaningMaxLines)
        assertEquals(68f, expandedTall.hanziMaxHeightDp, 0.001f)
        assertEquals(3, expandedTall.meaningMaxLines)
    }

    @Test
    fun resolveCardTap_fullCardOpensImmediately() {
        assertEquals(
            CardTapOutcome.OpenTarget,
            WidgetInteractionLogic.resolveCardTap(DisplayMode.FULL_CARD, 0)
        )
        assertEquals(
            CardTapOutcome.OpenTarget,
            WidgetInteractionLogic.resolveCardTap(DisplayMode.FULL_CARD, 2)
        )
        assertTrue(WidgetInteractionLogic.isPinyinVisible(DisplayMode.FULL_CARD, 0))
        assertTrue(WidgetInteractionLogic.isMeaningVisible(DisplayMode.FULL_CARD, 0))
        assertFalse(WidgetInteractionLogic.shouldShowRevealHint(DisplayMode.FULL_CARD, 0))
    }

    @Test
    fun resolveCardTap_hiddenProgressiveAdvancesZeroOneTwoOpen() {
        assertEquals(
            CardTapOutcome.AdvanceReveal(1),
            WidgetInteractionLogic.resolveCardTap(DisplayMode.HIDDEN_PROGRESSIVE, 0)
        )
        assertEquals(
            CardTapOutcome.AdvanceReveal(2),
            WidgetInteractionLogic.resolveCardTap(DisplayMode.HIDDEN_PROGRESSIVE, 1)
        )
        assertEquals(
            CardTapOutcome.OpenTarget,
            WidgetInteractionLogic.resolveCardTap(DisplayMode.HIDDEN_PROGRESSIVE, 2)
        )

        // Visibility at each stage
        assertFalse(WidgetInteractionLogic.isPinyinVisible(DisplayMode.HIDDEN_PROGRESSIVE, 0))
        assertFalse(WidgetInteractionLogic.isMeaningVisible(DisplayMode.HIDDEN_PROGRESSIVE, 0))
        assertTrue(WidgetInteractionLogic.shouldShowRevealHint(DisplayMode.HIDDEN_PROGRESSIVE, 0))

        assertTrue(WidgetInteractionLogic.isPinyinVisible(DisplayMode.HIDDEN_PROGRESSIVE, 1))
        assertFalse(WidgetInteractionLogic.isMeaningVisible(DisplayMode.HIDDEN_PROGRESSIVE, 1))
        assertTrue(WidgetInteractionLogic.shouldShowRevealHint(DisplayMode.HIDDEN_PROGRESSIVE, 1))

        assertTrue(WidgetInteractionLogic.isPinyinVisible(DisplayMode.HIDDEN_PROGRESSIVE, 2))
        assertTrue(WidgetInteractionLogic.isMeaningVisible(DisplayMode.HIDDEN_PROGRESSIVE, 2))
        assertFalse(WidgetInteractionLogic.shouldShowRevealHint(DisplayMode.HIDDEN_PROGRESSIVE, 2))
    }

    @Test
    fun resolveCardTap_hiddenAllAtOnceAdvancesZeroToTwoThenOpen() {
        assertEquals(
            CardTapOutcome.AdvanceReveal(2),
            WidgetInteractionLogic.resolveCardTap(DisplayMode.HIDDEN_ALL_AT_ONCE, 0)
        )
        assertEquals(
            CardTapOutcome.AdvanceReveal(2),
            WidgetInteractionLogic.resolveCardTap(DisplayMode.HIDDEN_ALL_AT_ONCE, 1)
        )
        assertEquals(
            CardTapOutcome.OpenTarget,
            WidgetInteractionLogic.resolveCardTap(DisplayMode.HIDDEN_ALL_AT_ONCE, 2)
        )
    }

    @Test
    fun rotationTransitions_resetRevealStageToZeroForAllTriggers() {
        val revealedState = WidgetInstanceState(
            widgetId = 42,
            config = WidgetConfig(displayMode = DisplayMode.HIDDEN_PROGRESSIVE),
            currentWordId = 10L,
            revealStage = 2,
            lastRotatedAt = 1_000L,
            recentWordIds = listOf(10L)
        )

        for (trigger in WidgetRotationTrigger.entries) {
            val next = WidgetInteractionLogic.applyRotationTransition(
                state = revealedState,
                trigger = trigger,
                newWordId = 11L,
                nowMillis = 5_000L,
                nextRecentWordIds = listOf(10L, 11L)
            )
            assertEquals("Reveal stage must reset for $trigger", 0, next.revealStage)
            assertEquals(11L, next.currentWordId)
            assertEquals(5_000L, next.lastRotatedAt)
            assertEquals(listOf(10L, 11L), next.recentWordIds)
        }
    }

    @Test
    fun isRotationDue_respectsManualAutoAndHybridBoundary() {
        val baseTime = 1_000_000L
        val intervalMinutes = 60
        val intervalMs = intervalMinutes * 60_000L

        val manualConfig = WidgetConfig(
            rotationMode = RotationMode.MANUAL,
            autoIntervalMinutes = intervalMinutes
        )
        assertFalse(WidgetInteractionLogic.isRotationDue(manualConfig, baseTime, baseTime + intervalMs * 10))

        for (mode in listOf(RotationMode.AUTO, RotationMode.HYBRID)) {
            val config = WidgetConfig(
                rotationMode = mode,
                autoIntervalMinutes = intervalMinutes
            )
            assertFalse(
                "Must not be due 1ms before boundary for $mode",
                WidgetInteractionLogic.isRotationDue(config, baseTime, baseTime + intervalMs - 1L)
            )
            assertTrue(
                "Must be due at exact boundary for $mode",
                WidgetInteractionLogic.isRotationDue(config, baseTime, baseTime + intervalMs)
            )
            assertTrue(
                "Must be due after boundary for $mode",
                WidgetInteractionLogic.isRotationDue(config, baseTime, baseTime + intervalMs + 500L)
            )
        }
    }

    @Test
    fun requiresPeriodicRotation_onlyTrueWhenAutoOrHybridExists() {
        val manualOnly = listOf(
            WidgetInstanceState(1, WidgetConfig(rotationMode = RotationMode.MANUAL))
        )
        assertFalse(WidgetInteractionLogic.requiresPeriodicRotation(emptyList()))
        assertFalse(WidgetInteractionLogic.requiresPeriodicRotation(manualOnly))

        val withAuto = manualOnly + WidgetInstanceState(2, WidgetConfig(rotationMode = RotationMode.AUTO))
        assertTrue(WidgetInteractionLogic.requiresPeriodicRotation(withAuto))

        val withHybrid = manualOnly + WidgetInstanceState(3, WidgetConfig(rotationMode = RotationMode.HYBRID))
        assertTrue(WidgetInteractionLogic.requiresPeriodicRotation(withHybrid))
    }

    @Test
    fun scriptModeHelpers_selectPrimaryAndOptionalTraditional() {
        val word = VocabWord(
            id = 1L,
            listId = "hsk3",
            simplified = "机场",
            traditional = "機場"
        )
        assertEquals("机场", WidgetInteractionLogic.primaryHanziText(word, ScriptMode.SIMPLIFIED))
        assertNull(WidgetInteractionLogic.secondaryTraditionalText(word, ScriptMode.SIMPLIFIED))

        assertEquals("機場", WidgetInteractionLogic.primaryHanziText(word, ScriptMode.TRADITIONAL))
        assertNull(WidgetInteractionLogic.secondaryTraditionalText(word, ScriptMode.TRADITIONAL))

        assertEquals("机场", WidgetInteractionLogic.primaryHanziText(word, ScriptMode.SIMPLIFIED_WITH_TRADITIONAL))
        assertEquals("機場", WidgetInteractionLogic.secondaryTraditionalText(word, ScriptMode.SIMPLIFIED_WITH_TRADITIONAL))

        val sameForms = word.copy(simplified = "你好", traditional = "你好")
        assertNull(WidgetInteractionLogic.secondaryTraditionalText(sameForms, ScriptMode.SIMPLIFIED_WITH_TRADITIONAL))
    }

    @Test
    fun hanziScaleBoost_appliesOnlyInHiddenModeStageZero() {
        assertEquals(
            1.0f,
            WidgetInteractionLogic.hanziScaleBoost(DisplayMode.FULL_CARD, 0, WidgetBreakpoint.EXPANDED_CARD),
            0.001f
        )
        assertEquals(
            1.18f,
            WidgetInteractionLogic.hanziScaleBoost(DisplayMode.HIDDEN_PROGRESSIVE, 0, WidgetBreakpoint.EXPANDED_CARD),
            0.001f
        )
        assertEquals(
            1.18f,
            WidgetInteractionLogic.hanziScaleBoost(DisplayMode.HIDDEN_ALL_AT_ONCE, 0, WidgetBreakpoint.SQUARE),
            0.001f
        )
        assertEquals(
            1.10f,
            WidgetInteractionLogic.hanziScaleBoost(DisplayMode.HIDDEN_PROGRESSIVE, 0, WidgetBreakpoint.COMPACT),
            0.001f
        )
        assertEquals(
            1.0f,
            WidgetInteractionLogic.hanziScaleBoost(DisplayMode.HIDDEN_PROGRESSIVE, 1, WidgetBreakpoint.EXPANDED_CARD),
            0.001f
        )
        assertEquals(
            1.0f,
            WidgetInteractionLogic.hanziScaleBoost(DisplayMode.HIDDEN_PROGRESSIVE, 2, WidgetBreakpoint.SQUARE),
            0.001f
        )
    }

    @Test
    fun resolveSingleRowActionSpacers_coversAllVisibilityCombinations() {
        assertEquals(true to true, WidgetInteractionLogic.resolveSingleRowActionSpacers(true, true, true))
        assertEquals(true to false, WidgetInteractionLogic.resolveSingleRowActionSpacers(true, true, false))
        assertEquals(true to false, WidgetInteractionLogic.resolveSingleRowActionSpacers(true, false, true))
        assertEquals(false to false, WidgetInteractionLogic.resolveSingleRowActionSpacers(true, false, false))
        assertEquals(false to true, WidgetInteractionLogic.resolveSingleRowActionSpacers(false, true, true))
        assertEquals(false to false, WidgetInteractionLogic.resolveSingleRowActionSpacers(false, true, false))
        assertEquals(false to false, WidgetInteractionLogic.resolveSingleRowActionSpacers(false, false, true))
        assertEquals(false to false, WidgetInteractionLogic.resolveSingleRowActionSpacers(false, false, false))
    }
}
