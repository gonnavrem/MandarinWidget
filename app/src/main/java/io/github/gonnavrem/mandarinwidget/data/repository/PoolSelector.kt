package io.github.gonnavrem.mandarinwidget.data.repository

import io.github.gonnavrem.mandarinwidget.domain.model.SelectedListScope
import io.github.gonnavrem.mandarinwidget.domain.model.VocabWord
import io.github.gonnavrem.mandarinwidget.domain.model.WordProgress
import io.github.gonnavrem.mandarinwidget.domain.srs.SrsEngine
import kotlin.random.Random

data class PoolStats(
    val totalUniqueWords: Int,
    val availableTodayWords: Int
)

/**
 * Describes the level structure of a single vocabulary list.
 *
 * - Flat list: all entries have `level == ""` -> [isFlat] is true and [selectableLevels] is empty
 *   (no synthetic sub-levels are ever invented).
 * - Leveled list: all entries have non-empty levels -> [isFlat] is false, [hasUnleveled] is false,
 *   [selectableLevels] == [namedLevels].
 * - Mixed list: contains both non-empty levels and `""` entries -> [isFlat] is false,
 *   [hasUnleveled] is true, [selectableLevels] == [namedLevels] + `""`.
 */
data class ListStructure(
    val isFlat: Boolean,
    val namedLevels: List<String>,
    val hasUnleveled: Boolean,
    val levelCounts: Map<String, Int>,
    val totalCount: Int
) {
    val isMixed: Boolean
        get() = namedLevels.isNotEmpty() && hasUnleveled

    val selectableLevels: List<String>
        get() = when {
            isFlat -> emptyList()
            hasUnleveled -> namedLevels + ""
            else -> namedLevels
        }
}

object PoolSelector {

    const val RECENT_WINDOW_SIZE = 25

    private val LEVEL_NUMBER_REGEX = Regex("(\\d+)")

    fun analyzeListStructure(words: List<VocabWord>): ListStructure {
        if (words.isEmpty()) {
            return ListStructure(
                isFlat = true,
                namedLevels = emptyList(),
                hasUnleveled = false,
                levelCounts = emptyMap(),
                totalCount = 0
            )
        }
        val counts = LinkedHashMap<String, Int>()
        for (word in words) {
            counts[word.level] = (counts[word.level] ?: 0) + 1
        }
        return analyzeLevelCounts(counts)
    }

    fun analyzeLevelCounts(countsByLevel: Map<String, Int>): ListStructure {
        val nonZero = countsByLevel.filterValues { it > 0 }
        val total = nonZero.values.sum()
        if (total == 0) {
            return ListStructure(
                isFlat = true,
                namedLevels = emptyList(),
                hasUnleveled = false,
                levelCounts = emptyMap(),
                totalCount = 0
            )
        }

        val named = nonZero.keys
            .filter { it.isNotEmpty() }
            .sortedWith(::compareLevels)
        val hasUnleveled = (nonZero[""] ?: 0) > 0
        val isFlat = named.isEmpty()

        val orderedCounts = LinkedHashMap<String, Int>()
        for (level in named) {
            orderedCounts[level] = nonZero.getValue(level)
        }
        if (hasUnleveled) {
            orderedCounts[""] = nonZero.getValue("")
        }

        return ListStructure(
            isFlat = isFlat,
            namedLevels = named,
            hasUnleveled = hasUnleveled,
            levelCounts = orderedCounts,
            totalCount = total
        )
    }

    fun matchesScope(word: VocabWord, scope: SelectedListScope): Boolean {
        return if (scope.includeAll) {
            true
        } else {
            word.level in scope.levels
        }
    }

    /**
     * Filters [words] by [selectedSources] and deduplicates across lists by [VocabWord.simplified],
     * preserving the first encountered entry in input order.
     */
    fun buildDeduplicatedPool(
        words: List<VocabWord>,
        selectedSources: Map<String, SelectedListScope>
    ): List<VocabWord> {
        if (words.isEmpty() || selectedSources.isEmpty()) return emptyList()

        val seenSimplified = HashSet<String>()
        val result = ArrayList<VocabWord>()
        for (word in words) {
            val scope = selectedSources[word.listId] ?: continue
            if (!matchesScope(word, scope)) continue
            if (seenSimplified.add(word.simplified)) {
                result.add(word)
            }
        }
        return result
    }

