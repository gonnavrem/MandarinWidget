package io.github.gonnavrem.mandarinwidget.domain.srs

import io.github.gonnavrem.mandarinwidget.domain.model.SrsPreset
import io.github.gonnavrem.mandarinwidget.domain.model.WordProgress

object SrsEngine {

    const val HOUR_MILLIS: Long = 60L * 60L * 1000L
    const val DAY_MILLIS: Long = 24L * HOUR_MILLIS

    private val STANDARD_INTERVALS: List<Long> = listOf(
        1L * DAY_MILLIS,
        3L * DAY_MILLIS,
        7L * DAY_MILLIS,
        21L * DAY_MILLIS,
        60L * DAY_MILLIS
    )

    private val RELAXED_INTERVALS: List<Long> = listOf(
        2L * DAY_MILLIS,
        5L * DAY_MILLIS,
        14L * DAY_MILLIS,
        30L * DAY_MILLIS
    )

    private val INTENSIVE_INTERVALS: List<Long> = listOf(
        12L * HOUR_MILLIS,
        1L * DAY_MILLIS,
        3L * DAY_MILLIS,
        7L * DAY_MILLIS,
        14L * DAY_MILLIS,
        30L * DAY_MILLIS
    )

    fun intervalsMillis(preset: SrsPreset): List<Long> = when (preset) {
        SrsPreset.STANDARD -> STANDARD_INTERVALS
        SrsPreset.RELAXED -> RELAXED_INTERVALS
        SrsPreset.INTENSIVE -> INTENSIVE_INTERVALS
    }

    /**
     * Returns the cooldown duration for the next "I know this" action given [currentStreak],
     * or null if the next mark transitions the word to mastered.
     */
    fun nextCooldownDurationMillis(currentStreak: Int, preset: SrsPreset): Long? {
        val schedule = intervalsMillis(preset)
        return schedule.getOrNull(currentStreak.coerceAtLeast(0))
    }

    /**
     * Advances a word's SRS progress when the user taps "I know this".
     */
    fun markKnown(
        current: WordProgress?,
        simplified: String,
        preset: SrsPreset,
        nowMillis: Long
    ): WordProgress {
        val base = current ?: WordProgress(simplified = simplified)
        val schedule = intervalsMillis(preset)
        val nextStreak = base.knownStreak + 1
        val stageIndex = nextStreak - 1

        return if (stageIndex >= schedule.size) {
            base.copy(
                knownStreak = nextStreak,
                cooldownUntil = 0L,
                isMastered = true,
                lastSeenAt = nowMillis
            )
        } else {
            base.copy(
                knownStreak = nextStreak,
                cooldownUntil = nowMillis + schedule[stageIndex],
                isMastered = false,
                lastSeenAt = nowMillis
            )
        }
    }

    /**
     * Resets SRS streak, cooldown, and mastery while preserving favorite and exposure counters.
     */
    fun resetProgress(current: WordProgress): WordProgress = current.copy(
        knownStreak = 0,
        cooldownUntil = 0L,
        isMastered = false
    )

    /**
     * True while the word is actively cooling down (not yet mastered and before cooldownUntil).
     * At exact boundary [nowMillis] == [WordProgress.cooldownUntil], cooldown has expired.
     */
    fun isOnCooldown(progress: WordProgress?, nowMillis: Long): Boolean {
        if (progress == null || progress.isMastered) return false
        return nowMillis < progress.cooldownUntil
    }

    /**
     * True if the word is eligible for SRS-filtered rotation at [nowMillis].
     */
    fun isEligible(progress: WordProgress?, nowMillis: Long): Boolean {
        if (progress == null) return true
        return !progress.isMastered && nowMillis >= progress.cooldownUntil
    }
}
