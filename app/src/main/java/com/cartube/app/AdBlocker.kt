package com.cartube.app

import android.net.Uri
import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream

/**
 * Lightweight ad/tracker blocker for the WebView, inspired by Brave's shields.
 *
 * Two layers:
 * 1. Network-level: known ad/tracker hostnames and URL patterns are blocked in
 *    WebViewClient.shouldInterceptRequest (no request is ever made).
 * 2. Page-level: JavaScript injected into the page hides ad containers and
 *    clicks skip buttons.
 *
 * Hostnames are matched against the parsed URI host (exact or subdomain) so
 * video URLs whose query parameters happen to mention a host string are not
 * accidentally blocked.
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

    // URL path/query fragments that indicate ad requests on otherwise-allowed hosts.
    // Kept conservative — over-broad patterns (e.g. "/ad/", "advideo") were
    // found to break normal video playback.
    private val blockedPatterns = listOf(
        "/api/stats/ads",
        "/pagead/",
        "/ptracking",
        "/pcs/activeview",
        "/get_midroll_",
        "/ytcs/ad",
        "ad_placements",
        "adtag",
        "adurl=",
    )

    // Fast-path: URLs seen before with a known verdict are answered from this
    // cache instead of re-scanning the blocklists on every subresource request.
    private val decisionCache = java.util.concurrent.ConcurrentHashMap<String, Boolean>()

    fun isBlocked(url: String): Boolean {
        if (url.isEmpty()) return false
        decisionCache[url]?.let { return it }

        val lower = url.lowercase()
        var blocked = false

        // Never block Google sign-in / core infrastructure — needed for login.
        if (lower.contains("accounts.google.com") ||
            lower.contains("accounts.youtube.com") ||
            lower.contains("myaccount.google.com")
        ) {
            blocked = false
        } else {
            val host = extractHost(lower)
            if (host != null) {
                for (blockedHost in blockedHosts) {
                    if (host == blockedHost || host.endsWith(".$blockedHost")) {
                        blocked = true
                        break
                    }
                }
            } else {
                for (blockedHost in blockedHosts) {
                    if (lower.contains(blockedHost)) {
                        blocked = true
                        break
                    }
                }
            }
            if (!blocked) {
                for (pattern in blockedPatterns) {
                    if (lower.contains(pattern)) {
                        blocked = true
                        break
                    }
                }
            }
        }

        decisionCache[url] = blocked
        return blocked
    }

    private const val DEFAULT_ALLOW_HEADERS =
        "x-goog-visitor-id, x-goog-authuser, x-youtube-client-name, x-youtube-client-version, content-type, authorization"

    /**
     * Builds an empty response with permissive CORS headers so blocked XHR/fetch
     * requests (including `withCredentials = true` requests) don't emit CORS
     * errors or stall player initialization.
     */
    @JvmOverloads
    fun emptyBlockedResponse(
        origin: String? = null,
        requestedHeaders: String? = null
    ): WebResourceResponse {
        val allowOrigin = origin?.takeIf { it.isNotBlank() } ?: "*"
        // Per the Fetch CORS spec, `*` in Access-Control-Allow-Headers is rejected
        // on credentialed requests, so echo requested headers or allow common ones explicitly.
        val allowHeaders = requestedHeaders?.takeIf { it.isNotBlank() }
            ?: if (allowOrigin != "*") DEFAULT_ALLOW_HEADERS else "*"
        val headers = linkedMapOf(
            "Access-Control-Allow-Origin" to allowOrigin,
            "Access-Control-Allow-Methods" to "GET, POST, OPTIONS",
            "Access-Control-Allow-Headers" to allowHeaders,
            "Vary" to "Origin, Access-Control-Request-Headers"
        )
        if (allowOrigin != "*") {
            headers["Access-Control-Allow-Credentials"] = "true"
        }
        return WebResourceResponse(
            "text/plain",
            "utf-8",
            200,
            "OK",
            headers,
            ByteArrayInputStream(ByteArray(0))
        )
    }

    private fun extractHost(lowerUrl: String): String? {
        return try {
            Uri.parse(lowerUrl).host?.takeIf { it.isNotEmpty() }
        } catch (_: Exception) {
            null
        }
    }
}
