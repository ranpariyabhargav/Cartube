package com.cartube.app

import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.GridView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class HomeActivityTest {

    private fun views(root: View): List<View> {
        val all = mutableListOf(root)
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) all += views(root.getChildAt(i))
        }
        return all
    }

    @Test
    fun `launches without crashing`() {
        ActivityScenario.launch(HomeActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                assertNotNull(activity.window)
            }
        }
    }

    @Test
    fun `grid shows one tile per catalog service`() {
        ActivityScenario.launch(HomeActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val grid = views(activity.window.decorView).filterIsInstance<GridView>().first()
                assertEquals(OttCatalog.services.size, grid.adapter.count)
            }
        }
    }

    @Test
    fun `tapping a tile launches PlayerActivity with the service url`() {
        ActivityScenario.launch(HomeActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val grid = views(activity.window.decorView).filterIsInstance<GridView>().first()
                val tile = grid.adapter.getView(0, null, grid)
                tile.performClick()
            }
            val app = shadowOf(
                androidx.test.core.app.ApplicationProvider
                    .getApplicationContext<android.app.Application>()
            )
            val started = app.nextStartedActivity
            assertEquals(PlayerActivity::class.java.name, started.component?.className)
            assertEquals("https://m.youtube.com", started.getStringExtra(PlayerActivity.EXTRA_URL))
        }
    }

    @Test
    fun `adapter reuses converted tiles`() {
        ActivityScenario.launch(HomeActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val grid = views(activity.window.decorView).filterIsInstance<GridView>().first()
                val first = grid.adapter.getView(0, null, grid)
                val reused = grid.adapter.getView(1, first, grid)
                assertEquals(first, reused)
                // The reused tile now shows the second service.
                val label = views(reused).filterIsInstance<TextView>()
                    .first { it.text == OttCatalog.services[1].name }
                assertNotNull(label)
            }
        }
    }

    @Test
    fun `update button click triggers the update check`() {
        ActivityScenario.launch(HomeActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val updateBtn = views(activity.window.decorView)
                    .filterIsInstance<TextView>()
                    .first { it.text == "⟳" }
                updateBtn.performClick()
            }
            // Toast + background thread; no crash = pass.
            org.robolectric.Robolectric.flushForegroundThreadScheduler()
        }
    }

    @Test
    fun `recreate keeps the grid working`() {
        ActivityScenario.launch(HomeActivity::class.java).use { scenario ->
            scenario.recreate()
            scenario.onActivity { activity ->
                val grid = views(activity.window.decorView).filterIsInstance<GridView>().first()
                assertEquals(OttCatalog.services.size, grid.adapter.count)
            }
        }
    }

    @Test
    fun `version footer shows the app version`() {
        ActivityScenario.launch(HomeActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val footers = views(activity.window.decorView).filterIsInstance<TextView>()
                    .filter { it.text.startsWith("v") }
                assertTrue(footers.isNotEmpty())
            }
        }
    }

    @Test
    fun `adapter getItem and getItemId expose catalog data`() {
        ActivityScenario.launch(HomeActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val grid = views(activity.window.decorView).filterIsInstance<GridView>().first()
                assertEquals(OttCatalog.services[0], grid.adapter.getItem(0))
                assertEquals(0L, grid.adapter.getItemId(0))
                assertEquals(2L, grid.adapter.getItemId(2))
            }
        }
    }

    @Test
    fun `parseColor falls back to dark gray for invalid hex`() {
        ActivityScenario.launch(HomeActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val method = activity.javaClass.getDeclaredMethod("parseColor", String::class.java)
                method.isAccessible = true
                val fallback = method.invoke(activity, "zzz-not-a-color") as Int
                assertEquals(0xFF1E1E1E.toInt(), fallback)
                // Valid colors parse normally.
                val valid = method.invoke(activity, "#FF0000") as Int
                assertEquals(0xFFFF0000.toInt(), valid)
            }
        }
    }
}
