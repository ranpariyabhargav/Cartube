package com.cartube.app

/**
 * Lightweight ad/tracker blocker for the WebView, inspired by Brave's shields.
 *
 * Two layers:
 * 1. Network-level: known ad/tracker hostnames are blocked in
 *    WebViewClient.shouldInterceptRequest (no request is ever made).
 * 2. Page-level: JavaScript injected into the page hides ad containers and
 *    clicks past YouTube's video ads where possible.
 *
 * This is a hostname blocklist approach — simple, fast, and effective for the
 * most common ad/tracker networks. It is not a full filter-list engine
 * (EasyList etc.), which would be too heavy for a car head unit.
 */
object AdBlocker {

    // Ad / tracker / telemetry hosts blocked at the network level.
    private val blockedHosts = setOf(
        // Google ads / doubleclick
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "google-analytics.com",
        "googletagmanager.com",
        "googletagservices.com",
        "adservice.google.com",
        "pagead2.googlesyndication.com",
        "tpc.googlesyndication.com",
        "googleads.g.doubleclick.net",
        "ad.doubleclick.net",
        "stats.g.doubleclick.net",
        "www.gstatic.com/cast", // cast ads
        // YouTube ad servers
        "youtube.com/api/stats/ads",
        "youtube.com/pagead",
        "youtube.com/ptracking",
        "youtube.com/pcs/activeview",
        "ad.youtube.com",
        "ads.youtube.com",
        // General ad networks / trackers
        "adnxs.com",
        "adsrvr.org",
        "amazon-adsystem.com",
        "criteo.com",
        "criteo.com",
        "outbrain.com",
        "taboola.com",
        "scorecardresearch.com",
        "quantserve.com",
        "moatads.com",
        "adsafeprotected.com",
        "doubleverify.com",
        "media.net",
        "rubiconproject.com",
        "pubmatic.com",
        "openx.net",
        "casalemedia.com",
        "adform.net",
        "yieldmo.com",
        "sharethrough.com",
        "spotxchange.com",
        "teads.tv",
        "smartadserver.com",
        "zedo.com",
        "2mdn.net",
        "innovid.com",
        "flashtalking.com",
        "sizmek.com",
        // Analytics / telemetry
        "hotjar.com",
        "mixpanel.com",
        "segment.io",
        "amplitude.com",
        "fullstory.com",
        "loggly.com",
        "crashlytics.com",
        "app-measurement.com",
        "firebaseio.com",
        // Social trackers
        "facebook.net",
        "connect.facebook.net",
        "platform.twitter.com",
        "syndication.twitter.com",
        "analytics.tiktok.com",
        "ads.linkedin.com",
    )

    // URL path fragments that indicate ad requests on otherwise-allowed hosts.
    private val blockedPatterns = listOf(
        "/api/stats/ads",
        "/pagead/",
        "/ptracking",
        "/get_midroll_",
        "/adunit/",
        "adformat=",
        "ad_type=",
        "/adserver/",
        "/ads/",
        "adunit=",
        "vadtype=",
        "/ptracking",
        "/pcs/activeview",
    )

    fun isBlocked(url: String): Boolean {
        if (url.isEmpty()) return false
        val lower = url.lowercase()
        for (host in blockedHosts) {
            if (lower.contains(host)) return true
        }
        for (pattern in blockedPatterns) {
            if (lower.contains(pattern)) return true
        }
        return false
    }
}
