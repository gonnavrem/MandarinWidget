package io.github.gonnavrem.mandarinwidget.ui.onboarding

import io.github.gonnavrem.mandarinwidget.domain.model.BuiltinListIds
import io.github.gonnavrem.mandarinwidget.domain.model.SelectedListScope
import org.junit.Assert.assertEquals
import org.junit.Test

class OnboardingLogicTest {

    @Test
    fun buildQuickStartSources_mapsAllOptionsCorrectly() {
        assertEquals(
            mapOf(BuiltinListIds.HSK3 to SelectedListScope(includeAll = false, levels = setOf("HSK 1"))),
            OnboardingLogic.buildQuickStartSources(QuickStartOption.HSK3_LEVEL_1)
        )
        assertEquals(
            mapOf(BuiltinListIds.HSK3 to SelectedListScope(includeAll = false, levels = setOf("HSK 1", "HSK 2"))),
            OnboardingLogic.buildQuickStartSources(QuickStartOption.HSK3_LEVELS_1_2)
        )
        assertEquals(
            mapOf(BuiltinListIds.HSK2 to SelectedListScope(includeAll = false, levels = setOf("HSK 1"))),
            OnboardingLogic.buildQuickStartSources(QuickStartOption.HSK2_LEVEL_1)
        )
        assertEquals(
            mapOf(BuiltinListIds.HSK3 to SelectedListScope(includeAll = false, levels = setOf("HSK 1"))),
            OnboardingLogic.buildQuickStartSources(QuickStartOption.CUSTOMIZE)
        )
    }
}
