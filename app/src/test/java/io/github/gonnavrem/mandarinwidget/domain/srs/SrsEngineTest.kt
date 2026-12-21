package io.github.gonnavrem.mandarinwidget.domain.srs

import io.github.gonnavrem.mandarinwidget.domain.model.SrsPreset
import io.github.gonnavrem.mandarinwidget.domain.model.WordProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SrsEngineTest {

    private val baseTime = 1_700_000_000_000L

    @Test
    fun standardPreset_followsExactScheduleToMastery() {
        val expectedDays = listOf(1L, 3L, 7L, 21L, 60L)
        var progress: WordProgress? = null
        var now = baseTime

        for ((index, days) in expectedDays.withIndex()) {
            assertEquals(
                days * SrsEngine.DAY_MILLIS,
                SrsEngine.nextCooldownDurationMillis(index, SrsPreset.STANDARD)
            )
            progress = SrsEngine.markKnown(progress, "你好", SrsPreset.STANDARD, now)
            assertEquals(index + 1, progress.knownStreak)
            assertEquals(now + days * SrsEngine.DAY_MILLIS, progress.cooldownUntil)
            assertFalse(progress.isMastered)
            now = progress.cooldownUntil
        }

        // Next mark transitions to mastered
        assertNull(SrsEngine.nextCooldownDurationMillis(expectedDays.size, SrsPreset.STANDARD))
        val mastered = SrsEngine.markKnown(progress, "你好", SrsPreset.STANDARD, now)
        assertEquals(expectedDays.size + 1, mastered.knownStreak)
        assertTrue(mastered.isMastered)
        assertFalse(SrsEngine.isEligible(mastered, now + 365L * SrsEngine.DAY_MILLIS))
    }

    @Test
    fun relaxedPreset_followsExactScheduleToMastery() {
        val expectedDays = listOf(2L, 5L, 14L, 30L)
        var progress: WordProgress? = null
        var now = baseTime

        for ((index, days) in expectedDays.withIndex()) {
            progress = SrsEngine.markKnown(progress, "谢谢", SrsPreset.RELAXED, now)
            assertEquals(index + 1, progress.knownStreak)
            assertEquals(now + days * SrsEngine.DAY_MILLIS, progress.cooldownUntil)
            assertFalse(progress.isMastered)
            now = progress.cooldownUntil
        }

        val mastered = SrsEngine.markKnown(progress, "谢谢", SrsPreset.RELAXED, now)
        assertEquals(expectedDays.size + 1, mastered.knownStreak)
        assertTrue(mastered.isMastered)
    }

    @Test
    fun intensivePreset_followsExactScheduleToMastery() {
        val expectedMillis = listOf(
            12L * SrsEngine.HOUR_MILLIS,
            1L * SrsEngine.DAY_MILLIS,
            3L * SrsEngine.DAY_MILLIS,
            7L * SrsEngine.DAY_MILLIS,
            14L * SrsEngine.DAY_MILLIS,
            30L * SrsEngine.DAY_MILLIS
        )
        var progress: WordProgress? = null
        var now = baseTime

        for ((index, duration) in expectedMillis.withIndex()) {
            progress = SrsEngine.markKnown(progress, "学习", SrsPreset.INTENSIVE, now)
            assertEquals(index + 1, progress.knownStreak)
            assertEquals(now + duration, progress.cooldownUntil)
            assertFalse(progress.isMastered)
            now = progress.cooldownUntil
        }

        val mastered = SrsEngine.markKnown(progress, "学习", SrsPreset.INTENSIVE, now)
        assertEquals(expectedMillis.size + 1, mastered.knownStreak)
        assertTrue(mastered.isMastered)
    }

    @Test
    fun cooldownBoundaryChecks_handleActiveExpiredAndUnseenStates() {
        // Unseen word is eligible and not on cooldown
        assertFalse(SrsEngine.isOnCooldown(null, baseTime))
        assertTrue(SrsEngine.isEligible(null, baseTime))

        val cooled = SrsEngine.markKnown(null, "朋友", SrsPreset.STANDARD, baseTime)
        val deadline = baseTime + SrsEngine.DAY_MILLIS

        // 1ms before deadline: still on cooldown, not eligible
        assertTrue(SrsEngine.isOnCooldown(cooled, deadline - 1L))
        assertFalse(SrsEngine.isEligible(cooled, deadline - 1L))

        // Exact deadline boundary: cooldown expired, eligible again
        assertFalse(SrsEngine.isOnCooldown(cooled, deadline))
        assertTrue(SrsEngine.isEligible(cooled, deadline))

        // Past deadline: expired, eligible
        assertFalse(SrsEngine.isOnCooldown(cooled, deadline + 1000L))
        assertTrue(SrsEngine.isEligible(cooled, deadline + 1000L))
    }

    @Test
    fun resetProgress_clearsSrsFieldsAndPreservesFavoriteAndCounters() {
        val initial = WordProgress(
            simplified = "机场",
            knownStreak = 5,
            cooldownUntil = baseTime + 60L * SrsEngine.DAY_MILLIS,
            isMastered = true,
            isFavorite = true,
            lastSeenAt = baseTime,
            timesShown = 14
        )
        val reset = SrsEngine.resetProgress(initial)
        assertEquals("机场", reset.simplified)
        assertEquals(0, reset.knownStreak)
        assertEquals(0L, reset.cooldownUntil)
        assertFalse(reset.isMastered)
        assertTrue(reset.isFavorite)
        assertEquals(baseTime, reset.lastSeenAt)
        assertEquals(14, reset.timesShown)
        assertTrue(SrsEngine.isEligible(reset, baseTime))
    }
}
