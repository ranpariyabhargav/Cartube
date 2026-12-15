package com.cartube.app

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.os.Build
import android.util.Log
import android.view.View
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import java.net.URLDecoder

/**
 * Shared WebView configuration for both the phone player ([PlayerActivity])
 * and the Android Auto car display presentation ([CarTubeCarAppService]).
 */
object CarTubeWebViewHelper {

    private const val TAG = "CarTubeWebView"

    // Tablet-style Chrome User-Agent gives YouTube's touch-first tablet layout
    // without an embedded "; wv" token that breaks Google OAuth sign-in.
    private const val TABLET_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; SM-X710) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    private val allowedDomainSuffixes = listOf(
        "youtube.com",
        "youtu.be",
        "youtube-nocookie.com",
        "googlevideo.com",
        "ytimg.com",
        "ggpht.com",
        "googleusercontent.com",
        "gvt1.com",
        "google.com",
        "gstatic.com",
        "googleapis.com",
        "appsflyer.com",
    )

    private val catalogHosts: Set<String> by lazy {
        OttCatalog.services.mapNotNull { service ->
            try {
                Uri.parse(service.url).host?.lowercase()
            } catch (_: Exception) {
                null
            }
        }.toSet()
    }

    fun loadAdShieldJs(context: Context): String = try {
        context.assets.open("adshield.js").bufferedReader().use { it.readText() }
    } catch (_: Exception) {
        ""
    }

    /**
     * Returns true when [url] should stay inside the CarTube WebView rather
     * than being handed to an external app.
     */
    fun isAllowedUrl(url: Uri): Boolean {
        val scheme = url.scheme?.lowercase()
        if (scheme == "about" || scheme == "data" || scheme == "blob") return true
        val host = url.host?.lowercase() ?: return true

        if (allowedDomainSuffixes.any { suffix -> host == suffix || host.endsWith(".$suffix") }) {
            return true
        }
        // Regional Google sign-in domains (e.g. accounts.google.co.in, accounts.google.co.uk).
        if (host.startsWith("accounts.google.") || host == "google.co.in" || host.endsWith(".google.co.in")) {
            return true
        }
        // Keep OTT catalog services inside the WebView as well.
        return catalogHosts.any { catalogHost ->
            host == catalogHost || host.endsWith(".$catalogHost") ||
                catalogHost.endsWith(".$host")
        }
    }

    /**
     * Extracts a browser fallback URL from Android `intent://` or `vnd.youtube://`
     * links so YouTube's "Open App" / deep links don't kick the user out of WebView.
     */
    fun resolveIntentFallback(uri: Uri): String? {
        val raw = uri.toString()
        val marker = "S.browser_fallback_url="
        val idx = raw.indexOf(marker)
        if (idx >= 0) {
            val start = idx + marker.length
            val end = raw.indexOf(';', start).let { if (it < 0) raw.length else it }
            val encoded = raw.substring(start, end)
            return try {
                URLDecoder.decode(encoded, "UTF-8")
            } catch (_: Exception) {
                null
            }
        }
        return null
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun configure(
        context: Context,
        webView: WebView,
        adShieldJs: String,
        onExternalUrl: (Uri) -> Unit,
        onShowCustomView: (View, WebChromeClient.CustomViewCallback) -> Unit = { _, cb ->
            cb.onCustomViewHidden()
        },
        onHideCustomView: () -> Unit = {},
        onPageChanged: ((String?) -> Unit)? = null,
    ) {
        if ((context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            try {
                WebView.setWebContentsDebuggingEnabled(true)
            } catch (_: Exception) {
                // Robolectric or restricted environments may ignore this.
            }
        }

        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptCookie(true)
        cookieManager.setAcceptThirdPartyCookies(webView, true)

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            mediaPlaybackRequiresUserGesture = false
            loadWithOverviewMode = true
            useWideViewPort = true
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            cacheMode = WebSettings.LOAD_DEFAULT
            userAgentString = TABLET_USER_AGENT
        }

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
            ): Boolean {
                val url = request?.url ?: return false
                val scheme = url.scheme?.lowercase()

                // Intercept intent:// and vnd.youtube:// deep links so YouTube
                // stays inside CarTube instead of jumping to the native app.
                if (scheme == "intent" || scheme == "vnd.youtube" || scheme == "market") {
                    val fallback = resolveIntentFallback(url)
                    if (fallback != null && isAllowedUrl(Uri.parse(fallback))) {
                        view?.loadUrl(fallback)
                    }
                    return true
                }

                if (url.host == null || isAllowedUrl(url)) {
                    return false
                }
                onExternalUrl(url)
                return true
            }

            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?
            ): WebResourceResponse? {
                val url = request?.url?.toString() ?: return null
                if (AdBlocker.isBlocked(url)) {
                    val headers = request.requestHeaders
                    val origin = headerIgnoreCase(headers, "Origin")
                    val reqHeaders = headerIgnoreCase(headers, "Access-Control-Request-Headers")
                    return AdBlocker.emptyBlockedResponse(origin, reqHeaders)
                }
                return null
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                if (adShieldJs.isNotEmpty()) {
                    view?.evaluateJavascript(adShieldJs, null)
                }
                onPageChanged?.invoke(url)
            }

            override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                super.doUpdateVisitedHistory(view, url, isReload)
                if (adShieldJs.isNotEmpty()) {
                    view?.evaluateJavascript(adShieldJs, null)
                }
                onPageChanged?.invoke(url)
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?
            ) {
                super.onReceivedError(view, request, error)
                if (request?.isForMainFrame == true) {
                    val msg = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        "${error?.errorCode}: ${error?.description}"
                    } else {
                        "error"
                    }
                    Log.w(TAG, "Main frame load error for ${request.url}: $msg")
                }
            }

            override fun onRenderProcessGone(
                view: WebView?,
                detail: RenderProcessGoneDetail?
            ): Boolean {
                Log.e(TAG, "WebView render process gone (didCrash=${detail?.didCrash()})")
                view?.reload()
                return true
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                onShowCustomView(view, callback)
            }

            override fun onHideCustomView() {
                onHideCustomView()
            }

            override fun onPermissionRequest(request: PermissionRequest?) {
                if (request == null) return
                val protectedMedia = request.resources.filter {
                    it == PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID
                }.toTypedArray()
                if (protectedMedia.isNotEmpty()) {
                    request.grant(protectedMedia)
                } else {
                    request.deny()
                }
            }

            override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                if (consoleMessage != null &&
                    consoleMessage.messageLevel() == ConsoleMessage.MessageLevel.ERROR
                ) {
                    Log.w(
                        TAG,
                        "JS error: ${consoleMessage.message()} (${consoleMessage.sourceId()}:${consoleMessage.lineNumber()})"
                    )
                }
                return super.onConsoleMessage(consoleMessage)
            }
        }
    }

    private fun headerIgnoreCase(headers: Map<String, String>?, name: String): String? {
        if (headers.isNullOrEmpty()) return null
        headers[name]?.let { return it }
        return headers.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value
    }

    fun buildExternalViewIntent(uri: Uri): Intent = Intent(Intent.ACTION_VIEW, uri)
}
