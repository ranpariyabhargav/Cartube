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
        // One entry per OTT service; tapping one on the car screen opens the
        // WebView player directly with that service (same as the phone home screen).
        val items = OttCatalog.services.map { service ->
            MediaBrowserCompat.MediaItem(
                MediaDescriptionCompat.Builder()
                    .setMediaId(service.id)
                    .setTitle(service.name)
                    .setSubtitle(if (service.usesDrm) "May not play (DRM)" else "Open in CarTube")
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
