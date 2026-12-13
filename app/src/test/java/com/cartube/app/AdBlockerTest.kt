package com.cartube.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdBlockerTest {

    @Test
    fun `blocks known ad hosts`() {
        assertTrue(AdBlocker.isBlocked("https://pagead2.googlesyndication.com/pagead/js"))
        assertTrue(AdBlocker.isBlocked("https://www.doubleclick.net/instream/ad_status"))
        assertTrue(AdBlocker.isBlocked("https://ad.youtube.com/foo"))
        assertTrue(AdBlocker.isBlocked("https://connect.facebook.net/en_US/fbevents.js"))
        assertTrue(AdBlocker.isBlocked("https://www.hotjar.com/c/hotjar.js"))
    }

    @Test
    fun `blocks known ad URL patterns on allowed hosts`() {
        assertTrue(AdBlocker.isBlocked("https://www.youtube.com/api/stats/ads?x=1"))
        assertTrue(AdBlocker.isBlocked("https://www.youtube.com/pagead/interaction"))
        assertTrue(AdBlocker.isBlocked("https://www.youtube.com/ptracking?x"))
        assertTrue(AdBlocker.isBlocked("https://www.youtube.com/pcs/activeview?x"))
        assertTrue(AdBlocker.isBlocked("https://www.youtube.com/get_midroll_info?v=abc"))
        assertTrue(AdBlocker.isBlocked("https://www.youtube.com/watch?v=x&ad_placements=y"))
        assertTrue(AdBlocker.isBlocked("https://www.youtube.com/?adtag=home"))
        assertTrue(AdBlocker.isBlocked("https://www.youtube.com/redirect?q=&adurl=http://evil"))
    }

    @Test
    fun `never blocks google sign-in hosts`() {
        assertFalse(AdBlocker.isBlocked("https://accounts.google.com/o/oauth2/auth?client_id=x"))
        assertFalse(AdBlocker.isBlocked("https://accounts.youtube.com/accounts/CheckStatus"))
        assertFalse(AdBlocker.isBlocked("https://myaccount.google.com/security"))
    }

    @Test
    fun `allows normal youtube and video traffic`() {
        assertFalse(AdBlocker.isBlocked("https://www.youtube.com/watch?v=abc"))
        assertFalse(AdBlocker.isBlocked("https://m.youtube.com/"))
        assertFalse(AdBlocker.isBlocked("https://r1---sn-x.googlevideo.com/videoplayback?id=1"))
        assertFalse(AdBlocker.isBlocked("https://i.ytimg.com/vi/abc/hqdefault.jpg"))
    }

    @Test
    fun `empty url is not blocked`() {
        assertFalse(AdBlocker.isBlocked(""))
    }

    @Test
    fun `decision cache returns same verdict on repeat calls`() {
        val url = "https://www.doubleclick.net/cache-check"
        val first = AdBlocker.isBlocked(url)
        val second = AdBlocker.isBlocked(url)
        assertTrue(first == second)
    }

    @Test
    fun `case insensitive matching`() {
        assertTrue(AdBlocker.isBlocked("https://WWW.DOUBLECLICK.NET/x"))
        assertFalse(AdBlocker.isBlocked("https://WWW.YOUTUBE.COM/watch?v=1"))
    }
}
