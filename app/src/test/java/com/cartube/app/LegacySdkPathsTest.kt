package com.cartube.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.Config

/**
 * Runs on SDK 27 to cover the pre-P (API < 28) code paths that cannot
 * execute on the main SDK-34 test profile:
 *  - UpdateChecker.currentVersionCode's deprecated versionCode branch
 *  - CarMediaService.launchPlayer's plain startActivity branch (pre-U)
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [27])
class LegacySdkPathsTest {

    @Test
    fun `currentVersionCode uses deprecated versionCode below API 28`() {
        val activity = Robolectric.buildActivity(HomeActivity::class.java).setup().get()
        val method = UpdateChecker::class.java.getDeclaredMethod(
            "currentVersionCode", android.app.Activity::class.java
        )
        method.isAccessible = true
        val code = method.invoke(UpdateChecker, activity) as Int
        assertEquals(10, code)
    }

    @Test
    fun `launchPlayer uses plain startActivity below API 34`() {
        val service = Robolectric.buildService(CarMediaService::class.java).create().get()
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        service.sessionCallbackForTest().onPlayFromMediaId("youtube", null)
        val shadowApp = org.robolectric.Shadows.shadowOf(app)
        val started = shadowApp.nextStartedActivity
        assertNotNull(started)
        assertEquals("https://m.youtube.com", started.getStringExtra(PlayerActivity.EXTRA_URL))
    }
}
