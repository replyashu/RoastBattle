package com.roastbattle.app.battle

import com.roastbattle.app.i18n.BattleLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GroupTest {
    @Test
    fun roundRobinRotatesTargetsAndNobodyRoastsThemselves() {
        for (n in GroupBattle.MIN_PLAYERS..GroupBattle.MAX_PLAYERS) {
            val rounds = RoundRobin.maxRounds(n)
            assertEquals(2, rounds)
            val turns = RoundRobin.turns(n, rounds)
            assertEquals(n * rounds, turns.size)
            for (p in 0 until n) {
                val targets = (1..rounds).map { RoundRobin.target(p, it, n) }
                assertTrue(targets.none { it == p })
                assertEquals(targets.size, targets.toSet().size) // someone new each round
            }
            // Each round, everyone is roasted exactly once.
            for (r in 1..rounds) assertEquals((0 until n).toSet(), (0 until n).map { RoundRobin.target(it, r, n) }.toSet())
        }
    }

    private val verdict = GroupVerdict(
        results = listOf(
            PlayerResult(Scores(5, 5, 5, 5), "ok"),
            PlayerResult(Scores(9, 8, 7, 6), "great"),
            PlayerResult(Scores(9, 8, 7, 6), "also great"),
            PlayerResult(Scores.ZERO, ""),
        ),
        fouls = setOf(3),
        foulReason = "body shaming",
        bestLine = "line",
        bestLineBy = 1,
        speech = "speech",
    )

    @Test
    fun rankingAndSharedCrown() {
        assertEquals(listOf(1, 2, 0, 3), verdict.ranking)
        assertEquals(listOf(1, 2), verdict.winners)
        val allZero = verdict.copy(results = List(3) { PlayerResult(Scores.ZERO, "") })
        assertTrue(allZero.winners.isEmpty())
    }

    @Test
    fun codecRoundTrip() {
        val g = GroupBattle(
            id = "ABC234",
            mode = GroupMode.ONLINE,
            language = BattleLanguage.KOREAN,
            players = listOf("A", "B", "C", "D"),
            roasts = listOf(GroupRoast(0, -1, "hi all", 1), GroupRoast(1, 0, "yo", 1), GroupRoast(2, 1, "x", 1), GroupRoast(3, 2, "y", 1)),
            verdict = verdict,
            hostUid = "u0",
            uids = listOf("u0", "u1", "u2", "u3"),
            createdAt = 5,
        )
        assertEquals(g, GroupCodec.fromMap(g.id, GroupCodec.toMap(g)))
        assertEquals("judged", GroupCodec.toMap(g)["status"])
        assertNull(GroupCodec.fromMap("X", mapOf("lang" to "klingon")))
    }

    @Test
    fun verdictTextFitsTheRules() {
        val chatty = verdict.copy(speech = "s".repeat(5000), bestLine = "b".repeat(5000), foulReason = "f".repeat(5000),
            results = verdict.results.map { it.copy(comment = "c".repeat(5000)) })
        val m = GroupCodec.verdictToMap(chatty)
        assertEquals(600, (m["speech"] as String).length)
        assertEquals(400, (m["bestLine"] as String).length)
        assertEquals(300, (m["foulReason"] as String).length)
        assertTrue((m["results"] as List<*>).all { ((it as Map<*, *>)["comment"] as String).length == 300 })
    }

    @Test
    fun entriesBecomeABattle() {
        val entries = listOf(
            GroupEntry("u3", "Rahul", "you again?", "Rahul", 30), // second Rahul roasts the first
            GroupEntry("u1", "Rahul", "opening", "", 10),
            GroupEntry("u2", "Priya", "hey Rahul", "Rahul", 20),
            GroupEntry("u4", "Sam", "who?", "Nobody", 40),
        )
        val g = GroupCodec.fromEntries("ABC234", BattleLanguage.ENGLISH, "u1", entries)
        assertEquals(listOf("Rahul", "Priya", "Rahul 2", "Sam"), g.players)
        assertEquals(listOf("u1", "u2", "u3", "u4"), g.uids)
        assertEquals(listOf(-1, 0, 0, -1), g.roasts.map { it.target })
        assertEquals(listOf(0, 1, 2, 3), g.roasts.map { it.by })
    }

    @Test
    fun atMostSixJoin() {
        val entries = (1..9).map { GroupEntry("u$it", "P$it", "r", "", it.toLong()) }
        assertEquals(6, GroupCodec.fromEntries("C", BattleLanguage.ENGLISH, "u1", entries).players.size)
    }

    @Test
    fun roastbotEasesOffAfterTwoLosses() {
        assertEquals(RoastbotLevel.NORMAL, RoastbotLevel.effective(RoastbotLevel.NORMAL, 1))
        assertEquals(RoastbotLevel.EASY, RoastbotLevel.effective(RoastbotLevel.NORMAL, 2))
        assertEquals(RoastbotLevel.NORMAL, RoastbotLevel.effective(RoastbotLevel.SAVAGE, 3))
        assertEquals(RoastbotLevel.EASY, RoastbotLevel.effective(RoastbotLevel.EASY, 5))
        assertEquals(RoastbotLevel.NORMAL, RoastbotLevel.fromName("bogus"))
    }
}
