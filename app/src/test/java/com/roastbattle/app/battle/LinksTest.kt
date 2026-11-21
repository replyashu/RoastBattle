package com.roastbattle.app.battle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URLDecoder

class LinksTest {
    @Test
    fun withHost() {
        assertEquals("https://roastbattle-1.web.app/b/ABC234", Links.challenge("ABC234", host = "roastbattle-1.web.app"))
    }

    @Test
    fun withoutHostTheCodeRidesTheInstallReferrer() {
        val link = Links.challenge("ABC234", host = "")
        assertTrue(link.startsWith("https://play.google.com/store/apps/details?id=com.roastbattle.app"))
        val referrer = URLDecoder.decode(link.substringAfter("&referrer="), "UTF-8")
        assertEquals("ABC234", Links.codeFromReferrer(referrer))
    }

    @Test
    fun referrerFromTheHostedPage() {
        // hosting/public/battle.html builds exactly this referrer.
        assertEquals("XYZ789", Links.codeFromReferrer("utm_source=challenge&utm_medium=link&utm_content=XYZ789"))
        assertEquals(null, Links.codeFromReferrer("utm_source=google-play&utm_medium=organic"))
        assertEquals(null, Links.codeFromReferrer(null))
    }

    @Test
    fun groupLinks() {
        assertEquals("https://roastbattle-1.web.app/g/ABC234", Links.group("ABC234", host = "roastbattle-1.web.app"))
        val link = Links.group("ABC234", host = "")
        val referrer = URLDecoder.decode(link.substringAfter("&referrer="), "UTF-8")
        assertEquals("ABC234", Links.groupFromReferrer(referrer))
        assertEquals(null, Links.codeFromReferrer(referrer)) // a group code never opens as a challenge
        // hosting/public/group.html builds exactly this referrer.
        assertEquals("XYZ789", Links.groupFromReferrer("utm_source=challenge&utm_medium=link&utm_content=XYZ789&utm_term=group"))
        assertEquals(null, Links.groupFromReferrer("utm_source=challenge&utm_medium=link&utm_content=XYZ789"))
    }
}
