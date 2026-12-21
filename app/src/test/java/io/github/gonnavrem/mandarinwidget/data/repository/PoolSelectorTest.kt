package io.github.gonnavrem.mandarinwidget.data.repository

import io.github.gonnavrem.mandarinwidget.domain.model.BuiltinListIds
import io.github.gonnavrem.mandarinwidget.domain.model.SelectedListScope
import io.github.gonnavrem.mandarinwidget.domain.model.VocabWord
import io.github.gonnavrem.mandarinwidget.domain.model.WordProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class PoolSelectorTest {

    private fun word(
        id: Long,
        listId: String,
        level: String,
        simplified: String,
        pinyin: String = "pīnyīn",
        meaning: String = "meaning $id"
    ) = VocabWord(
        id = id,
        listId = listId,
        level = level,
        simplified = simplified,
        traditional = simplified,
        pinyin = pinyin,
        meanings = listOf(meaning),
        primaryMeaning = meaning
    )

    @Test
    fun partialLevelFilteringWithinLeveledListReturnsOnlySelectedLevels() {
        val words = listOf(
            word(1, BuiltinListIds.HSK3, "HSK 1", "你好"),
            word(2, BuiltinListIds.HSK3, "HSK 2", "学习"),
            word(3, BuiltinListIds.HSK3, "HSK 3", "环境"),
            word(4, BuiltinListIds.HSK3, "HSK 1", "谢谢")
        )
        val sources = mapOf(
            BuiltinListIds.HSK3 to SelectedListScope(
                includeAll = false,
                levels = setOf("HSK 1", "HSK 3")
            )
        )

        val pool = PoolSelector.buildDeduplicatedPool(words, sources)

        assertEquals(listOf("你好", "环境", "谢谢"), pool.map { it.simplified })
        val structure = PoolSelector.analyzeListStructure(words)
        assertFalse(structure.isFlat)
        assertFalse(structure.isMixed)
        assertEquals(listOf("HSK 1", "HSK 2", "HSK 3"), structure.selectableLevels)
    }

    @Test
    fun flatListEnabledWithIncludeAllReturnsAllEntriesAndZeroSyntheticSubLevels() {
        val flatWords = listOf(
            word(10, "custom_flat", "", "咖啡"),
            word(11, "custom_flat", "", "机场"),
            word(12, "custom_flat", "", "护照")
        )

        val structure = PoolSelector.analyzeListStructure(flatWords)
        assertTrue(structure.isFlat)
        assertFalse(structure.isMixed)
        assertTrue(structure.namedLevels.isEmpty())
        assertTrue(structure.selectableLevels.isEmpty())
        assertEquals(3, structure.totalCount)

        val pool = PoolSelector.buildDeduplicatedPool(
            words = flatWords,
            selectedSources = mapOf("custom_flat" to SelectedListScope(includeAll = true))
        )
        assertEquals(3, pool.size)
        assertEquals(listOf("咖啡", "机场", "护照"), pool.map { it.simplified })
    }

    @Test
    fun mixedListCleanlySeparatesNamedLevelsAndUnleveledEntries() {
        val mixedWords = listOf(
            word(20, "custom_mixed", "Travel", "机场"),
            word(21, "custom_mixed", "Food", "米饭"),
            word(22, "custom_mixed", "", "随手"),
            word(23, "custom_mixed", "Travel", "地铁")
        )

        val structure = PoolSelector.analyzeListStructure(mixedWords)
        assertFalse(structure.isFlat)
        assertTrue(structure.isMixed)
        assertTrue(structure.hasUnleveled)
        assertEquals(listOf("Food", "Travel"), structure.namedLevels)
        assertEquals(listOf("Food", "Travel", ""), structure.selectableLevels)
        assertEquals(mapOf("Food" to 1, "Travel" to 2, "" to 1), structure.levelCounts)

        // Selecting only unleveled ("") returns only the unleveled entry
        val unleveledOnly = PoolSelector.buildDeduplicatedPool(
            words = mixedWords,
            selectedSources = mapOf(
                "custom_mixed" to SelectedListScope(includeAll = false, levels = setOf(""))
            )
        )
        assertEquals(listOf("随手"), unleveledOnly.map { it.simplified })

        // Selecting only named level excludes unleveled entry
        val travelOnly = PoolSelector.buildDeduplicatedPool(
            words = mixedWords,
            selectedSources = mapOf(
                "custom_mixed" to SelectedListScope(includeAll = false, levels = setOf("Travel"))
            )
        )
        assertEquals(listOf("机场", "地铁"), travelOnly.map { it.simplified })
    }

    @Test
    fun crossListDeduplicationCountsOverlappingSimplifiedOnceInPoolAndStats() {
        val words = listOf(
            word(1, BuiltinListIds.HSK3, "HSK 1", "你好"),
            word(2, BuiltinListIds.HSK3, "HSK 1", "学习"),
            word(3, BuiltinListIds.HSK3, "HSK 1", "电脑"),
            // Overlapping words in HSK 2.0
            word(101, BuiltinListIds.HSK2, "HSK 1", "你好"),
            word(102, BuiltinListIds.HSK2, "HSK 1", "学习"),
            word(103, BuiltinListIds.HSK2, "HSK 1", "苹果")
        )
        val sources = mapOf(
            BuiltinListIds.HSK3 to SelectedListScope(includeAll = true),
            BuiltinListIds.HSK2 to SelectedListScope(includeAll = true)
        )

        val pool = PoolSelector.buildDeduplicatedPool(words, sources)
        assertEquals(4, pool.size)
        assertEquals(listOf("你好", "学习", "电脑", "苹果"), pool.map { it.simplified })
        // Preserves first encountered entry
        assertEquals(1L, pool.first { it.simplified == "你好" }.id)

        val now = 1_000_000L
        val progress = mapOf(
            "你好" to WordProgress(simplified = "你好", cooldownUntil = now + 10_000L)
        )
        val stats = PoolSelector.computePoolStats(
            deduplicatedPool = pool,
            progressBySimplified = progress,
            respectCooldown = true,
            nowMillis = now
        )
        assertEquals(PoolStats(totalUniqueWords = 4, availableTodayWords = 3), stats)
    }

    @Test
    fun cooldownAndMasteryExclusionWhenRespectCooldownTrueAndInclusionWhenFalse() {
        val now = 10_000_000L
        val pool = listOf(
            word(1, BuiltinListIds.HSK3, "HSK 1", "一"), // active cooldown
            word(2, BuiltinListIds.HSK3, "HSK 1", "二"), // mastered
            word(3, BuiltinListIds.HSK3, "HSK 1", "三"), // cooldown expired (eligible)
            word(4, BuiltinListIds.HSK3, "HSK 1", "四")  // never seen (eligible)
        )
        val progress = mapOf(
            "一" to WordProgress(simplified = "一", knownStreak = 1, cooldownUntil = now + 60_000L),
            "二" to WordProgress(simplified = "二", knownStreak = 6, isMastered = true),
            "三" to WordProgress(simplified = "三", knownStreak = 1, cooldownUntil = now)
        )

        val statsRespect = PoolSelector.computePoolStats(pool, progress, respectCooldown = true, nowMillis = now)
        assertEquals(PoolStats(totalUniqueWords = 4, availableTodayWords = 2), statsRespect)

        val statsIgnore = PoolSelector.computePoolStats(pool, progress, respectCooldown = false, nowMillis = now)
        assertEquals(PoolStats(totalUniqueWords = 4, availableTodayWords = 4), statsIgnore)

        // With respectCooldown = true, repeated selections must only pick from {"三", "四"}
        val rng = Random(42)
        repeat(20) {
            val picked = PoolSelector.selectNextWord(
                deduplicatedPool = pool,
                progressBySimplified = progress,
                respectCooldown = true,
                recentWordIds = emptyList(),
                nowMillis = now,
                random = rng
            )
            assertNotNull(picked)
            assertTrue("Expected eligible word, got ${picked!!.simplified}", picked.simplified in setOf("三", "四"))
        }

        // With respectCooldown = false, cooldown/mastered words are eligible too
        val pickedIgnoringCooldown = PoolSelector.selectNextWord(
            deduplicatedPool = pool,
            progressBySimplified = progress,
            respectCooldown = false,
            recentWordIds = listOf(3L, 4L),
            nowMillis = now,
            random = Random(7)
        )
        assertNotNull(pickedIgnoringCooldown)
        assertTrue(pickedIgnoringCooldown!!.simplified in setOf("一", "二"))
    }

    @Test
    fun recentWordWindowAvoidsImmediateRepeatsWhenAlternativesExist() {
        val pool = (1L..30L).map { id ->
            word(id, BuiltinListIds.HSK3, "HSK 1", "字$id")
        }
        val recent = (1L..25L).toList()

        val rng = Random(123)
        repeat(30) {
            val picked = PoolSelector.selectNextWord(
                deduplicatedPool = pool,
                progressBySimplified = emptyMap(),
                respectCooldown = true,
                recentWordIds = recent,
                nowMillis = 1_000L,
                random = rng
            )
            assertNotNull(picked)
            assertTrue("Picked recent word ${picked!!.id}", picked.id in 26L..30L)
        }

        // When all eligible words are already in the recent window, picks the least-recently-shown
        val smallPool = listOf(
            word(1, BuiltinListIds.HSK3, "HSK 1", "甲"),
            word(2, BuiltinListIds.HSK3, "HSK 1", "乙"),
            word(3, BuiltinListIds.HSK3, "HSK 1", "丙")
        )
        val pickedFromFullRecent = PoolSelector.selectNextWord(
            deduplicatedPool = smallPool,
            progressBySimplified = emptyMap(),
            respectCooldown = true,
            recentWordIds = listOf(2L, 3L, 1L), // 2 is oldest, 1 is most recent
            nowMillis = 1_000L,
            random = Random(1)
        )
        assertEquals(2L, pickedFromFullRecent?.id)
    }

    @Test
    fun appendRecentWordIdMaintainsUniqueOrderAndMaxSize() {
        var recent = emptyList<Long>()
        for (id in 1L..30L) {
            recent = PoolSelector.appendRecentWordId(recent, id)
        }
        assertEquals(PoolSelector.RECENT_WINDOW_SIZE, recent.size)
        assertEquals((6L..30L).toList(), recent)

        // Re-adding an existing ID moves it to the newest end without duplicating
        val moved = PoolSelector.appendRecentWordId(recent, 10L)
        assertEquals(PoolSelector.RECENT_WINDOW_SIZE, moved.size)
        assertEquals(10L, moved.last())
        assertEquals(1, moved.count { it == 10L })
    }

    @Test
    fun gracefulFallbackReturnsLeastRecentlyShownWordWhenAllWordsOnCooldownOrMastered() {
        val now = 50_000_000L
        val pool = listOf(
            word(1, BuiltinListIds.HSK3, "HSK 1", "早"),
            word(2, BuiltinListIds.HSK3, "HSK 1", "中"),
            word(3, BuiltinListIds.HSK3, "HSK 1", "晚")
        )
        val progress = mapOf(
            "早" to WordProgress(simplified = "早", cooldownUntil = now + 50_000L, lastSeenAt = 300L),
            "中" to WordProgress(simplified = "中", isMastered = true, lastSeenAt = 100L),
            "晚" to WordProgress(simplified = "晚", cooldownUntil = now + 80_000L, lastSeenAt = 200L)
        )

        val stats = PoolSelector.computePoolStats(pool, progress, respectCooldown = true, nowMillis = now)
        assertEquals(PoolStats(totalUniqueWords = 3, availableTodayWords = 0), stats)

        val fallback = PoolSelector.selectNextWord(
            deduplicatedPool = pool,
            progressBySimplified = progress,
            respectCooldown = true,
            recentWordIds = listOf(3L, 1L),
            nowMillis = now,
            random = Random(99)
        )
        assertNotNull(fallback)
        // "中" has the smallest lastSeenAt (100L)
        assertEquals("中", fallback!!.simplified)

        // Empty pool cleanly returns null
        assertNull(
            PoolSelector.selectNextWord(
                deduplicatedPool = emptyList(),
                progressBySimplified = progress,
                respectCooldown = true,
                recentWordIds = emptyList(),
                nowMillis = now
            )
        )
    }

    @Test
    fun levelSortingOrdersHskLevelsNaturally() {
        val counts = mapOf(
            "HSK 7-9" to 10,
            "HSK 2" to 20,
            "HSK 1" to 15,
            "HSK 6" to 12,
            "HSK 3" to 18,
            "HSK 5" to 14,
            "HSK 4" to 16
        )
        val structure = PoolSelector.analyzeLevelCounts(counts)
        assertEquals(
            listOf("HSK 1", "HSK 2", "HSK 3", "HSK 4", "HSK 5", "HSK 6", "HSK 7-9"),
            structure.selectableLevels
        )
    }
}
