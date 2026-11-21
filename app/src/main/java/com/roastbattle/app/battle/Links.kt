package com.roastbattle.app.battle

import android.net.Uri
import com.roastbattle.app.BuildConfig
import java.net.URLDecoder
import java.net.URLEncoder

/**
 * Challenge links.
 *
 * - With a link host (gradle property roastbattle.linkHost, your Firebase Hosting site): https://<host>/b/<CODE>.
 *   It opens the app directly when installed (verified app link); otherwise the page in hosting/ sends the
 *   friend to the Play Store with the code in the install referrer, so the app opens that battle after install.
 * - Without a host: a Play Store link with the code in the referrer. People who already have the app use
 *   "Enter a challenge code" on Home (the code is in every share message).
 */
object Links {
    const val PACKAGE = "com.roastbattle.app"
    private const val PATH = "b"
    private const val GROUP_PATH = "g"

    /** Install-referrer marker for group invites (utm_term=group). */
    private const val GROUP_TERM = "group"

    fun challenge(code: String, host: String = BuildConfig.LINK_HOST): String =
        if (host.isNotBlank()) "https://$host/$PATH/$code" else playStore(code)

    /** Group invite: https://<host>/g/<CODE>, or a Play Store link carrying the code. */
    fun group(code: String, host: String = BuildConfig.LINK_HOST): String =
        if (host.isNotBlank()) "https://$host/$GROUP_PATH/$code" else playStore(code, group = true)

    fun playStore(code: String?, group: Boolean = false): String {
        val referrer = buildList {
            add("utm_source=challenge")
            add("utm_medium=link")
            code?.let { add("utm_content=$it") }
            if (group && code != null) add("utm_term=$GROUP_TERM")
        }.joinToString("&")
        return "https://play.google.com/store/apps/details?id=$PACKAGE&referrer=${enc(referrer)}"
    }

    /** Code from https://<host>/b/<CODE>, or null. */
    fun codeFromLink(uri: Uri?, host: String = BuildConfig.LINK_HOST): String? {
        if (uri == null || host.isBlank() || uri.host != host) return null
        val segments = uri.pathSegments
        return if (segments.size >= 2 && segments[0] == PATH) BattleCodec.parseCode(segments[1]) else null
    }

    /** Group code from https://<host>/g/<CODE>, or null. */
    fun groupFromLink(uri: Uri?, host: String = BuildConfig.LINK_HOST): String? {
        if (uri == null || host.isBlank() || uri.host != host) return null
        val segments = uri.pathSegments
        return if (segments.size >= 2 && segments[0] == GROUP_PATH) BattleCodec.parseCode(segments[1]) else null
    }

    /** Challenge code from a Play install referrer ("utm_source=challenge&utm_content=ABC234"), or null. */
    fun codeFromReferrer(referrer: String?): String? {
        val params = parseReferrer(referrer)
        if (params["utm_term"] == GROUP_TERM) return null
        return params["utm_content"]?.let { BattleCodec.parseCode(it) }
    }

    /** Group code from a Play install referrer (utm_term=group), or null. */
    fun groupFromReferrer(referrer: String?): String? {
        val params = parseReferrer(referrer)
        if (params["utm_term"] != GROUP_TERM) return null
        return params["utm_content"]?.let { BattleCodec.parseCode(it) }
    }

    fun parseReferrer(referrer: String?): Map<String, String> =
        referrer.orEmpty().split('&').mapNotNull { part ->
            val eq = part.indexOf('=')
            if (eq <= 0) null else dec(part.substring(0, eq)) to dec(part.substring(eq + 1))
        }.toMap()

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
    private fun dec(s: String) = runCatching { URLDecoder.decode(s, "UTF-8") }.getOrDefault(s)
}
