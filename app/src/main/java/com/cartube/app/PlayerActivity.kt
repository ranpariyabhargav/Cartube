package com.cartube.app

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.support.v4.media.session.PlaybackStateCompat
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.widget.FrameLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/**
 * Full-screen phone WebView that loads YouTube (or an OTT catalog service)
 * with touch-first tablet layout and the built-in ad shield.
 *
 * Uses an overlay [FrameLayout] for WebChromeClient fullscreen video so the
 * underlying [WebView] stays attached to the window tree and never drops its
 * video surface during fullscreen transitions.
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

    private lateinit var rootContainer: FrameLayout
    private lateinit var webView: WebView
    private var customView: View? = null
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null
    private var audioFocusRequest: AudioFocusRequest? = null

    // Ad-shield script loaded from assets (injected on every page load).
    private val adShieldJs: String by lazy {
        CarTubeWebViewHelper.loadAdShieldJs(this)
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Keep the screen on while parked and watching.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        rootContainer = FrameLayout(this)
        webView = WebView(this)
        rootContainer.addView(
            webView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        setContentView(rootContainer)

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

    private fun configureWebView(webView: WebView) {
        CarTubeWebViewHelper.configure(
            context = this,
            webView = webView,
            adShieldJs = adShieldJs,
            onExternalUrl = { uri ->
                try {
                    startActivity(CarTubeWebViewHelper.buildExternalViewIntent(uri))
                } catch (_: Exception) {
                    // No browser available; ignore.
                }
            },
            onShowCustomView = { view, callback ->
                if (customView != null) {
                    callback.onCustomViewHidden()
                } else {
                    customView = view
                    customViewCallback = callback
                    webView.visibility = View.GONE
                    rootContainer.addView(
                        view,
                        FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    )
                    hideSystemUi()
                }
            },
            onHideCustomView = { exitFullscreen() },
        )
    }

    private fun exitFullscreen() {
        customView?.let { view ->
            rootContainer.removeView(view)
            webView.visibility = View.VISIBLE
            customView = null
            showSystemUi()
            customViewCallback?.onCustomViewHidden()
            customViewCallback = null
        }
    }

    private fun hideSystemUi() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, rootContainer).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    private fun showSystemUi() {
        WindowCompat.setDecorFitsSystemWindows(window, true)
        WindowInsetsControllerCompat(window, rootContainer)
            .show(WindowInsetsCompat.Type.systemBars())
    }

    override fun onResume() {
        super.onResume()
        webView.onResume()
        requestMediaAudioFocus()
        CarMediaService.publishPlaybackState(PlaybackStateCompat.STATE_PLAYING)
    }

    override fun onPause() {
        CookieManager.getInstance().flush()
        webView.onPause()
        CarMediaService.publishPlaybackState(PlaybackStateCompat.STATE_PAUSED)
        super.onPause()
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        when {
            customView != null -> exitFullscreen()
            webView.canGoBack() -> webView.goBack()
            else -> super.onBackPressed()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        webView.saveState(outState)
    }

    override fun onDestroy() {
        abandonMediaAudioFocus()
        webView.destroy()
        CarMediaService.publishPlaybackState(PlaybackStateCompat.STATE_STOPPED)
        super.onDestroy()
    }

    private fun requestMediaAudioFocus() {
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                        .build()
                )
                .build()
            audioFocusRequest = request
            audioManager.requestAudioFocus(request)
        } else {
            @Suppress("DEPRECATION")
            audioManager.requestAudioFocus(null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN)
        }
    }

    private fun abandonMediaAudioFocus() {
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audioFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
            audioFocusRequest = null
        } else {
            @Suppress("DEPRECATION")
            audioManager.abandonAudioFocus(null)
        }
    }
}
