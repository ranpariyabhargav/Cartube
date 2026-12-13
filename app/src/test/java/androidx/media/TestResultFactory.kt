package androidx.media

import android.os.Bundle

/**
 * Test helper: MediaBrowserServiceCompat.Result's constructor is package-private,
 * so this factory (declared in androidx.media) lets tests capture onLoadChildren
 * results without binding a real MediaBrowser.
 */
object TestResultFactory {

    fun <T> create(onResult: (T?) -> Unit): MediaBrowserServiceCompat.Result<T> {
        return object : MediaBrowserServiceCompat.Result<T>(null) {
            override fun sendResult(result: T?) {
                onResult(result)
            }

            override fun sendError(error: Bundle?) {
                // Swallow: the default impl forwards to the binder, which is
                // unavailable in Robolectric.
            }
        }
    }
}