    fun computePoolStats(
        deduplicatedPool: List<VocabWord>,
        progressBySimplified: Map<String, WordProgress>,
        respectCooldown: Boolean,
        nowMillis: Long
    ): PoolStats {
        if (deduplicatedPool.isEmpty()) {
            return PoolStats(totalUniqueWords = 0, availableTodayWords = 0)
        }
        val available = if (!respectCooldown) {
            deduplicatedPool.size
        } else {
            deduplicatedPool.count { word ->
                SrsEngine.isEligible(progressBySimplified[word.simplified], nowMillis)
            }
        }
        return PoolStats(
            totalUniqueWords = deduplicatedPool.size,
            availableTodayWords = available
        )
    }

    /**
     * Selects the next word to display from [deduplicatedPool].
     *
     * Rules:
     * 1. When [respectCooldown] is true, filters out words currently on SRS cooldown or mastered.
     * 2. Avoids words in the recent window (up to [RECENT_WINDOW_SIZE] most recent IDs) whenever
     *    alternatives exist; if every eligible word is in the recent window, picks the
     *    least-recently-shown eligible word to avoid immediate repeats.
     * 3. Graceful fallback: if 100% of pool words are on cooldown or mastered, returns the
     *    least-recently-shown word from [deduplicatedPool] (never returns null for a non-empty pool).
     */
    fun selectNextWord(
        deduplicatedPool: List<VocabWord>,
        progressBySimplified: Map<String, WordProgress>,
        respectCooldown: Boolean,
        recentWordIds: List<Long>,
        nowMillis: Long,
        random: Random = Random.Default
    ): VocabWord? {
        if (deduplicatedPool.isEmpty()) return null

        val eligible = if (respectCooldown) {
            deduplicatedPool.filter { word ->
                SrsEngine.isEligible(progressBySimplified[word.simplified], nowMillis)
            }
        } else {
            deduplicatedPool
        }

        val recentWindow = recentWordIds.takeLast(RECENT_WINDOW_SIZE)

        if (eligible.isNotEmpty()) {
            val recentSet = recentWindow.toHashSet()
            val fresh = eligible.filter { it.id !in recentSet }
            if (fresh.isNotEmpty()) {
                return fresh[random.nextInt(fresh.size)]
            }
            return eligible.minWith(
                compareBy<VocabWord>(
                    { recentWindow.lastIndexOf(it.id) },
                    { progressBySimplified[it.simplified]?.lastSeenAt ?: 0L },
                    { it.id }
                )
            )
        }

        // Graceful fallback when 100% of pool words are on cooldown or mastered:
        // return the least-recently-shown word across the pool.
        return deduplicatedPool.minWith(
            compareBy<VocabWord>(
                { progressBySimplified[it.simplified]?.lastSeenAt ?: 0L },
                { recentWindow.lastIndexOf(it.id) },
                { it.id }
            )
        )
    }

    /**
     * Appends [wordId] to the end of the recency window (moving it to newest if already present)
     * and trims the list to at most [maxSize] entries.
     */
    fun appendRecentWordId(
        recentWordIds: List<Long>,
        wordId: Long,
        maxSize: Int = RECENT_WINDOW_SIZE
    ): List<Long> {
        if (maxSize <= 0) return emptyList()
        val updated = ArrayList<Long>(recentWordIds.size + 1)
        for (id in recentWordIds) {
            if (id != wordId) {
                updated.add(id)
            }
        }
        updated.add(wordId)
        return if (updated.size > maxSize) {
            updated.subList(updated.size - maxSize, updated.size).toList()
        } else {
            updated
        }
    }

    fun compareLevels(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return 1
        if (b.isEmpty()) return -1

        val aNum = LEVEL_NUMBER_REGEX.find(a)?.groupValues?.get(1)?.toIntOrNull()
        val bNum = LEVEL_NUMBER_REGEX.find(b)?.groupValues?.get(1)?.toIntOrNull()
        val aPrefix = a.substringBefore(aNum?.toString() ?: a).trim()
        val bPrefix = b.substringBefore(bNum?.toString() ?: b).trim()

        if (aNum != null && bNum != null && aPrefix.equals(bPrefix, ignoreCase = true)) {
            val numCmp = aNum.compareTo(bNum)
            if (numCmp != 0) return numCmp
        }
        return a.compareTo(b, ignoreCase = true)
    }
}
