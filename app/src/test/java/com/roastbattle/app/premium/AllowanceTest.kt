package com.roastbattle.app.premium

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AllowanceTest {
    @Test
    fun fiveFreeThenAdsThenStop() {
        var s = AllowanceState(day = 10, used = 0, bonus = 0, adsWatched = 0)
        repeat(AllowanceState.FREE_PER_DAY) { s = s.consume()!! }
        assertEquals(0, s.left)
        assertNull(s.consume())
        repeat(AllowanceState.MAX_ADS_PER_DAY) {
            assertTrue(s.canWatchAd)
            s = s.rewarded()
            repeat(AllowanceState.AD_BONUS) { s = s.consume()!! }
        }
        assertFalse(s.canWatchAd)
        assertNull(s.consume())
    }

    @Test
    fun newDayResets() {
        val s = AllowanceState(day = 10, used = 5, bonus = 5, adsWatched = 1)
        assertEquals(s, s.on(10))
        assertEquals(AllowanceState(11, 0, 0, 0), s.on(11))
        assertEquals(AllowanceState.FREE_PER_DAY, s.on(11).left)
    }
}
