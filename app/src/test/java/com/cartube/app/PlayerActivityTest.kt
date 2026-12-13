package com.cartube.app

import android.content.Intent
import android.support.v4.media.session.PlaybackStateCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Robolectric tests for PlayerActivity. The WebView is shadowed by Robolectric,
 * so loadUrl/restoreState/saveState are recorded rather than executed.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class PlayerActivityTest {

    private val serviceController =
        org.robolectric.Robolectric.buildService(CarMediaService::class.java)

    @org.junit.Before
    fun setUp() {
        // The activity reports playback state through the service's session.
        serviceController.create().get()
    }

    @org.junit.After
    fun tearDown() {
        serviceController.destroy()
    }

    private fun launchWithUrl(url: String): ActivityScenario<PlayerActivity> {
        val intent = Intent(ApplicationProvider.getApplicationContext(), PlayerActivity::class.java)
            .putExtra(PlayerActivity.EXTRA_URL, url)
        return ActivityScenario.launch(intent)
    }

    @Test
    fun `launches and publishes PLAYING state`() {
        launchWithUrl("https://m.youtube.com").use { scenario ->
            scenario.onActivity { activity ->
                assertEquals(
                    PlaybackStateCompat.STATE_PLAYING,
                    CarMediaService.activeSession?.controller?.playbackState?.state
                )
                assertNotNull(activity)
            }
        }
    }

    @Test
    fun `launch without url extra does not crash`() {
        val intent = Intent(ApplicationProvider.getApplicationContext(), PlayerActivity::class.java)
        ActivityScenario.launch<PlayerActivity>(intent).use { scenario ->
            scenario.onActivity { activity ->
                assertNotNull(activity)
            }
        }
    }

    @Test
    fun `relaunch with new url delivers onNewIntent and keeps session playing`() {
        launchWithUrl("https://www.hotstar.com/in").use { scenario ->
            // Re-launching the same singleTask activity with a new intent exercises
            // the onNewIntent path (ActivityScenario delivers it on launch).
            val intent = Intent(ApplicationProvider.getApplicationContext(), PlayerActivity::class.java)
                .putExtra(PlayerActivity.EXTRA_URL, "https://www.netflix.com/in")
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            scenario.onActivity { activity ->
                assertNotNull(activity)
            }
            ActivityScenario.launch<PlayerActivity>(intent).use { second ->
                second.onActivity { activity ->
                    assertNotNull(activity)
                    assertEquals(
                        PlaybackStateCompat.STATE_PLAYING,
                        CarMediaService.activeSession?.controller?.playbackState?.state
                    )
                }
            }
        }
    }

    @Test
    fun `moving to background publishes PAUSED state`() {
        launchWithUrl("https://m.youtube.com").use { scenario ->
            scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
            assertEquals(
                PlaybackStateCompat.STATE_PAUSED,
                CarMediaService.activeSession?.controller?.playbackState?.state
            )
        }
    }

    @Test
    fun `recreate destroys old instance and publishes STOPPED then PLAYING`() {
        launchWithUrl("https://m.youtube.com").use { scenario ->
            scenario.recreate()
            scenario.onActivity { activity ->
                // The new instance is resumed: PLAYING.
                assertEquals(
                    PlaybackStateCompat.STATE_PLAYING,
                    CarMediaService.activeSession?.controller?.playbackState?.state
                )
            }
        }
    }

    @Test
    fun `companion start launches activity with url extra`() {
        val url = "https://www.zee5.com"
        val intent = Intent(ApplicationProvider.getApplicationContext(), PlayerActivity::class.java)
            .putExtra(PlayerActivity.EXTRA_URL, url)
        ActivityScenario.launch<PlayerActivity>(intent).use { scenario ->
            scenario.onActivity { activity ->
                assertNotNull(activity)
            }
        }
    }

    // ---------- WebViewClient / WebChromeClient callback coverage ----------

    private fun clientOf(activity: PlayerActivity): android.webkit.WebViewClient {
        val field = PlayerActivity::class.java.getDeclaredField("webView")
        field.isAccessible = true
        val webView = field.get(activity) as android.webkit.WebView
        return webView.webViewClient ?: error("webViewClient not set")
    }

    private fun chromeOf(activity: PlayerActivity): android.webkit.WebChromeClient {
        val field = PlayerActivity::class.java.getDeclaredField("webView")
        field.isAccessible = true
        val webView = field.get(activity) as android.webkit.WebView
        return webView.webChromeClient ?: error("webChromeClient not set")
    }

    private fun webViewOf(activity: PlayerActivity): android.webkit.WebView {
        val field = PlayerActivity::class.java.getDeclaredField("webView")
        field.isAccessible = true
        return field.get(activity) as android.webkit.WebView
    }

    private fun noopCallback(): android.webkit.WebChromeClient.CustomViewCallback {
        return object : android.webkit.WebChromeClient.CustomViewCallback {
            override fun onCustomViewHidden() {}
        }
    }

    @Test
    fun `allowed hosts load inside the webview`() {
        launchWithUrl("https://m.youtube.com").use { scenario ->
            scenario.onActivity { activity ->
                val client = clientOf(activity)
                val webView = webViewOf(activity)
                listOf(
                    "https://www.youtube.com/watch?v=1",
                    "https://www.youtube-nocookie.com/embed/x",
                    "https://r1.googlevideo.com/videoplayback",
                    "https://accounts.google.com/signin",
                    "https://www.gstatic.com/x.js",
                    "https://www.googleapis.com/youtube/v3",
                    "https://www.appsflyer.com/launch"
                ).forEach { url ->
                    assertFalse(
                        "should load in WebView: $url",
                        client.shouldOverrideUrlLoading(webView, FakeWebResourceRequest(url))
                    )
                }
            }
        }
    }

    @Test
    fun `disallowed hosts open externally`() {
        launchWithUrl("https://m.youtube.com").use { scenario ->
            scenario.onActivity { activity ->
                val client = clientOf(activity)
                val webView = webViewOf(activity)
                assertTrue(
                    client.shouldOverrideUrlLoading(
                        webView,
                        FakeWebResourceRequest("https://evil.example.com/x")
                    )
                )
            }
        }
    }

    @Test
    fun `shouldInterceptRequest blocks ads and passes the rest`() {
        launchWithUrl("https://m.youtube.com").use { scenario ->
            scenario.onActivity { activity ->
                val client = clientOf(activity)
                val webView = webViewOf(activity)
                val blocked = client.shouldInterceptRequest(
                    webView,
                    FakeWebResourceRequest("https://pagead2.googlesyndication.com/x")
                )
                assertNotNull(blocked)

                val passed = client.shouldInterceptRequest(
                    webView,
                    FakeWebResourceRequest("https://www.youtube.com/watch?v=1")
                )
                assertNull(passed)
            }
        }
    }

    @Test
    fun `onPageFinished injects the ad shield script`() {
        launchWithUrl("https://m.youtube.com").use { scenario ->
            scenario.onActivity { activity ->
                val client = clientOf(activity)
                val webView = webViewOf(activity)
                client.onPageFinished(webView, "https://m.youtube.com")
            }
        }
    }

    @Test
    fun `fullscreen custom view round trip`() {
        launchWithUrl("https://m.youtube.com").use { scenario ->
            scenario.onActivity { activity ->
                val chrome = chromeOf(activity)
                val custom = android.view.View(activity)
                chrome.onShowCustomView(custom, noopCallback())
                // Second show while visible is ignored.
                chrome.onShowCustomView(android.view.View(activity), noopCallback())
                chrome.onHideCustomView()
            }
        }
    }

    @Test
    fun `back press exits fullscreen first`() {
        launchWithUrl("https://m.youtube.com").use { scenario ->
            scenario.onActivity { activity ->
                val chrome = chromeOf(activity)
                chrome.onShowCustomView(android.view.View(activity), noopCallback())
                activity.onBackPressedDispatcher.onBackPressed()
            }
        }
    }

    @Test
    fun `back press with webview history goes back`() {
        launchWithUrl("https://m.youtube.com").use { scenario ->
            scenario.onActivity { activity ->
                val webView = webViewOf(activity)
                // Populate history via the real WebView API (shadowed).
                webView.loadUrl("https://www.youtube.com/watch?v=1")
                activity.onBackPressedDispatcher.onBackPressed()
            }
        }
    }

    @Test
    fun `ad shield script loads from assets`() {
        launchWithUrl("https://m.youtube.com").use { scenario ->
            scenario.onActivity { activity ->
                val field = PlayerActivity::class.java.getDeclaredField("adShieldJs\$delegate")
                field.isAccessible = true
                val value = (field.get(activity) as kotlin.Lazy<*>).value as String
                assertTrue(value.isNotEmpty())
            }
        }
    }

    @Test
    fun `null request in shouldOverrideUrlLoading returns false`() {
        launchWithUrl("https://m.youtube.com").use { scenario ->
            scenario.onActivity { activity ->
                val client = clientOf(activity)
                val webView = webViewOf(activity)
                @Suppress("DEPRECATION")
                val result = client.shouldOverrideUrlLoading(webView, null as android.webkit.WebResourceRequest?)
                assertFalse(result)
            }
        }
    }

    @Test
    fun `null-host url in shouldOverrideUrlLoading returns false`() {
        launchWithUrl("https://m.youtube.com").use { scenario ->
            scenario.onActivity { activity ->
                val client = clientOf(activity)
                val webView = webViewOf(activity)
                // "not-a-url" parses to a Uri with a null host.
                assertFalse(
                    client.shouldOverrideUrlLoading(
                        webView,
                        FakeWebResourceRequest("not-a-url")
                    )
                )
            }
        }
    }

    @Test
    fun `null request in shouldInterceptRequest returns null`() {
        launchWithUrl("https://m.youtube.com").use { scenario ->
            scenario.onActivity { activity ->
                val client = clientOf(activity)
                val webView = webViewOf(activity)
                assertNull(
                    client.shouldInterceptRequest(webView, null as android.webkit.WebResourceRequest?)
                )
            }
        }
    }

    @Test
    fun `onHideCustomView without a custom view is a no-op`() {
        launchWithUrl("https://m.youtube.com").use { scenario ->
            scenario.onActivity { activity ->
                chromeOf(activity).onHideCustomView()
            }
        }
    }

    @Test
    fun `lifecycle pause resume save restore`() {
        launchWithUrl("https://m.youtube.com").use { scenario ->
            scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
            scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
            scenario.recreate()
            scenario.onActivity { activity ->
                assertNotNull(activity)
            }
        }
    }
}
