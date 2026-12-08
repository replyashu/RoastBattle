package com.roastbattle.app.battle

import android.content.Context
import com.google.android.gms.tasks.Task
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import java.io.IOException
import org.json.JSONArray
import org.json.JSONObject
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Challenges (battles between two phones) in Cloud Firestore, plus a list on this phone of every battle
 * the user took part in (for the history on Home). Pass-the-phone and vs-AI battles are kept only locally.
 *
 * Firestore layout (see firestore.rules): battles/<CODE> with the fields from [BattleCodec.toMap].
 * A creates it with their roast; B adds their roast and the verdict once; nobody can change it afterwards.
 */
object BattleRepository {
    private const val COLLECTION = "battles"
    private const val TIMEOUT_MS = 20_000L

    private val db get() = FirebaseFirestore.getInstance()

    /**
     * A timeout must be an ordinary error, not a cancellation: callers rethrow CancellationException,
     * which would leave screens stuck on "loading" or "judging".
     */
    private suspend fun <T> timed(block: suspend () -> T): T =
        try {
            withTimeout(TIMEOUT_MS) { block() }
        } catch (e: TimeoutCancellationException) {
            throw IOException("Firestore timeout", e)
        }

    /** Anonymous Firebase sign-in: a random id, no account, no personal data. */
    suspend fun uid(): String {
        val auth = FirebaseAuth.getInstance()
        auth.currentUser?.uid?.let { return it }
        return timed { auth.signInAnonymously().await().user?.uid } ?: throw IOException("sign-in failed")
    }

    /** Which side of a challenge this phone's user is, or null if neither (a battle someone else sent them). */
    fun mySide(battle: Battle): Side? {
        val me = FirebaseAuth.getInstance().currentUser?.uid ?: return null
        return when (me) {
            battle.uidA -> Side.A
            battle.uidB -> Side.B
            else -> null
        }
    }

    /** Creates a challenge with A's first roast and returns it (with its code). */
    suspend fun createChallenge(context: Context, battle: Battle): Battle {
        val me = uid()
        repeat(5) {
            val code = BattleCodec.newCode()
            // 31^6 ≈ 900 million codes, so a clash is rare; check first so a real permission error isn't mistaken for one.
            if (timed { db.collection(COLLECTION).document(code).get().await() }.data != null) return@repeat
            val b = battle.copy(id = code, uidA = me, uidB = null, verdict = null)
            val data = BattleCodec.toMap(b).toMutableMap()
            data["createdAt"] = FieldValue.serverTimestamp()
            timed { db.collection(COLLECTION).document(code).set(data).await() }
            LocalBattles.save(context, b)
            return b
        }
        throw IOException("could not create a challenge code")
    }

    /** Loads a challenge by code; null if there's no such battle. */
    suspend fun load(code: String): Battle? {
        uid()
        val snap = timed { db.collection(COLLECTION).document(code).get().await() }
        val data = snap.data ?: return null
        return BattleCodec.fromMap(snap.id, data)
    }

    /**
     * B answers: their roast and the verdict are written together, once. Fails with PERMISSION_DENIED if
     * someone else answered first.
     */
    suspend fun answer(context: Context, battle: Battle, nameB: String, roastB: Roast, verdict: Verdict): Battle {
        val me = uid()
        val updated = battle.copy(nameB = nameB, uidB = me, roasts = battle.roasts + roastB, verdict = verdict)
        val all = BattleCodec.toMap(updated)
        val changes = mapOf(
            "nameB" to nameB,
            "uidB" to me,
            "roasts" to all["roasts"],
            "verdict" to all["verdict"],
            "status" to BattleCodec.STATUS_JUDGED,
            "judgedAt" to FieldValue.serverTimestamp(),
        )
        timed { db.collection(COLLECTION).document(battle.id).update(changes).await() }
        LocalBattles.save(context, updated)
        return updated
    }

    /**
     * Sends a report to the moderation queue (Firebase console > Firestore > reports).
     * [target]: "A" or "B" for a player's roasts, "AI" for the judge's or Roastbot's words. The reported text is
     * included because pass-the-phone and vs-AI battles exist only on the phone.
     */
    suspend fun report(battle: Battle, target: String, reason: String, text: String) {
        val me = uid()
        val data = mapOf(
            "battle" to battle.id,
            "side" to target,
            "reportedUid" to when (target) {
                "A" -> battle.uidA
                "B" -> battle.uidB
                else -> null
            },
            "reason" to reason.take(40),
            "text" to text.take(600),
            "by" to me,
            "at" to FieldValue.serverTimestamp(),
        )
        timed { db.collection("reports").add(data).await() }
    }
}

/** Battles this phone took part in, newest first (JSON in SharedPreferences, capped). */
object LocalBattles {
    private const val PREFS = "roastbattle_history"
    private const val KEY = "battles"
    private const val MAX = 50

    @Synchronized
    fun save(context: Context, battle: Battle) {
        val list = all(context).filterNot { it.id == battle.id }.toMutableList()
        list.add(0, battle)
        val arr = JSONArray()
        list.take(MAX).forEach {
            val local = mapOf("id" to it.id, "verdictX" to it.verdict?.let(BattleCodec::verdictExtrasToMap), "theme" to it.theme)
            arr.put(JSONObject(toJsonable(BattleCodec.toMap(it) + local)))
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, arr.toString()).apply()
    }

    fun all(context: Context): List<Battle> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.getJSONObject(i)
                @Suppress("UNCHECKED_CAST")
                BattleCodec.fromMap(obj.getString("id"), fromJson(obj) as Map<String, Any?>)
            }
        }.getOrDefault(emptyList())
    }

    fun find(context: Context, id: String): Battle? = all(context).firstOrNull { it.id == id }

    private fun toJsonable(map: Map<String, Any?>): Map<String, Any?> = map.mapValues { (_, v) -> jsonValue(v) }

    private fun jsonValue(v: Any?): Any? = when (v) {
        null -> JSONObject.NULL
        is Map<*, *> -> JSONObject(v.entries.associate { it.key.toString() to jsonValue(it.value) })
        is List<*> -> JSONArray(v.map { jsonValue(it) })
        else -> v
    }

    private fun fromJson(v: Any?): Any? = when (v) {
        JSONObject.NULL, null -> null
        is JSONObject -> v.keys().asSequence().associateWith { fromJson(v.get(it)) }
        is JSONArray -> (0 until v.length()).map { fromJson(v.get(it)) }
        else -> v
    }
}

/** Awaits a Play services Task. */
suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { cont ->
    addOnCompleteListener { task ->
        val e = task.exception
        when {
            e != null -> cont.resumeWithException(e)
            task.isCanceled -> cont.cancel()
            else -> cont.resume(task.result)
        }
    }
}
