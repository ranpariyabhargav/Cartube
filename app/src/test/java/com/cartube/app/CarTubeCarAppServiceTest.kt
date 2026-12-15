package com.cartube.app

import androidx.car.app.HandshakeInfo
import androidx.car.app.OnDoneCallback
import androidx.car.app.ScreenManager
import androidx.car.app.model.Action
import androidx.car.app.model.SearchTemplate
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.car.app.serialization.Bundleable
import androidx.car.app.testing.TestCarContext
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CarTubeCarAppServiceTest {

    @Test
    fun `service creates host validator and session`() {
        val controller = Robolectric.buildService(CarTubeCarAppService::class.java)
        val service = controller.create().get()
        assertNotNull(service.createHostValidator())
        val session = service.onCreateSession()
        assertNotNull(session)
        controller.destroy()
    }

    @Test
    fun `CarBrowserScreen builds valid NavigationTemplate with 4 actions and PAN map action at API 5`() {
        val carContext = TestCarContext.createCarContext(ApplicationProvider.getApplicationContext())
        carContext.updateHandshakeInfo(HandshakeInfo("com.google.android.projection.gearhead", 5))
        val screen = CarBrowserScreen(carContext)

        val template = screen.onGetTemplate()
        assertTrue(template is NavigationTemplate)
        val nav = template as NavigationTemplate

        val actions = nav.actionStrip?.actions.orEmpty()
        assertEquals(4, actions.size)
        assertEquals(
            listOf("Back", "YouTube", "Search", "Reload"),
            actions.map { it.title?.toString() }
        )

        val mapActions = nav.mapActionStrip?.actions
        assertNotNull(mapActions)
        assertEquals(1, mapActions!!.size)
        assertEquals(Action.TYPE_PAN, mapActions.first().type)
    }

    @Test
    fun `CarBrowserScreen builds valid NavigationTemplate before handshake and at API 1`() {
        val carContext = TestCarContext.createCarContext(ApplicationProvider.getApplicationContext())
        val screen = CarBrowserScreen(carContext)
        val nav = screen.onGetTemplate() as NavigationTemplate
        assertEquals(4, nav.actionStrip?.actions?.size)
        assertNull(nav.mapActionStrip)
    }

    @Test
    fun `CarBrowserScreen Search action pushes CarSearchScreen and search updates query`() {
        val carContext = TestCarContext.createCarContext(ApplicationProvider.getApplicationContext())
        carContext.updateHandshakeInfo(HandshakeInfo("com.google.android.projection.gearhead", 5))
        val screenManager = carContext.getCarService(ScreenManager::class.java)
        val screen = CarBrowserScreen(carContext)
        screenManager.push(screen)
        screen.dispatchLifecycleEvent(androidx.lifecycle.Lifecycle.Event.ON_CREATE)
        screen.dispatchLifecycleEvent(androidx.lifecycle.Lifecycle.Event.ON_START)
        screen.dispatchLifecycleEvent(androidx.lifecycle.Lifecycle.Event.ON_RESUME)

        val nav = screen.onGetTemplate() as NavigationTemplate
        val searchAction = nav.actionStrip!!.actions.first { it.title?.toString() == "Search" }
        searchAction.onClickDelegate!!.sendClick(NoopOnDoneCallback)
        val pushed = screenManager.top
        assertTrue(pushed is CarSearchScreen)
        pushed.dispatchLifecycleEvent(androidx.lifecycle.Lifecycle.Event.ON_CREATE)
        pushed.dispatchLifecycleEvent(androidx.lifecycle.Lifecycle.Event.ON_START)
        pushed.dispatchLifecycleEvent(androidx.lifecycle.Lifecycle.Event.ON_RESUME)

        val searchTemplate = pushed.onGetTemplate() as SearchTemplate
        searchTemplate.searchCallbackDelegate.sendSearchSubmitted("lofi beats", NoopOnDoneCallback)
        assertTrue(screenManager.top === screen)
    }

    @Test
    fun `CarBrowserScreen surface touch callbacks are safe when surface is not attached`() {
        val carContext = TestCarContext.createCarContext(ApplicationProvider.getApplicationContext())
        val screen = CarBrowserScreen(carContext)

        // None of these should throw before onSurfaceAvailable runs.
        screen.onClick(100f, 100f)
        screen.onScroll(0f, 50f)
        screen.onFling(0f, -200f)
    }

    private object NoopOnDoneCallback : OnDoneCallback {
        override fun onSuccess(response: Bundleable?) {}
        override fun onFailure(response: Bundleable) {}
    }
}
