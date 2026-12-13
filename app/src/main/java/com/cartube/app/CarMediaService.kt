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
        private const val TAG = "CarMediaService"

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
                            PlaybackStateCompat.ACTION_PLAY_FROM_SEARCH or
                            PlaybackStateCompat.ACTION_PREPARE or
                            PlaybackStateCompat.ACTION_PREPARE_FROM_MEDIA_ID or
                            PlaybackStateCompat.ACTION_PREPARE_FROM_SEARCH or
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
     *
     * Newer Android Auto versions use the "prepare" flow: tapping a media item
     * calls onPrepareFromMediaId (NOT onPlayFromMediaId), then expects the app
     * to start playback. Both families are implemented here and share one path.
     */
    private inner class SessionCallback : MediaSessionCompat.Callback() {

        private fun openService(mediaId: String?) {
            val service = OttCatalog.services.firstOrNull { it.id == mediaId }
                ?: OttCatalog.services.first() // fall back to YouTube
            // Publish state BEFORE launching: AA may validate the session state
            // while the activity launch is processed.
            publishPlaybackState(PlaybackStateCompat.STATE_BUFFERING)
            launchPlayer(service.url)
        }

        override fun onPlayFromMediaId(mediaId: String, extras: Bundle?) {
            openService(mediaId)
        }

        override fun onPrepareFromMediaId(mediaId: String, extras: Bundle?) {
            openService(mediaId)
        }

        override fun onPlay() {
            // No item chosen yet (e.g. "play" from the AA now-playing card):
            // open YouTube by default.
            openService(null)
        }

        override fun onPrepare() {
            openService(null)
        }

        override fun onPlayFromSearch(query: String?, extras: Bundle?) {
            // Voice/keyboard search: open YouTube (no per-video search backend).
            openService(null)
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
            android.util.Log.i(TAG, "Player launch sent for $url")
        } catch (e: Exception) {
            // Launch refused (e.g. OEM restriction). Surface it: a silent
            // failure here is exactly what AA reports as "Could not load
            // your selection".
            android.util.Log.e(TAG, "Player launch BLOCKED for $url", e)
            showLaunchFailedNotification()
        }
    }

    /** Visible fallback when the player could not be launched from the background. */
    private fun showLaunchFailedNotification() {
        val manager = getSystemService(android.app.NotificationManager::class.java) ?: return
        val channel = android.app.NotificationChannel(
            "launch_fallback", "Playback issues",
            android.app.NotificationManager.IMPORTANCE_HIGH
        )
        manager.createNotificationChannel(channel)
        val openAppIntent = PendingIntent.getActivity(
            this, 2,
            Intent(this, HomeActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification = android.app.Notification.Builder(this, channel.id)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("CarTube could not start")
            .setContentText("Tap to open CarTube, then pick a service.")
            .setContentIntent(openAppIntent)
            .setAutoCancel(true)
            .build()
        try {
            manager.notify(1001, notification)
        } catch (_: Exception) {
            // Notifications need POST_NOTIFICATIONS on 13+; nothing else we can do.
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
        // Android Auto's documented content hierarchy: the root's children must
        // be BROWSABLE categories; PLAYABLE items live one level deeper.
        // Returning playable items directly under the root makes AA fail with
        // "Could not load your selection".
        val items: List<MediaBrowserCompat.MediaItem> = when (parentId) {
            ROOT_ID -> categories()
            else -> playableChildren(parentId)
        }
        result.sendResult(items.toMutableList())
    }

    /** Root-level browsable categories (kept to four, per the AA guide). */
    private fun categories(): List<MediaBrowserCompat.MediaItem> {
        data class Category(val id: String, val title: String, val serviceIds: List<String>)

        val freeIds = OttCatalog.services.filter { !it.usesDrm && it.id != "youtube" && it.id != "jiotv" }
            .map { it.id }
        val premiumIds = OttCatalog.services.filter { it.usesDrm }.map { it.id }
        val liveTvIds = OttCatalog.services.filter { it.id == "jiotv" }.map { it.id }

        val all = listOf(
            Category("cat_youtube", "YouTube", listOf("youtube")),
            Category("cat_livetv", "Live TV", liveTvIds),
            Category("cat_free", "Free streaming", freeIds),
            Category("cat_premium", "Premium (DRM)", premiumIds)
        )
        return all.map { category ->
            MediaBrowserCompat.MediaItem(
                MediaDescriptionCompat.Builder()
                    .setMediaId(category.id)
                    .setTitle(category.title)
                    .setDescription("${category.serviceIds.size} services")
                    .build(),
                MediaBrowserCompat.MediaItem.FLAG_BROWSABLE
            )
        }
    }

    /** Playable leaves inside a category; unknown ids yield an empty list. */
    private fun playableChildren(categoryId: String): List<MediaBrowserCompat.MediaItem> {
        val servicesInCategory = when (categoryId) {
            "cat_youtube" -> OttCatalog.services.filter { it.id == "youtube" }
            "cat_livetv" -> OttCatalog.services.filter { it.id == "jiotv" }
            "cat_free" -> OttCatalog.services.filter { !it.usesDrm && it.id != "youtube" && it.id != "jiotv" }
            "cat_premium" -> OttCatalog.services.filter { it.usesDrm }
            else -> emptyList()
        }
        return servicesInCategory.map { service ->
            MediaBrowserCompat.MediaItem(
                MediaDescriptionCompat.Builder()
                    .setMediaId(service.id)
                    .setTitle("Open ${service.name}")
                    .setSubtitle(if (service.usesDrm) "May not play (DRM)" else "Plays in CarTube")
                    .build(),
                MediaBrowserCompat.MediaItem.FLAG_PLAYABLE
            )
        }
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
