package com.roastbattle.app.battle

import android.content.Context
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.roastbattle.app.i18n.BattleLanguage
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

/** An online group as the app sees it while friends are still joining. */
data class OpenGroup(
    val code: String,
    val language: BattleLanguage,
    val hostUid: String,
    val hostName: String,
    /** How many friends the host invited room for (3 to 6, including the host). */
    val size: Int,
    val entries: List<GroupEntry>,
    /** Set once someone has called the judge. */
    val judged: GroupBattle?,
) {
    val joined: List<GroupEntry> get() = GroupCodec.joined(entries)
    val names: List<String> get() = GroupCodec.displayNames(joined)
    val isFull: Boolean get() = joined.size >= size
    fun hasJoined(uid: String?): Boolean = uid != null && entries.any { it.uid == uid }
}

/**
 * Group roasts by invite link, in Cloud Firestore (see firestore.rules):
 * - groups/<CODE>: created by the host (language, size, status); the judged result is written here once.
 * - groups/<CODE>/entries/<uid>: each friend's name, roast and target, written once by that friend.
 * Whoever fills the last seat (or the host, once 3 have joined) calls the judge.
 */
object GroupRepository {
    private const val COLLECTION = "groups"
    private const val ENTRIES = "entries"
    private const val TIMEOUT_MS = 20_000L

    private val db get() = FirebaseFirestore.getInstance()

    private suspend fun <T> timed(block: suspend () -> T): T =
        try {
            withTimeout(TIMEOUT_MS) { block() }
        } catch (e: TimeoutCancellationException) {
            throw IOException("Firestore timeout", e)
        }

    /** Creates a group with the host's opening roast (aimed at everyone). Returns its code. */
    suspend fun create(context: Context, language: BattleLanguage, hostName: String, size: Int, opening: String): String {
        val me = BattleRepository.uid()
        repeat(5) {
            val code = BattleCodec.newCode()
            if (timed { db.collection(COLLECTION).document(code).get().await() }.data != null) return@repeat
            val doc = mapOf(
                "mode" to GroupMode.ONLINE.name,
                "lang" to language.code,
                "hostUid" to me,
                "hostName" to hostName,
                "size" to size.coerceIn(GroupBattle.MIN_PLAYERS, GroupBattle.MAX_PLAYERS).toLong(),
                "status" to GroupCodec.STATUS_OPEN,
                "verdict" to null,
                "createdAt" to FieldValue.serverTimestamp(),
            )
            timed { db.collection(COLLECTION).document(code).set(doc).await() }
            join(code, hostName, opening, target = "")
            LocalGroups.rememberOnline(context, code)
            return code
        }
        throw IOException("could not create a group code")
    }

    /** Adds this phone's roast to the group (once). */
    suspend fun join(code: String, name: String, roast: String, target: String) {
        val me = BattleRepository.uid()
        val entry = mapOf(
            "name" to name,
            "text" to roast.take(Battle.MAX_ROAST_CHARS),
            "target" to target.take(40),
            "at" to FieldValue.serverTimestamp(),
        )
        timed { db.collection(COLLECTION).document(code).collection(ENTRIES).document(me).set(entry).await() }
    }

    /** The group and everyone who has joined so far; null if there's no such group. */
    suspend fun load(code: String): OpenGroup? {
        BattleRepository.uid()
        val snap = timed { db.collection(COLLECTION).document(code).get().await() }
        val data = snap.data ?: return null
        val language = BattleLanguage.fromCode(data["lang"] as? String) ?: return null
        val judged = if (data["status"] == GroupCodec.STATUS_JUDGED) GroupCodec.fromMap(code, data) else null
        val entries = if (judged != null) emptyList() else {
            timed { db.collection(COLLECTION).document(code).collection(ENTRIES).get().await() }.documents.mapNotNull { d ->
                val text = d.getString("text") ?: return@mapNotNull null
                GroupEntry(
                    uid = d.id,
                    name = d.getString("name").orEmpty(),
                    text = text,
                    target = d.getString("target").orEmpty(),
                    // Pending server timestamps (our own write) sort last.
                    at = (d.get("at") as? Timestamp)?.toDate()?.time ?: Long.MAX_VALUE,
                )
            }
        }
        return OpenGroup(
            code = code,
            language = language,
            hostUid = data["hostUid"] as? String ?: "",
            hostName = data["hostName"] as? String ?: "",
            size = ((data["size"] as? Number)?.toInt() ?: GroupBattle.MAX_PLAYERS).coerceIn(GroupBattle.MIN_PLAYERS, GroupBattle.MAX_PLAYERS),
            entries = entries,
            judged = judged,
        )
    }

    /** Writes the judged result once. Fails (PERMISSION_DENIED) if someone else already did. */
    suspend fun saveVerdict(context: Context, judged: GroupBattle) {
        val all = GroupCodec.toMap(judged)
        val changes = mapOf(
            "players" to all["players"],
            "uids" to all["uids"],
            "roasts" to all["roasts"],
            "verdict" to all["verdict"],
            "status" to GroupCodec.STATUS_JUDGED,
            "judgedAt" to FieldValue.serverTimestamp(),
        )
        timed { db.collection(COLLECTION).document(judged.id).update(changes).await() }
        LocalGroups.save(context, judged)
    }

    fun myUid(): String? = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid
}

/** Group roasts on this phone: finished ones (both kinds) and the codes of online groups still open. */
object LocalGroups {
    private const val PREFS = "roastbattle_groups"
    private const val KEY = "groups"
    private const val KEY_OPEN = "open_codes"
    private const val MAX = 30

    @Synchronized
    fun save(context: Context, group: GroupBattle) {
        val list = all(context).filterNot { it.id == group.id }.toMutableList()
        list.add(0, group)
        val arr = JSONArray()
        list.take(MAX).forEach { arr.put(toJson(GroupCodec.toMap(it) + ("id" to it.id))) }
        prefs(context).edit().putString(KEY, arr.toString()).apply()
        forgetOnline(context, group.id)
    }

    fun all(context: Context): List<GroupBattle> {
        val raw = prefs(context).getString(KEY, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.getJSONObject(i)
                @Suppress("UNCHECKED_CAST")
                GroupCodec.fromMap(obj.getString("id"), fromJson(obj) as Map<String, Any?>)
            }
        }.getOrDefault(emptyList())
    }

    fun find(context: Context, id: String): GroupBattle? = all(context).firstOrNull { it.id == id }

    /** Online groups this phone joined that haven't been judged yet (newest first). */
    fun openCodes(context: Context): List<String> =
        prefs(context).getString(KEY_OPEN, null).orEmpty().split(',').filter { it.isNotBlank() }

    @Synchronized
    fun rememberOnline(context: Context, code: String) {
        val codes = listOf(code) + openCodes(context).filterNot { it == code }
        prefs(context).edit().putString(KEY_OPEN, codes.take(10).joinToString(",")).apply()
    }

    @Synchronized
    fun forgetOnline(context: Context, code: String) {
        prefs(context).edit().putString(KEY_OPEN, openCodes(context).filterNot { it == code }.joinToString(",")).apply()
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun toJson(map: Map<String, Any?>): JSONObject = JSONObject(map.mapValues { (_, v) -> jsonValue(v) })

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
