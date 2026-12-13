package com.cartube.app

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Handler
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Simple update checker: fetches a small version.json from this repo's raw
 * GitHub URL and compares its versionCode with the installed app's versionCode.
 *
 * version.json format:
 * {
 *   "versionCode": 2,
 *   "versionName": "1.1",
 *   "apkUrl": "https://github.com/ranpariyabhargav/Cartube/raw/main/app/build/outputs/apk/debug/app-debug.apk",
 *   "notes": "What's new..."
 * }
 *
 * To release an update: bump versionCode in app/build.gradle.kts, rebuild,
 * commit the new APK, and update version.json. Users get prompted on next launch.
 */
object UpdateChecker {

    // Raw URL of the version metadata file in this repo.
    private const val DEFAULT_VERSION_URL =
        "https://raw.githubusercontent.com/ranpariyabhargav/Cartube/main/version.json"

    /** Overridable for tests (MockWebServer). */
    internal var versionUrl: String = DEFAULT_VERSION_URL

    /** Set false in tests to suppress the automatic launch-time check. */
    @Volatile
    internal var launchCheckEnabled: Boolean = true

    private data class RemoteVersion(
        val versionCode: Int,
        val versionName: String,
        val apkUrl: String,
        val notes: String
    )

    /**
     * Checks for updates on a background thread; if a newer version exists,
     * shows a dialog with an "Update" button that opens the APK URL in the
     * browser (where the user downloads and installs it).
     */
    fun checkOnLaunch(activity: Activity) {
        if (!launchCheckEnabled) return
        Thread {
            try {
                val remote = fetchVersionInfo() ?: return@Thread
                if (remote.versionCode > currentVersionCode(activity)) {
                    activity.runOnUiThread {
                        showUpdateDialog(activity, remote)
                    }
                }
            } catch (_: Exception) {
                // No internet / repo unreachable — silently skip the check.
            }
        }.start()
    }

    /**
     * Manual check with a human-readable result — used by the ⟳ button on
     * the home screen. If an update is available, the dialog includes an
     * "Update" button that opens the APK download, same as the launch prompt.
     */
    fun checkManually(activity: Activity, onResult: (String) -> Unit) {
        Thread {
            val installed = currentVersionCode(activity)
            val remote = try { fetchVersionInfo() } catch (_: Exception) { null }
            activity.runOnUiThread {
                when {
                    remote == null ->
                        android.app.AlertDialog.Builder(activity)
                            .setTitle("Update check")
                            .setMessage(
                                "Could not reach the update server.\n\n" +
                                    "Check the phone's internet connection."
                            )
                            .setPositiveButton("OK", null)
                            .show()
                    remote.versionCode > installed -> showUpdateDialog(activity, remote)
                    else ->
                        android.app.AlertDialog.Builder(activity)
                            .setTitle("Update check")
                            .setMessage(
                                "You are up to date.\n\n" +
                                    "Installed: v$installed (${versionName(activity)})\n" +
                                    "Latest: v${remote.versionCode} (${remote.versionName})"
                            )
                            .setPositiveButton("OK", null)
                            .show()
                }
            }
        }.start()
    }

    private fun versionName(activity: Activity): String = try {
        activity.packageManager.getPackageInfo(activity.packageName, 0).versionName ?: "?"
    } catch (_: Exception) {
        "?"
    }

    private fun showUpdateDialog(activity: Activity, remote: RemoteVersion) {
        val message = buildString {
            append("Version ${remote.versionName} is available.")
            if (remote.notes.isNotBlank()) {
                append("\n\n")
                append(remote.notes)
            }
        }
        AlertDialog.Builder(activity)
            .setTitle("Update available")
            .setMessage(message)
            .setPositiveButton("Update") { _, _ ->
                try {
                    activity.startActivity(
                        Intent(Intent.ACTION_VIEW, Uri.parse(remote.apkUrl))
                    )
                } catch (_: Exception) {
                    // No browser; ignore.
                }
            }
            .setNegativeButton("Later", null)
            .show()
    }

    private fun fetchVersionInfo(): RemoteVersion? {
        var connection: HttpURLConnection? = null
        return try {
            val url = URL(versionUrl)
            connection = url.openConnection() as HttpURLConnection
            connection.connectTimeout = 8000
            connection.readTimeout = 8000
            connection.requestMethod = "GET"
            if (connection.responseCode != 200) return null

            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            RemoteVersion(
                versionCode = json.optInt("versionCode", 0),
                versionName = json.optString("versionName", ""),
                apkUrl = json.optString("apkUrl", ""),
                notes = json.optString("notes", "")
            )
        } catch (_: Exception) {
            null
        } finally {
            try { connection?.disconnect() } catch (_: Exception) {}
        }
    }

    private fun currentVersionCode(activity: Activity): Int = try {
        val info = activity.packageManager.getPackageInfo(activity.packageName, 0)
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            info.longVersionCode.toInt()
        } else {
            @Suppress("DEPRECATION")
            info.versionCode
        }
    } catch (_: Exception) {
        0
    }
}
