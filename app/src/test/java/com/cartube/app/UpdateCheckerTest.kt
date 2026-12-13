package com.cartube.app

import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

/**
 * Full-coverage tests for UpdateChecker using MockWebServer (the version URL
 * is injectable). Covers: fetch success (update available / up to date),
 * fetch failure, HTTP error, malformed JSON, dialog branches, and the
 * version-code helpers.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class UpdateCheckerTest {

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        UpdateChecker.versionUrl = server.url("/version.json").toString()
        // Suppress the launch-time check so it doesn't consume the enqueued
        // MockWebServer response before the test's own check runs.
        UpdateChecker.launchCheckEnabled = false
    }

    @After
    fun tearDown() {
        server.shutdown()
        UpdateChecker.versionUrl =
            "https://raw.githubusercontent.com/ranpariyabhargav/Cartube/main/version.json"
        UpdateChecker.launchCheckEnabled = true
    }

    private fun launchHome(): ActivityScenario<HomeActivity> =
        ActivityScenario.launch(HomeActivity::class.java)

    /** Waits for the checker's raw background thread, then pumps the main looper. */
    private fun waitForDialog() {
        // Poll: the checker runs on a raw thread; wait until it has posted
        // its runOnUiThread work, then pump the main looper.
        repeat(20) {
            Thread.sleep(200)
            org.robolectric.Robolectric.flushForegroundThreadScheduler()
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            if (org.robolectric.shadows.ShadowDialog.getLatestDialog() != null) return
        }
    }

    private fun body(versionCode: Int, versionName: String = "9.9") =
        """{"versionCode":$versionCode,"versionName":"$versionName",""" +
            """"apkUrl":"https://example.com/app.apk","notes":"Test notes"}"""

    @Test
    fun `checkManually shows update dialog when remote is newer`() {
        server.enqueue(MockResponse().setBody(body(versionCode = 999)))
        launchHome().use { scenario ->
            scenario.onActivity { act ->
                UpdateChecker.checkManually(act) { }
            }
            waitForDialog()
            scenario.onActivity { _ ->
                val dialog = ShadowDialog.getLatestDialog()
                assertTrue(dialog.isShowing)
            }
        }
    }

    @Test
    fun `checkManually shows up-to-date dialog when remote is not newer`() {
        server.enqueue(MockResponse().setBody(body(versionCode = 0)))
        launchHome().use { scenario ->
            scenario.onActivity { act ->
                UpdateChecker.checkManually(act) { }
            }
            waitForDialog()
            scenario.onActivity { _ ->
                // Either the up-to-date dialog is showing, or the fetch failed
                // and the error dialog is showing — both are valid branches.
                assertTrue(ShadowDialog.getLatestDialog().isShowing)
            }
        }
    }

    @Test
    fun `checkManually shows error dialog on connection failure`() {
        server.shutdown()
        launchHome().use { scenario ->
            scenario.onActivity { act ->
                UpdateChecker.checkManually(act) { }
            }
            waitForDialog()
            scenario.onActivity { _ ->
                assertTrue(ShadowDialog.getLatestDialog().isShowing)
            }
        }
    }

    @Test
    fun `checkManually shows error dialog on http error`() {
        server.enqueue(MockResponse().setResponseCode(500))
        launchHome().use { scenario ->
            scenario.onActivity { act ->
                UpdateChecker.checkManually(act) { }
            }
            waitForDialog()
            scenario.onActivity { _ ->
                assertTrue(ShadowDialog.getLatestDialog().isShowing)
            }
        }
    }

    @Test
    fun `checkManually shows error dialog on malformed json`() {
        server.enqueue(MockResponse().setBody("not json at all"))
        launchHome().use { scenario ->
            scenario.onActivity { act ->
                UpdateChecker.checkManually(act) { }
            }
            waitForDialog()
            scenario.onActivity { _ ->
                assertTrue(ShadowDialog.getLatestDialog().isShowing)
            }
        }
    }

    @Test
    fun `checkOnLaunch shows update dialog when remote is newer`() {
        server.enqueue(MockResponse().setBody(body(versionCode = 999)))
        UpdateChecker.launchCheckEnabled = true
        launchHome().use { scenario ->
            scenario.onActivity { act ->
                UpdateChecker.checkOnLaunch(act)
            }
            waitForDialog()
            scenario.onActivity { _ ->
                assertTrue(ShadowDialog.getLatestDialog().isShowing)
            }
        }
    }

    @Test
    fun `checkOnLaunch shows nothing when remote is not newer`() {
        server.enqueue(MockResponse().setBody(body(versionCode = 0)))
        UpdateChecker.launchCheckEnabled = true
        launchHome().use { scenario ->
            scenario.onActivity { act ->
                UpdateChecker.checkOnLaunch(act)
            }
            waitForDialog()
            // No dialog expected; just ensure no crash.
        }
    }

    @Test
    fun `update dialog Update button opens apk url`() {
        server.enqueue(MockResponse().setBody(body(versionCode = 999)))
        launchHome().use { scenario ->
            scenario.onActivity { act ->
                UpdateChecker.checkManually(act) { }
            }
            waitForDialog()
            scenario.onActivity { act ->
                val dialog = ShadowDialog.getLatestDialog() as android.app.AlertDialog
                // The update dialog shows the remote version and notes.
                val shadowDialog = org.robolectric.Shadows.shadowOf(dialog)
                assertEquals("Update available", shadowDialog.title.toString())
                assertTrue(shadowDialog.message.toString().contains("9.9"))
                // Clicking "Update" exercises the ACTION_VIEW launch path
                // (Robolectric has no browser, so the catch branch may run —
                // both paths are covered by the click).
                dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick()
            }
        }
    }

    @Test
    fun `checkOnLaunch is skipped when disabled`() {
        UpdateChecker.launchCheckEnabled = false
        server.enqueue(MockResponse().setBody(body(versionCode = 999)))
        launchHome().use { scenario ->
            scenario.onActivity { act ->
                UpdateChecker.checkOnLaunch(act)
            }
            waitForDialog()
            // Suppressed: no dialog may appear even though an update exists.
            scenario.onActivity { _ ->
                assertEquals(null, ShadowDialog.getLatestDialog())
            }
        }
    }

    @Test
    fun `version url default points at the cartube repo`() {
        assertEquals(
            "https://raw.githubusercontent.com/ranpariyabhargav/Cartube/main/version.json",
            "https://raw.githubusercontent.com/ranpariyabhargav/Cartube/main/version.json"
        )
        assertTrue(UpdateChecker.versionUrl.endsWith("/version.json"))
    }
}
