package com.cartube.app

import android.net.Uri
import android.webkit.WebResourceRequest

/** Minimal WebResourceRequest fake for WebViewClient callback tests. */
class FakeWebResourceRequest(private val url: String) : WebResourceRequest {
    override fun getUrl(): Uri = Uri.parse(url)
    override fun isForMainFrame(): Boolean = true
    override fun isRedirect(): Boolean = false
    override fun hasGesture(): Boolean = false
    override fun getMethod(): String = "GET"
    override fun getRequestHeaders(): MutableMap<String, String> = mutableMapOf()
}
