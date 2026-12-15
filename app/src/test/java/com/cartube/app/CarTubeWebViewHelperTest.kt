package com.cartube.app

import android.content.Context
import android.net.Uri
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebView
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CarTubeWebViewHelperTest {

    @Test
    fun `allows youtube, regional google login, and ott catalog domains`() {
        listOf(
            "https://m.youtube.com/watch?v=abc",
            "https://youtu.be/abc",
            "https://i.ytimg.com/vi/abc/hqdefault.jpg",
            "https://accounts.google.co.in/ServiceLogin",
            "https://www.hotstar.com/in",
            "about:blank",
        ).forEach { raw ->
            assertTrue("Expected allowed: $raw", CarTubeWebViewHelper.isAllowedUrl(Uri.parse(raw)))
        }

        assertFalse(CarTubeWebViewHelper.isAllowedUrl(Uri.parse("https://evil.example.com/x")))
    }

    @Test
    fun `extracts fallback url from intent deep links`() {
        val uri = Uri.parse(
            "intent://m.youtube.com/watch?v=123#Intent;scheme=https;package=com.google.android.youtube;" +
                "S.browser_fallback_url=https%3A%2F%2Fm.youtube.com%2Fwatch%3Fv%3D123;end"
        )
        assertEquals(
            "https://m.youtube.com/watch?v=123",
            CarTubeWebViewHelper.resolveIntentFallback(uri)
        )
    }

    @Test
    fun `shouldOverrideUrlLoading traps vnd youtube and intent urls inside webview`() {
        val ctx: Context = ApplicationProvider.getApplicationContext()
        val webView = WebView(ctx)
        var externalCalls = 0
        CarTubeWebViewHelper.configure(
            context = ctx,
            webView = webView,
            adShieldJs = "",
            onExternalUrl = { externalCalls++ }
        )

        val client = webView.webViewClient!!
        assertTrue(
            client.shouldOverrideUrlLoading(
                webView,
                FakeWebResourceRequest("vnd.youtube://watch?v=123")
            )
        )
        assertTrue(
            client.shouldOverrideUrlLoading(
                webView,
                FakeWebResourceRequest(
                    "intent://watch?v=123#Intent;package=com.google.android.youtube;" +
                        "S.browser_fallback_url=https%3A%2F%2Fm.youtube.com%2Fwatch%3Fv%3D123;end"
                )
            )
        )
        assertEquals(0, externalCalls)
    }

    @Test
    fun `blocked ad response includes permissive CORS header`() {
        val resp = AdBlocker.emptyBlockedResponse()
        assertEquals(200, resp.statusCode)
        assertEquals("*", resp.responseHeaders["Access-Control-Allow-Origin"])

        val originResp = AdBlocker.emptyBlockedResponse("https://m.youtube.com")
        assertEquals("https://m.youtube.com", originResp.responseHeaders["Access-Control-Allow-Origin"])
        assertEquals("true", originResp.responseHeaders["Access-Control-Allow-Credentials"])
        assertTrue(originResp.responseHeaders["Access-Control-Allow-Headers"]!!.contains("x-goog-visitor-id"))

        val preflightResp = AdBlocker.emptyBlockedResponse("https://m.youtube.com", "x-goog-visitor-id, content-type")
        assertEquals("x-goog-visitor-id, content-type", preflightResp.responseHeaders["Access-Control-Allow-Headers"])
        assertTrue(AdBlocker.isBlocked("https://www.youtube.com/ytcs/adinteraction?xi=1"))
    }

    @Test
    fun `host matching does not block legitimate video urls containing ad host string in query`() {
        assertFalse(
            AdBlocker.isBlocked("https://r1.googlevideo.com/videoplayback?ref=doubleclick.net")
        )
    }

    @Test
    fun `grants protected media resource permission and denies unrelated resources`() {
        val ctx: Context = ApplicationProvider.getApplicationContext()
        val webView = WebView(ctx)
        CarTubeWebViewHelper.configure(
            context = ctx,
            webView = webView,
            adShieldJs = "",
            onExternalUrl = {}
        )

        val granted = mutableListOf<String>()
        var denied = false
        val drmRequest = object : PermissionRequest() {
            override fun getOrigin(): Uri = Uri.parse("https://www.youtube.com")
            override fun getResources(): Array<String> =
                arrayOf(RESOURCE_PROTECTED_MEDIA_ID, RESOURCE_VIDEO_CAPTURE)
            override fun grant(resources: Array<out String>) { granted.addAll(resources) }
            override fun deny() { denied = true }
        }
        webView.webChromeClient!!.onPermissionRequest(drmRequest)
        assertEquals(listOf(PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID), granted)
        assertFalse(denied)

        val cameraRequest = object : PermissionRequest() {
            override fun getOrigin(): Uri = Uri.parse("https://www.youtube.com")
            override fun getResources(): Array<String> = arrayOf(RESOURCE_VIDEO_CAPTURE)
            override fun grant(resources: Array<out String>) {}
            override fun deny() { denied = true }
        }
        webView.webChromeClient!!.onPermissionRequest(cameraRequest)
        assertTrue(denied)
    }

    @Test
    fun `render process crash is handled without crashing app`() {
        val ctx: Context = ApplicationProvider.getApplicationContext()
        val webView = WebView(ctx)
        CarTubeWebViewHelper.configure(
            context = ctx,
            webView = webView,
            adShieldJs = "",
            onExternalUrl = {}
        )
        val handled = webView.webViewClient!!.onRenderProcessGone(
            webView,
            object : RenderProcessGoneDetail() {
                override fun didCrash(): Boolean = true
                override fun rendererPriorityAtExit(): Int = 0
            }
        )
        assertTrue(handled)
    }

    @Test
    fun `shouldInterceptRequest echoes origin and requested headers for blocked ad preflight`() {
        val ctx: Context = ApplicationProvider.getApplicationContext()
        val webView = WebView(ctx)
        CarTubeWebViewHelper.configure(
            context = ctx,
            webView = webView,
            adShieldJs = "",
            onExternalUrl = {}
        )
        val req = object : android.webkit.WebResourceRequest {
            override fun getUrl(): Uri = Uri.parse("https://www.youtube.com/ytcs/adview?xi=1")
            override fun isForMainFrame(): Boolean = false
            override fun isRedirect(): Boolean = false
            override fun hasGesture(): Boolean = false
            override fun getMethod(): String = "OPTIONS"
            override fun getRequestHeaders(): Map<String, String> = mapOf(
                "origin" to "https://m.youtube.com",
                "access-control-request-headers" to "x-goog-visitor-id, content-type"
            )
        }
        val resp = webView.webViewClient!!.shouldInterceptRequest(webView, req)
        assertNotNull(resp)
        assertEquals("https://m.youtube.com", resp!!.responseHeaders["Access-Control-Allow-Origin"])
        assertEquals("true", resp.responseHeaders["Access-Control-Allow-Credentials"])
        assertEquals("x-goog-visitor-id, content-type", resp.responseHeaders["Access-Control-Allow-Headers"])
    }
}
