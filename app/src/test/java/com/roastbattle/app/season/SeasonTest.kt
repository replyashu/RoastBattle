package com.roastbattle.app.season

import com.roastbattle.app.ai.Prompts
import com.roastbattle.app.i18n.BattleLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SeasonTest {
    private fun at(m: Int, d: Int) = Season.at(LocalDate.of(2026, m, d))

    @Test
    fun windows() {
        assertEquals(null, at(12, 14))
        assertEquals(Season.CHRISTMAS, at(12, 15))
        assertEquals(Season.CHRISTMAS, at(12, 26))
        assertEquals(Season.NEW_YEAR, at(12, 27))
        assertEquals(Season.NEW_YEAR, at(1, 2))
        assertEquals(null, at(1, 3))
    }

    @Test
    fun promptsOnlyGetFestiveInSeason() {
        val lang = BattleLanguage.entries.first()
        assertFalse(Prompts.judgeSystem(lang).contains("Christmas"))
        assertTrue(Prompts.judgeSystem(lang, season = Season.CHRISTMAS).contains("Christmas"))
        assertTrue(Prompts.roasterSystem(lang, season = Season.NEW_YEAR).contains("New Year"))
        assertTrue(Prompts.groupJudgeSystem(lang, Season.NEW_YEAR).contains("New Year"))
    }
}
