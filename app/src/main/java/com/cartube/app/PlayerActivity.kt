package com.cartube.app

import android.annotation.SuppressLint
import android.app.PictureInPictureParams
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.View
import android.view.WindowManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.support.v4.media.session.PlaybackStateCompat
import androidx.appcompat.app.AppCompatActivity
import java.io.ByteArrayInputStream

/**
 * Full-screen WebView that loads YouTube's TV interface (youtube.com/tv),
 * which is designed for remote-control / D-pad navigation — exactly what
 * car head units and their rotary/touch controls provide.
 *
 * The WebView is kept alive across configuration changes and the video
 * plays in fullscreen via WebChromeClient's custom view support.
 */
class PlayerActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_URL = "extra_url"

        fun start(context: Context, url: String) {
            val intent = Intent(context, PlayerActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                putExtra(EXTRA_URL, url)
            }
            context.startActivity(intent)
        }
    }

    private lateinit var webView: WebView
    private var customView: View? = null
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null
    private var originalSystemUiVisibility: Int = 0

    // Ad-shield script loaded from assets (injected on every page load).
    private val adShieldJs: String by lazy {
        try {
            assets.open("adshield.js").bufferedReader().use { it.readText() }
        } catch (_: Exception) {
            ""
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Keep the screen on while parked and watching.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        webView = WebView(this)
        setContentView(webView)

        configureWebView(webView)

        val url = intent?.getStringExtra(EXTRA_URL) ?: "https://m.youtube.com"
        if (savedInstanceState != null) {
            webView.restoreState(savedInstanceState)
        } else {
            webView.loadUrl(url)
        }
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        // singleTask: a new tap (from the car launcher or home screen) arrives
        // here when this activity already exists — load the requested URL.
        val url = intent?.getStringExtra(EXTRA_URL) ?: return
        if (::webView.isInitialized && url.isNotBlank()) {
            webView.loadUrl(url)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun configureWebView(webView: WebView) {
        // Persist cookies to disk so logins survive app restarts.
        val cookieManager = android.webkit.CookieManager.getInstance()
        cookieManager.setAcceptCookie(true)
        cookieManager.setAcceptThirdPartyCookies(webView, true)

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            mediaPlaybackRequiresUserGesture = false
            loadWithOverviewMode = true
            useWideViewPort = true
            cacheMode = WebSettings.LOAD_DEFAULT
            userAgentString =
                "Mozilla/5.0 (Linux; Android 13; SM-X710) AppleWebKit/537.36 " +
                    "(KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
        }
        // NOTE: no explicit layer type — forcing LAYER_TYPE_HARDWARE on a
        // WebView that plays video causes black-frame glitches on some devices.

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
            ): Boolean {
                val url = request?.url ?: return false
                val host = url.host?.lowercase() ?: return false

                // Keep YouTube AND Google sign-in inside the WebView —
                // the login cookies must land in this WebView's cookie store.
                val allowed = host.endsWith("youtube.com") ||
                    host.endsWith("youtube-nocookie.com") ||
                    host.endsWith("googlevideo.com") ||
                    host.endsWith("google.com") ||
                    host.endsWith("accounts.google.com") ||
                    host.endsWith("gstatic.com") ||
                    host.endsWith("googleapis.com") ||
                    host.endsWith("appsflyer.com") ||
                    host == "google.com"

                if (allowed) {
                    return false // load in WebView
                }
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, url))
                } catch (_: Exception) {
                    // No browser available; ignore.
                }
                return true // handled externally
            }

            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?
            ): WebResourceResponse? {
                // Network-level ad/tracker blocking (Brave-style shields).
                val url = request?.url?.toString() ?: return null
                if (AdBlocker.isBlocked(url)) {
                    return WebResourceResponse(
                        "text/plain",
                        "utf-8",
                        ByteArrayInputStream(ByteArray(0))
                    )
                }
                return null
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                // Page-level shield: hide ad containers + auto-skip video ads.
                view?.evaluateJavascript(adShieldJs, null)
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                // Fullscreen video requested by the page.
                if (customView != null) {
                    callback.onCustomViewHidden()
                    return
                }
                customView = view
                customViewCallback = callback
                originalSystemUiVisibility = window.decorView.systemUiVisibility
                setContentView(view)
                hideSystemUi()
            }

            override fun onHideCustomView() {
                customView?.let {
                    it.visibility = View.GONE
                    setContentView(webView)
                    customView = null
                    window.decorView.systemUiVisibility = originalSystemUiVisibility
                    customViewCallback?.onCustomViewHidden()
                    customViewCallback = null
                }
            }
        }
    }

    private fun hideSystemUi() {
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE
    }

    override fun onResume() {
        super.onResume()
        webView.onResume()
        // Request audio focus so other media apps pause when video starts.
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audioManager.requestAudioFocus(null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN)
        // Tell Android Auto the video is live (clears the endless "buffering" card).
        CarMediaService.publishPlaybackState(PlaybackStateCompat.STATE_PLAYING)
    }

    override fun onPause() {
        // Flush cookies to disk so the YouTube login survives app restarts.
        android.webkit.CookieManager.getInstance().flush()
        webView.onPause()
        CarMediaService.publishPlaybackState(PlaybackStateCompat.STATE_PAUSED)
        super.onPause()
    }

    override fun onBackPressed() {
        when {
            customView != null -> {
                // Exit fullscreen video first.
                customViewCallback?.onCustomViewHidden()
                setContentView(webView)
                customView = null
            }
            webView.canGoBack() -> webView.goBack()
            else -> super.onBackPressed()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        webView.saveState(outState)
    }

    override fun onDestroy() {
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audioManager.abandonAudioFocus(null)
        webView.destroy()
        CarMediaService.publishPlaybackState(PlaybackStateCompat.STATE_STOPPED)
        super.onDestroy()
    }
}
