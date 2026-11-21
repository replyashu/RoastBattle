package com.roastbattle.app.battle

import com.roastbattle.app.i18n.BattleLanguage
import com.roastbattle.app.i18n.Settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class BattleCodecTest {
    private val verdict = Verdict(
        winner = Side.B,
        a = PlayerResult(Scores(3, 4, 5, 6), "ok"),
        b = PlayerResult(Scores(7, 8, 9, 10), "great"),
        speech = "Priya wins!",
        bestLine = "line",
        bestLineBy = Side.B,
        foul = Foul.NONE,
        foulReason = "",
    )
    private val battle = Battle(
        id = "ABC234",
        mode = Mode.CHALLENGE,
        language = BattleLanguage.BENGALI,
        nameA = "Rahul",
        nameB = "Priya",
        roasts = listOf(Roast(Side.A, "one", 1), Roast(Side.B, "two", 1)),
        verdict = verdict,
        uidA = "uA",
        uidB = "uB",
        createdAt = 123L,
    )

    @Test
    fun roundTrip() {
        val back = BattleCodec.fromMap(battle.id, BattleCodec.toMap(battle))
        assertEquals(battle, back)
    }

    @Test
    fun openChallengeShapeMatchesTheRules() {
        // firestore.rules: create needs status 'open', a null verdict and uidB, exactly one roast by A in round 1.
        val open = battle.copy(roasts = battle.roasts.take(1), verdict = null, uidB = null, nameB = "")
        val m = BattleCodec.toMap(open)
        assertEquals("open", m["status"])
        assertEquals(null, m["verdict"])
        assertEquals(null, m["uidB"])
        assertEquals("CHALLENGE", m["mode"])
        assertEquals(listOf(mapOf("side" to "A", "text" to "one", "round" to 1L)), m["roasts"])
        assertEquals(setOf("mode", "lang", "nameA", "nameB", "uidA", "uidB", "roasts", "verdict", "status", "created"), m.keys)
        assertEquals("judged", BattleCodec.toMap(battle)["status"])
    }

    @Test
    fun badDocumentsAreRejectedNotCrashing() {
        assertEquals(null, BattleCodec.fromMap("X", mapOf("lang" to "klingon", "roasts" to listOf(mapOf("side" to "A", "text" to "t")))))
        assertEquals(null, BattleCodec.fromMap("X", mapOf("lang" to "hi", "roasts" to emptyList<Any>())))
        val weird = BattleCodec.fromMap("X", mapOf("lang" to "hi", "roasts" to listOf(mapOf("side" to "Z"), mapOf("side" to "A", "text" to "ok", "round" to 1L)), "verdict" to "nonsense"))
        assertNotNull(weird)
        assertEquals(1, weird!!.roasts.size)
        assertEquals(null, weird.verdict)
    }

    @Test
    fun codes() {
        val r = Random(42)
        repeat(200) {
            val c = BattleCodec.newCode(r)
            assertEquals(6, c.length)
            assertTrue(c.none { it in "01OIL" })
            assertEquals(c, BattleCodec.parseCode(c.lowercase()))
        }
        assertEquals("ABC234", BattleCodec.parseCode(" abc-234 "))
        assertEquals(null, BattleCodec.parseCode("ABC23"))
        assertEquals(null, BattleCodec.parseCode("ABC2O4")) // letter O isn't used
    }

    @Test
    fun verdictTextFitsTheRules() {
        val chatty = verdict.copy(speech = "x".repeat(5000), a = PlayerResult(Scores.ZERO, "y".repeat(5000)))
        val m = BattleCodec.verdictToMap(chatty)
        assertEquals(600, (m["speech"] as String).length)
        assertEquals(300, ((m["a"] as Map<*, *>)["comment"] as String).length)
    }

    @Test
    fun names() {
        assertEquals("Rahul", Settings.cleanName("  Rahul  "))
        assertEquals("script", Settings.cleanName("<script>"))
        assertEquals(Settings.MAX_NAME, Settings.cleanName("x".repeat(50)).length)
    }

    @Test
    fun foulCovers() {
        assertTrue(Foul.BOTH.includes(Side.A) && Foul.BOTH.includes(Side.B))
        assertTrue(Foul.A.includes(Side.A) && !Foul.A.includes(Side.B))
        assertTrue(!Foul.NONE.includes(Side.A))
    }
}
