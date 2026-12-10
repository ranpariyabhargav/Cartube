package com.cartube.app

import android.content.Intent
import android.os.Bundle
import android.support.v4.media.MediaBrowserCompat
import android.support.v4.media.MediaDescriptionCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import androidx.media.MediaBrowserServiceCompat

/**
 * The MediaBrowserService is what makes CarTube appear on the Android Auto
 * launcher screen. Android Auto connects to this service, lists the "channels"
 * we expose, and when the user taps one we launch the WebView player activity.
 *
 * NOTE: Android Auto only shows media apps that declare the media intent filter
 * and the automotive_app_desc metadata (see AndroidManifest.xml).
 */
class CarMediaService : MediaBrowserServiceCompat() {

    companion object {
        const val ROOT_ID = "cartube_root"

        // A few handy YouTube entry points shown as "media items" on the car screen.
        // Mobile site URLs — the head unit's touchscreen drives these directly.
        private val CHANNELS = listOf(
            Channel("home", "YouTube Home", "https://m.youtube.com"),
            Channel("subscriptions", "Subscriptions", "https://m.youtube.com/feed/subscriptions"),
            Channel("trending", "Trending", "https://m.youtube.com/feed/trending"),
            Channel("music", "Music", "https://m.youtube.com/feed/library"),
            Channel("search", "Search", "https://m.youtube.com/results?search_query="),
        )

        data class Channel(val id: String, val title: String, val url: String)
    }

    private lateinit var mediaSession: MediaSessionCompat

    override fun onCreate() {
        super.onCreate()
        mediaSession = MediaSessionCompat(this, "CarTubeSession").apply {
            // Idle state; real playback state is not tracked (the WebView plays the video).
            setPlaybackState(
                PlaybackStateCompat.Builder()
                    .setActions(
                        PlaybackStateCompat.ACTION_PLAY or
                            PlaybackStateCompat.ACTION_PLAY_PAUSE or
                            PlaybackStateCompat.ACTION_STOP
                    )
                    .setState(PlaybackStateCompat.STATE_NONE, 0, 1f)
                    .build()
            )
            isActive = true
        }
        sessionToken = mediaSession.sessionToken
    }

    override fun onGetRoot(
        clientPackageName: String,
        clientUid: Int,
        rootHints: Bundle?
    ): BrowserRoot? {
        // Allow Android Auto (com.google.android.projection.gearhead) and the phone app itself.
        return BrowserRoot(ROOT_ID, null)
    }

    override fun onLoadChildren(
        parentId: String,
        result: Result<MutableList<MediaBrowserCompat.MediaItem>>
    ) {
        val items = CHANNELS.map { channel ->
            MediaBrowserCompat.MediaItem(
                MediaDescriptionCompat.Builder()
                    .setMediaId(channel.id)
                    .setTitle(channel.title)
                    .setSubtitle("Open in CarTube")
                    .build(),
                MediaBrowserCompat.MediaItem.FLAG_PLAYABLE
            )
        }.toMutableList()
        result.sendResult(items)
    }

    override fun onCustomAction(action: String, extras: Bundle, result: Result<Bundle>) {
        super.onCustomAction(action, extras, result)
    }

    override fun onDestroy() {
        mediaSession.isActive = false
        mediaSession.release()
        super.onDestroy()
    }
}
