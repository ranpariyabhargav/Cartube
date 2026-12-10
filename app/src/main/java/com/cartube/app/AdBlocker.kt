package com.cartube.app

/**
 * Lightweight ad/tracker blocker for the WebView, inspired by Brave's shields.
 *
 * Two layers:
 * 1. Network-level: known ad/tracker hostnames and URL patterns are blocked in
 *    WebViewClient.shouldInterceptRequest (no request is ever made).
 * 2. Page-level: JavaScript injected into the page hides ad containers and
 *    kills YouTube's ad pods (skip + seek-to-end + mute).
 *
 * Note: patterns are matched against the full URL (lowercased). Keep the list
 * focused — over-broad patterns (e.g. "/ad/") can break legitimate content.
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
        // YouTube ad servers
        "ad.youtube.com",
        "ads.youtube.com",
        "youtube.cleverads.vn",
        // General ad networks / trackers
        "adnxs.com",
        "adsrvr.org",
        "amazon-adsystem.com",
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
        "app-measurement.com",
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
        // YouTube ad beacons and ad-serving endpoints
        "/api/stats/ads",
        "/pagead/",
        "/ptracking",
        "/pcs/activeview",
        "/get_midroll_",
        "/adunit/",
        "/adserver/",
        "/ad/",
        "ad_placements",
        "ad_signals",
        "adtag",
        "adurl=",
        "adhost=",
        "vmap=",
        // Ad video delivery — blocking these stops ad media from loading,
        // which makes ad pods end almost instantly.
        "advideo",
        "midroll",
        "adbreak",
        "preroll",
        "postroll",
        "adformat",
        "ad_type",
        "adunit",
        "adhost=",
        "getad",
    )

    fun isBlocked(url: String): Boolean {
        if (url.isEmpty()) return false
        val lower = url.lowercase()

        // Never block Google sign-in / core infrastructure — needed for login.
        if (lower.contains("accounts.google.com") ||
            lower.contains("accounts.youtube.com") ||
            lower.contains("myaccount.google.com")
        ) {
            return false
        }

        for (host in blockedHosts) {
            if (lower.contains(host)) return true
        }
        for (pattern in blockedPatterns) {
            if (lower.contains(pattern)) return true
        }
        return false
    }
}
