package io.github.gonnavrem.mandarinwidget.ui.vocab

import io.github.gonnavrem.mandarinwidget.domain.model.VocabWord
import io.github.gonnavrem.mandarinwidget.domain.model.WordProgress
import io.github.gonnavrem.mandarinwidget.domain.srs.SrsEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VocabLogicTest {

    private val now = 1_700_000_000_000L

    private val words = listOf(
        VocabWord(id = 1, listId = "hsk3", level = "HSK 1", simplified = "你好", pinyin = "nǐ hǎo", primaryMeaning = "hello"),
        VocabWord(id = 2, listId = "hsk3", level = "HSK 1", simplified = "谢谢", pinyin = "xièxie", primaryMeaning = "thanks"),
        VocabWord(id = 3, listId = "hsk3", level = "HSK 1", simplified = "机场", pinyin = "jīchǎng", primaryMeaning = "airport"),
        VocabWord(id = 4, listId = "hsk3", level = "HSK 1", simplified = "护照", pinyin = "hùzhào", primaryMeaning = "passport")
    )

    private val progressMap = mapOf(
        "你好" to WordProgress(simplified = "你好", knownStreak = 5, isMastered = true, isFavorite = true),
        "谢谢" to WordProgress(simplified = "谢谢", knownStreak = 2, cooldownUntil = now + 2 * SrsEngine.DAY_MILLIS, isFavorite = false),
        "机场" to WordProgress(simplified = "机场", knownStreak = 1, cooldownUntil = now - 1_000L, isFavorite = true)
    )

    @Test
    fun filterWords_allAndStatusFilters() {
        assertEquals(4, VocabLogic.filterWords(words, progressMap, VocabStatusFilter.ALL, now).size)

        val mastered = VocabLogic.filterWords(words, progressMap, VocabStatusFilter.MASTERED, now)
        assertEquals(listOf("你好"), mastered.map { it.simplified })

        val cooldown = VocabLogic.filterWords(words, progressMap, VocabStatusFilter.ON_COOLDOWN, now)
        assertEquals(listOf("谢谢"), cooldown.map { it.simplified })

        val favorites = VocabLogic.filterWords(words, progressMap, VocabStatusFilter.FAVORITES, now)
        assertEquals(listOf("你好", "机场"), favorites.map { it.simplified })
    }

    @Test
    fun computeListProgress_countsMasteredCooldownFavoritesAndDeduplicates() {
        val withDuplicate = words + words.first().copy(id = 99)
        val summary = VocabLogic.computeListProgress(withDuplicate, progressMap, now)
        assertEquals(4, summary.totalWords)
        assertEquals(1, summary.masteredCount)
        assertEquals(1, summary.onCooldownCount)
        assertEquals(2, summary.favoriteCount)
        assertEquals(0.25f, summary.progressFraction, 0.0001f)
    }

    @Test
    fun computeRemainingCooldown_formatsDaysHoursMinutesAndExpired() {
        assertNull(VocabLogic.computeRemainingCooldown(now, now))
        assertNull(VocabLogic.computeRemainingCooldown(now - 5_000L, now))

        assertEquals(
            RemainingCooldown(2L, CooldownUnit.DAYS),
            VocabLogic.computeRemainingCooldown(now + 2L * SrsEngine.DAY_MILLIS, now)
        )
        assertEquals(
            RemainingCooldown(5L, CooldownUnit.HOURS),
            VocabLogic.computeRemainingCooldown(now + 5L * SrsEngine.HOUR_MILLIS, now)
        )
        assertEquals(
            RemainingCooldown(30L, CooldownUnit.MINUTES),
            VocabLogic.computeRemainingCooldown(now + 30L * 60_000L, now)
        )
    }
}
