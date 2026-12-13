package com.cartube.app

import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.support.v4.media.MediaBrowserCompat
import android.support.v4.media.MediaDescriptionCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import androidx.media.MediaBrowserServiceCompat

/**
 * The MediaBrowserService is what makes CarTube appear on the Android Auto
 * launcher screen. Android Auto connects to this service, lists the "channels"
 * we expose, and when the user taps one it invokes the media session callback
 * (onPlayFromMediaId) — NOT an activity launch. The callback below opens the
 * WebView player and updates the playback state so AA doesn't hang on
 * "Connecting…".
 *
 * NOTE: Android Auto only shows media apps that declare the media intent filter
 * and the automotive_app_desc metadata (see AndroidManifest.xml).
 */
class CarMediaService : MediaBrowserServiceCompat() {

    companion object {
        const val ROOT_ID = "cartube_root"

        // Shared so PlayerActivity can report PLAYING/PAUSED back to Android Auto
        // (the WebView, not the service, knows when video actually plays).
        @Volatile
        internal var activeSession: MediaSessionCompat? = null

        /** Builds and publishes a playback state with the standard action set. */
        fun publishPlaybackState(state: Int) {
            activeSession?.setPlaybackState(
                PlaybackStateCompat.Builder()
                    .setActions(
                        PlaybackStateCompat.ACTION_PLAY or
                            PlaybackStateCompat.ACTION_PLAY_FROM_MEDIA_ID or
                            PlaybackStateCompat.ACTION_PLAY_PAUSE or
                            PlaybackStateCompat.ACTION_PAUSE or
                            PlaybackStateCompat.ACTION_STOP
                    )
                    .setState(state, 0, 1f)
                    .build()
            )
        }
    }

    private lateinit var mediaSession: MediaSessionCompat

    /** Test-only access to the session callback. */
    internal fun sessionCallbackForTest(): MediaSessionCompat.Callback = SessionCallback()

    override fun onCreate() {
        super.onCreate()
        val sessionActivity = PendingIntent.getActivity(
            this,
            1,
            Intent(this, PlayerActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                putExtra(PlayerActivity.EXTRA_URL, OttCatalog.services.first().url)
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        mediaSession = MediaSessionCompat(this, "CarTubeSession")
        activeSession = mediaSession
        mediaSession.apply {
            setCallback(SessionCallback())
            // Lets AA open the player when the user taps the now-playing card —
            // the sanctioned launch path for media app UIs.
            setSessionActivity(sessionActivity)
            // Show the app name on the AA now-playing card.
            setMetadata(
                android.support.v4.media.MediaMetadataCompat.Builder()
                    .putString(
                        android.support.v4.media.MediaMetadataCompat.METADATA_KEY_TITLE,
                        "CarTube"
                    )
                    .build()
            )
            // Idle state; real playback state is not tracked (the WebView plays the video).
            publishPlaybackState(PlaybackStateCompat.STATE_NONE)
            isActive = true
        }
        sessionToken = mediaSession.sessionToken
    }

    /**
     * Handles taps from the Android Auto launcher. AA sends play commands to
     * the media session; without this callback the session never responds and
     * AA shows "Configuring/Connecting…" until it errors out.
     */
    private inner class SessionCallback : MediaSessionCompat.Callback() {
        override fun onPlayFromMediaId(mediaId: String, extras: Bundle?) {
            val service = OttCatalog.services.firstOrNull { it.id == mediaId }
                ?: OttCatalog.services.first() // fall back to YouTube
            // Publish state BEFORE launching: AA may validate the session state
            // while the activity launch is processed.
            publishPlaybackState(PlaybackStateCompat.STATE_BUFFERING)
            launchPlayer(service.url)
        }

        override fun onPlay() {
            // No item chosen yet (e.g. "play" from the AA now-playing card):
            // open YouTube by default.
            publishPlaybackState(PlaybackStateCompat.STATE_BUFFERING)
            launchPlayer(OttCatalog.services.first().url)
        }

        override fun onPause() {
            publishPlaybackState(PlaybackStateCompat.STATE_PAUSED)
        }

        override fun onStop() {
            publishPlaybackState(PlaybackStateCompat.STATE_STOPPED)
        }
    }

    /**
     * Opens PlayerActivity from this background service. On Android 14+
     * plain startActivity() from the background is blocked, so we send a
     * PendingIntent with the documented background-activity-start opt-in.
     */
    private fun launchPlayer(url: String) {
        val intent = Intent(this, PlayerActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra(PlayerActivity.EXTRA_URL, url)
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val options = ActivityOptions.makeBasic()
                    .setPendingIntentBackgroundActivityStartMode(
                        ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                    )
                val pendingIntent = PendingIntent.getActivity(
                    this,
                    0,
                    intent,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                    options.toBundle()
                )
                pendingIntent.send()
            } else {
                startActivity(intent)
            }
        } catch (_: Exception) {
            // Launch refused (e.g. OEM restriction); AA stays on its own UI.
        }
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
        activeSession = null
        super.onDestroy()
    }
}
