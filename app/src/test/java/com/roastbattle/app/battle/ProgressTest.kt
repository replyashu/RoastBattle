package com.roastbattle.app.battle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProgressTest {
    @Test
    fun ranksByWins() {
        assertEquals(Progress.Rank.ROOKIE, Progress.Rank.forWins(0))
        assertEquals(Progress.Rank.SPICY, Progress.Rank.forWins(3))
        assertEquals(Progress.Rank.SAVAGE, Progress.Rank.forWins(24))
        assertEquals(Progress.Rank.LEGEND, Progress.Rank.forWins(100))
        assertNull(Progress.Rank.LEGEND.next)
    }

    @Test
    fun dailyStreakContinuesOnlyOnConsecutiveDays() {
        assertEquals(4, Progress.nextStreak(lastDay = 9, today = 10, streak = 3))
        assertEquals(1, Progress.nextStreak(lastDay = 7, today = 10, streak = 3))
    }

    @Test
    fun oneTopicPerDayAndItRotates() {
        val d = java.time.LocalDate.of(2026, 12, 10)
        assertEquals(Progress.topicFor(d), Progress.topicFor(d))
        val twoWeeks = (0L until Progress.TOPICS.size.toLong()).map { Progress.topicFor(d.plusDays(it)) }.toSet()
        assertEquals(Progress.TOPICS.size, twoWeeks.size)
    }
}
