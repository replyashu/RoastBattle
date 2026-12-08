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
    fun equalTotalsGoToTheBestLineThenWit() {
        val same = """{"wit":5,"burn":5,"originality":5,"comeback":5,"comment":""}"""
        val v = VerdictParser.parse(json(a = same, b = same, bestBy = "B"))!!
        assertEquals(Side.B, v.winner)
        assertTrue(v.tieBreak)
        // No best line and equal wit: a real tie.
        assertEquals(null, VerdictParser.parse(json(a = same, b = same, bestBy = "NONE", best = ""))!!.winner)
    }

    @Test
    fun crowdBonusAndFavourHelpTheHumanVsRoastbot() {
        // A 26 vs B 18: a +6 bonus isn't enough, +10 is.
        assertEquals(Side.A, VerdictParser.parse(json(), crowdBonus = 6, favour = Side.B)!!.winner)
        val v = VerdictParser.parse(json(), crowdBonus = 10, favour = Side.B)!!
        assertEquals(Side.B, v.winner)
        assertEquals(10, v.crowdBonus)
        assertEquals(28, v.total(Side.B))
        // A dead heat after the bonus goes to the favoured human.
        assertEquals(Side.B, VerdictParser.parse(json(), crowdBonus = 8, favour = Side.B)!!.winner)
        // No bonus for a fouled human.
        assertEquals(0, VerdictParser.parse(json(foul = "B"), crowdBonus = 10, favour = Side.B)!!.crowdBonus)
    }

    @Test
    fun readsTitlesAndReactionsButNotForFouls() {
        val raw = """{"a":{"wit":8,"burn":7,"originality":6,"comeback":5,"comment":"","title":"Pun Master"},
            "b":{"wit":4,"burn":5,"originality":3,"comeback":6,"comment":"","title":"Mild Salsa"},
            "foul":"B","best_line":"","best_line_by":"NONE","speech":"",
            "reactions":[{"player":"A","round":1,"reaction":"🔥 Burnt!"},{"player":"B","round":1,"reaction":"😴 Mild"},{"player":"A","round":"2","reaction":"🎯 Bullseye"}]}"""
        val v = VerdictParser.parse(raw)!!
        assertEquals("Pun Master", v.titleA)
        assertEquals("", v.titleB)
        assertEquals("🔥 Burnt!", v.reaction(Side.A, 1))
        assertEquals("🎯 Bullseye", v.reaction(Side.A, 2))
        assertEquals(null, v.reaction(Side.B, 1))
    }

    @Test
    fun parsesIdeas() {
        assertEquals(listOf("one", "two", "three"), VerdictParser.parseIdeas("""{"ideas":["one"," two ","three","four"]}"""))
        assertEquals(null, VerdictParser.parseIdeas("""{"ideas":[]}"""))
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
