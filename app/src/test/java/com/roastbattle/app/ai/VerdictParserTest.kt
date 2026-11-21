package com.roastbattle.app.ai

import com.roastbattle.app.battle.Foul
import com.roastbattle.app.battle.Scores
import com.roastbattle.app.battle.Side
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VerdictParserTest {
    private fun json(
        a: String = """{"wit":8,"burn":7,"originality":6,"comeback":5,"comment":"Sharp!"}""",
        b: String = """{"wit":4,"burn":5,"originality":3,"comeback":6,"comment":"Try harder"}""",
        foul: String = "NONE",
        bestBy: String = "A",
        best: String = "Your Wi-Fi has more connections than you",
    ) = """{"a":$a,"b":$b,"foul":"$foul","foul_reason":"Body shaming","best_line":"$best","best_line_by":"$bestBy","speech":"Rahul wins this one!"}"""

    @Test
    fun parsesAndPicksWinnerByTotals() {
        val v = VerdictParser.parse(json())!!
        assertEquals(26, v.a.scores.total)
        assertEquals(18, v.b.scores.total)
        assertEquals(Side.A, v.winner)
        assertEquals("Sharp!", v.a.comment)
        assertEquals(Side.A, v.bestLineBy)
        assertEquals(Foul.NONE, v.foul)
        assertEquals("", v.foulReason) // no foul, no reason shown
    }

    @Test
    fun winnerAlwaysMatchesScoresNotTheModel() {
        // Even if a model said otherwise, the bars on screen decide.
        val v = VerdictParser.parse(json(a = """{"wit":1,"burn":1,"originality":1,"comeback":1,"comment":""}"""))!!
        assertEquals(Side.B, v.winner)
    }

    @Test
    fun equalTotalsIsATie() {
        val same = """{"wit":5,"burn":5,"originality":5,"comeback":5,"comment":""}"""
        assertEquals(null, VerdictParser.parse(json(a = same, b = same))!!.winner)
    }

    @Test
    fun clampsScores() {
        val v = VerdictParser.parse(json(a = """{"wit":15,"burn":-3,"originality":"7","comeback":6.6,"comment":""}"""))!!
        assertEquals(Scores(10, 0, 7, 7), v.a.scores)
    }

    @Test
    fun foulZeroesThatPlayerAndHidesTheirBestLine() {
        val v = VerdictParser.parse(json(foul = "A", bestBy = "A"))!!
        assertEquals(Scores.ZERO, v.a.scores)
        assertEquals(Side.B, v.winner)
        assertEquals("", v.bestLine)
        assertEquals(null, v.bestLineBy)
        assertEquals("Body shaming", v.foulReason)
    }

    @Test
    fun foulBeatsHigherScores() {
        // B scored lower but A fouled: B wins.
        assertEquals(Side.B, VerdictParser.parse(json(foul = "a"))!!.winner)
    }

    @Test
    fun bothFoulNoWinner() {
        val v = VerdictParser.parse(json(foul = "BOTH"))!!
        assertEquals(null, v.winner)
        assertEquals(0, v.a.scores.total + v.b.scores.total)
    }

    @Test
    fun toleratesCodeFencesAndMissingFields() {
        val raw = "```json\n" + """{"a":{"wit":3},"b":{}}""" + "\n```"
        val v = VerdictParser.parse(raw)
        assertNotNull(v)
        assertEquals(3, v!!.a.scores.total)
        assertEquals(Foul.NONE, v.foul)
        assertEquals("", v.speech)
    }

    @Test
    fun rejectsGarbage() {
        assertEquals(null, VerdictParser.parse("The judge is thinking"))
        assertEquals(null, VerdictParser.parse("""{"a":{"wit":3}}""")) // no b
        assertEquals(null, VerdictParser.parse(""))
    }

    @Test
    fun transcript() {
        assertEquals("tera WiFi bhi tujhse fast hai", VerdictParser.parseTranscript("""{"transcript":" tera WiFi bhi tujhse fast hai ","heard_speech":true}"""))
        assertEquals(null, VerdictParser.parseTranscript("""{"transcript":"","heard_speech":true}"""))
        assertEquals(null, VerdictParser.parseTranscript("""{"transcript":"[noise]","heard_speech":false}"""))
        assertEquals(null, VerdictParser.parseTranscript("nope"))
    }

    @Test
    fun aiRoast() {
        assertEquals("Bold of you to show up.", VerdictParser.parseRoast("""{"roast":"Bold of you to show up."}"""))
        assertEquals(null, VerdictParser.parseRoast("""{"roast":"  "}"""))
        assertTrue(VerdictParser.stripFences("```\n{}\n```") == "{}")
    }

    @Test
    fun groupVerdict() {
        val raw = """```json
            {"players":[
              {"player":"P2","wit":9,"burn":8,"originality":7,"comeback":6,"comment":"Top"},
              {"player":"P1","wit":12,"burn":5,"originality":5,"comeback":"4","comment":"Ok"},
              {"player":"p3","wit":7,"burn":7,"originality":7,"comeback":7,"comment":"Fouled"},
              {"player":"P9","wit":10,"burn":10,"originality":10,"comeback":10,"comment":"ghost"}
            ],
            "fouls":["P3"],"foul_reason":"body shaming","best_line":"x","best_line_by":"P3","speech":"P2 wins"}
            ```"""
        val v = VerdictParser.parseGroup(raw, 4)!!
        assertEquals(4, v.results.size)
        assertEquals(24, v.results[0].scores.total) // wit clamped to 10, "4" read as a number
        assertEquals(30, v.results[1].scores.total)
        assertEquals(0, v.results[2].scores.total) // fouled
        assertEquals(0, v.results[3].scores.total) // missing player scores 0
        assertEquals(setOf(2), v.fouls)
        assertEquals("", v.bestLine) // best line by a fouled player is dropped
        assertEquals(null, v.bestLineBy)
        assertEquals(listOf(1), v.winners)
        assertEquals(null, VerdictParser.parseGroup("not json", 3))
        assertEquals(null, VerdictParser.parseGroup("""{"players":[]}""", 3))
    }
}
