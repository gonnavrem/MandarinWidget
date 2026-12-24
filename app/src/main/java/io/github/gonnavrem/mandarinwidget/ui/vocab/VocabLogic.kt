package io.github.gonnavrem.mandarinwidget.ui.vocab

import io.github.gonnavrem.mandarinwidget.domain.model.VocabWord
import io.github.gonnavrem.mandarinwidget.domain.model.WordProgress
import io.github.gonnavrem.mandarinwidget.domain.srs.SrsEngine

enum class VocabStatusFilter {
    ALL,
    ON_COOLDOWN,
    MASTERED,
    FAVORITES
}

data class ListProgressSummary(
    val totalWords: Int,
    val masteredCount: Int,
    val onCooldownCount: Int,
    val favoriteCount: Int
) {
    val progressFraction: Float
        get() = if (totalWords <= 0) 0f else (masteredCount.toFloat() / totalWords.toFloat()).coerceIn(0f, 1f)
}

enum class CooldownUnit {
    DAYS,
    HOURS,
    MINUTES
}

data class RemainingCooldown(
    val amount: Long,
    val unit: CooldownUnit
)

object VocabLogic {

    fun filterWords(
        words: List<VocabWord>,
        progressBySimplified: Map<String, WordProgress>,
        filter: VocabStatusFilter,
        nowMillis: Long
    ): List<VocabWord> {
        if (filter == VocabStatusFilter.ALL) return words
        return words.filter { word ->
            val progress = progressBySimplified[word.simplified]
            when (filter) {
                VocabStatusFilter.ALL -> true
                VocabStatusFilter.ON_COOLDOWN -> SrsEngine.isOnCooldown(progress, nowMillis)
                VocabStatusFilter.MASTERED -> progress?.isMastered == true
                VocabStatusFilter.FAVORITES -> progress?.isFavorite == true
            }
        }
    }

    fun computeListProgress(
        words: List<VocabWord>,
        progressBySimplified: Map<String, WordProgress>,
        nowMillis: Long
    ): ListProgressSummary {
        if (words.isEmpty()) {
            return ListProgressSummary(
                totalWords = 0,
                masteredCount = 0,
                onCooldownCount = 0,
                favoriteCount = 0
            )
        }
        val uniqueSimplified = LinkedHashSet<String>(words.size)
        for (word in words) {
            uniqueSimplified.add(word.simplified)
        }
        var mastered = 0
        var onCooldown = 0
        var favorites = 0
        for (simplified in uniqueSimplified) {
            val p = progressBySimplified[simplified]
            if (p != null) {
                if (p.isMastered) mastered++
                else if (SrsEngine.isOnCooldown(p, nowMillis)) onCooldown++
                if (p.isFavorite) favorites++
            }
        }
        return ListProgressSummary(
            totalWords = uniqueSimplified.size,
            masteredCount = mastered,
            onCooldownCount = onCooldown,
            favoriteCount = favorites
        )
    }

    fun computeRemainingCooldown(cooldownUntil: Long, nowMillis: Long): RemainingCooldown? {
        val remainingMs = cooldownUntil - nowMillis
        if (remainingMs <= 0L) return null
        val minuteMs = 60_000L
        return when {
            remainingMs >= SrsEngine.DAY_MILLIS -> {
                val days = (remainingMs + SrsEngine.DAY_MILLIS - 1L) / SrsEngine.DAY_MILLIS
                RemainingCooldown(days.coerceAtLeast(1L), CooldownUnit.DAYS)
            }
            remainingMs >= SrsEngine.HOUR_MILLIS -> {
                val hours = (remainingMs + SrsEngine.HOUR_MILLIS - 1L) / SrsEngine.HOUR_MILLIS
                RemainingCooldown(hours.coerceAtLeast(1L), CooldownUnit.HOURS)
            }
            else -> {
                val minutes = (remainingMs + minuteMs - 1L) / minuteMs
                RemainingCooldown(minutes.coerceAtLeast(1L), CooldownUnit.MINUTES)
            }
        }
    }
}
