package com.cartube.app

import android.app.Presentation
import android.content.Context
import android.content.Intent
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.widget.FrameLayout
import androidx.annotation.DrawableRes
import androidx.annotation.OptIn
import androidx.car.app.AppManager
import androidx.car.app.CarAppService
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.SurfaceCallback
import androidx.car.app.SurfaceContainer
import androidx.car.app.annotations.ExperimentalCarApi
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.CarIcon
import androidx.car.app.model.SearchTemplate
import androidx.car.app.model.Template
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.car.app.validation.HostValidator
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import java.net.URLEncoder

/**
 * Android Auto Car App Service that renders CarTube's YouTube WebView directly
 * onto the car's head unit display using a [NavigationTemplate] surface backed
 * by a [VirtualDisplay] and [Presentation].
 */
class CarTubeCarAppService : CarAppService() {

    override fun createHostValidator(): HostValidator = HostValidator.ALLOW_ALL_HOSTS_VALIDATOR

    override fun onCreateSession(): Session = CarTubeSession()
}

class CarTubeSession : Session() {
    override fun onCreateScreen(intent: Intent): Screen = CarBrowserScreen(carContext)
}

class CarBrowserScreen(carContext: CarContext) :
    Screen(carContext),
    SurfaceCallback,
    DefaultLifecycleObserver {

    companion object {
        private const val TAG = "CarBrowserScreen"
        private const val HOME_URL = "https://m.youtube.com"
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val adShieldJs: String by lazy { CarTubeWebViewHelper.loadAdShieldJs(carContext) }

    private var virtualDisplay: VirtualDisplay? = null
    private var presentation: CarWebPresentation? = null
    private var currentUrl: String = HOME_URL
    private var audioFocusRequest: AudioFocusRequest? = null

    init {
        lifecycle.addObserver(this)
    }

    override fun onCreate(owner: LifecycleOwner) {
        try {
            carContext.getCarService(AppManager::class.java).setSurfaceCallback(this)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to register SurfaceCallback", e)
        }
    }

    override fun onDestroy(owner: LifecycleOwner) {
        try {
            carContext.getCarService(AppManager::class.java).setSurfaceCallback(null)
        } catch (_: Exception) {
        }
        teardownSurface()
        abandonMediaAudioFocus()
    }

    private fun iconAction(
        @DrawableRes iconRes: Int,
        title: String,
        onClick: () -> Unit
    ): Action {
        val icon = CarIcon.Builder(IconCompat.createWithResource(carContext, iconRes)).build()
        return Action.Builder()
            .setIcon(icon)
            .setTitle(title)
            .setOnClickListener(onClick)
            .build()
    }

    override fun onGetTemplate(): Template {
        val actionStrip = ActionStrip.Builder()
            .addAction(
                iconAction(R.drawable.ic_car_back, "Back") {
                    mainHandler.post { presentation?.goBack() }
                }
            )
            .addAction(
                iconAction(R.drawable.ic_car_home, "YouTube") {
                    loadUrl(HOME_URL)
                }
            )
            .addAction(
                iconAction(R.drawable.ic_car_search, "Search") {
                    screenManager.push(
                        CarSearchScreen(carContext) { query ->
                            val encoded = URLEncoder.encode(query, "UTF-8")
                            loadUrl("https://m.youtube.com/results?search_query=$encoded")
                        }
                    )
                }
            )
            .addAction(
                iconAction(R.drawable.ic_car_refresh, "Reload") {
                    mainHandler.post { presentation?.reload() }
                }
            )
            .build()

        val builder = NavigationTemplate.Builder()
            .setActionStrip(actionStrip)

        // Action.PAN is required by Android Auto so SurfaceCallback receives
        // onClick/onScroll/onFling touch events (hidden automatically on touchscreens).
        val carApiLevel = runCatching { carContext.carAppApiLevel }.getOrDefault(1)
        if (carApiLevel >= 2) {
            builder.setMapActionStrip(
                ActionStrip.Builder()
                    .addAction(Action.PAN)
                    .build()
            )
        }

        return builder.build()
    }

    override fun onSurfaceAvailable(surfaceContainer: SurfaceContainer) {
        mainHandler.post {
            setupSurface(surfaceContainer)
        }
    }

    override fun onSurfaceDestroyed(surfaceContainer: SurfaceContainer) {
        mainHandler.post {
            teardownSurface()
        }
    }

    override fun onClick(x: Float, y: Float) {
        Log.i(TAG, "Surface onClick($x, $y)")
        mainHandler.post {
            presentation?.dispatchTap(x, y)
        }
    }

    override fun onScroll(distanceX: Float, distanceY: Float) {
        Log.d(TAG, "Surface onScroll($distanceX, $distanceY)")
        mainHandler.post {
            presentation?.scrollBy(distanceX, distanceY)
        }
    }

    override fun onFling(velocityX: Float, velocityY: Float) {
        Log.d(TAG, "Surface onFling($velocityX, $velocityY)")
        mainHandler.post {
            presentation?.flingScroll(velocityX, velocityY)
        }
    }

    private fun loadUrl(url: String) {
        currentUrl = url
        mainHandler.post {
            presentation?.loadUrl(url)
        }
    }

    private fun setupSurface(surfaceContainer: SurfaceContainer) {
        val surface = surfaceContainer.surface
        val width = surfaceContainer.width
        val height = surfaceContainer.height
        if (surface == null || width <= 0 || height <= 0) {
            Log.w(TAG, "Ignoring invalid surface: surface=$surface ${width}x$height")
            return
        }
        val dpi = if (surfaceContainer.dpi > 0) surfaceContainer.dpi else 160

        teardownSurface()

        try {
            val displayManager =
                carContext.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
            val flags = DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION or
                DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY
            val vd = displayManager.createVirtualDisplay(
                "CarTubeCarDisplay",
                width,
                height,
                dpi,
                surface,
                flags
            )
            virtualDisplay = vd

            val pres = CarWebPresentation(
                outerContext = carContext,
                display = vd.display,
                initialUrl = currentUrl,
                adShieldJs = adShieldJs,
                onUrlChanged = { url ->
                    if (!url.isNullOrBlank()) {
                        currentUrl = url
                    }
                }
            )
            pres.show()
            presentation = pres
            requestMediaAudioFocus()
            Log.i(TAG, "Car surface ready: ${width}x$height @ ${dpi}dpi")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to create VirtualDisplay/Presentation", e)
            teardownSurface()
        }
    }

    private fun teardownSurface() {
        presentation?.let { pres ->
            currentUrl = pres.currentUrlOrDefault(currentUrl)
            try {
                CookieManager.getInstance().flush()
            } catch (_: Exception) {
            }
            try {
                pres.releaseWebView()
                pres.dismiss()
            } catch (_: Exception) {
            }
        }
        presentation = null

        virtualDisplay?.let { vd ->
            try {
                vd.release()
            } catch (_: Exception) {
            }
        }
        virtualDisplay = null
    }

    private fun requestMediaAudioFocus() {
        val audioManager = carContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (audioFocusRequest == null) {
                audioFocusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                            .build()
                    )
                    .build()
            }
            audioFocusRequest?.let { audioManager.requestAudioFocus(it) }
        } else {
            @Suppress("DEPRECATION")
            audioManager.requestAudioFocus(null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN)
        }
    }

    private fun abandonMediaAudioFocus() {
        val audioManager = carContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audioFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
            audioFocusRequest = null
        } else {
            @Suppress("DEPRECATION")
            audioManager.abandonAudioFocus(null)
        }
    }
}

/**
 * Native Android Auto SearchTemplate screen for typing/voice searching YouTube
 * on the car display.
 */
class CarSearchScreen(
    carContext: CarContext,
    private val onSearch: (String) -> Unit
) : Screen(carContext) {

    @OptIn(ExperimentalCarApi::class)
    override fun onGetTemplate(): Template {
        return SearchTemplate.Builder(
            object : SearchTemplate.SearchCallback {
                override fun onSearchTextChanged(searchText: String) {}

                override fun onSearchSubmitted(searchText: String) {
                    val trimmed = searchText.trim()
                    if (trimmed.isNotEmpty()) {
                        onSearch(trimmed)
                    }
                    screenManager.pop()
                }
            }
        )
            .setHeaderAction(Action.BACK)
            .setSearchHint("Search YouTube")
            .setShowKeyboardByDefault(true)
            .build()
    }
}

/**
 * Presentation window rendered onto the Android Auto [VirtualDisplay].
 */
private class CarWebPresentation(
    outerContext: Context,
    display: android.view.Display,
    private val initialUrl: String,
    private val adShieldJs: String,
    private val onUrlChanged: (String?) -> Unit
) : Presentation(outerContext, display, android.R.style.Theme_Black_NoTitleBar_Fullscreen) {

    private lateinit var rootContainer: FrameLayout
    private lateinit var webView: WebView
    private var customView: View? = null
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window?.addFlags(WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED)

        rootContainer = FrameLayout(context)
        webView = WebView(context)
        rootContainer.addView(
            webView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        setContentView(rootContainer)

        CarTubeWebViewHelper.configure(
            context = context,
            webView = webView,
            adShieldJs = adShieldJs,
            onExternalUrl = { /* Keep navigation confined to the car presentation */ },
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
                }
            },
            onHideCustomView = { exitFullscreen() },
            onPageChanged = onUrlChanged,
        )

        webView.onResume()
        webView.loadUrl(initialUrl)
    }

    fun loadUrl(url: String) {
        if (::webView.isInitialized) {
            exitFullscreen()
            webView.loadUrl(url)
        }
    }

    fun reload() {
        if (::webView.isInitialized) {
            webView.reload()
        }
    }

    fun goBack() {
        if (customView != null) {
            exitFullscreen()
            return
        }
        if (!::webView.isInitialized) return
        webView.evaluateJavascript(
            "(function(){ if (document.fullscreenElement) { document.exitFullscreen(); return 'exited'; } return 'none'; })()"
        ) { result ->
            if (result != "\"exited\"" && webView.canGoBack()) {
                webView.goBack()
            }
        }
    }

    fun dispatchTap(x: Float, y: Float) {
        if (!::rootContainer.isInitialized) return
        val downTime = SystemClock.uptimeMillis()
        dispatchTouchAction(downTime, downTime, MotionEvent.ACTION_DOWN, x, y)
        rootContainer.postDelayed({
            if (!::rootContainer.isInitialized) return@postDelayed
            dispatchTouchAction(downTime, SystemClock.uptimeMillis(), MotionEvent.ACTION_UP, x, y)
        }, 45L)
    }

    private fun dispatchTouchAction(
        downTime: Long,
        eventTime: Long,
        action: Int,
        x: Float,
        y: Float
    ) {
        val properties = arrayOf(
            MotionEvent.PointerProperties().apply {
                id = 0
                toolType = MotionEvent.TOOL_TYPE_FINGER
            }
        )
        val coords = arrayOf(
            MotionEvent.PointerCoords().apply {
                this.x = x
                this.y = y
                pressure = if (action == MotionEvent.ACTION_UP) 0f else 1f
                size = 1f
            }
        )
        val event = MotionEvent.obtain(
            downTime,
            eventTime,
            action,
            1,
            properties,
            coords,
            0,
            0,
            1f,
            1f,
            0,
            0,
            InputDevice.SOURCE_TOUCHSCREEN,
            0
        )
        try {
            rootContainer.dispatchTouchEvent(event)
        } finally {
            event.recycle()
        }
    }

    fun scrollBy(distanceX: Float, distanceY: Float) {
        if (!::webView.isInitialized) return
        val dx = distanceX.toInt()
        val dy = distanceY.toInt()
        webView.scrollBy(dx, dy)
        // Mobile YouTube occasionally scrolls inside a nested container rather
        // than WebView's outer scroll; nudge window/document scroll as fallback.
        if (webView.scrollY == 0 && dy != 0) {
            webView.evaluateJavascript("window.scrollBy($dx, $dy);", null)
        }
    }

    fun flingScroll(velocityX: Float, velocityY: Float) {
        if (::webView.isInitialized) {
            webView.flingScroll((-velocityX).toInt(), (-velocityY).toInt())
        }
    }

    fun currentUrlOrDefault(fallback: String): String {
        return if (::webView.isInitialized) webView.url ?: fallback else fallback
    }

    fun releaseWebView() {
        if (::webView.isInitialized) {
            exitFullscreen()
            webView.stopLoading()
            webView.onPause()
            webView.destroy()
        }
    }

    private fun exitFullscreen() {
        customView?.let { view ->
            rootContainer.removeView(view)
            webView.visibility = View.VISIBLE
            customView = null
            customViewCallback?.onCustomViewHidden()
            customViewCallback = null
        }
    }
}
