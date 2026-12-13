package com.cartube.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OttCatalogTest {

    @Test
    fun `catalog is not empty`() {
        assertTrue(OttCatalog.services.isNotEmpty())
    }

    @Test
    fun `youtube is the first service`() {
        assertEquals("youtube", OttCatalog.services.first().id)
        assertEquals("YouTube", OttCatalog.services.first().name)
        assertEquals("https://m.youtube.com", OttCatalog.services.first().url)
    }

    @Test
    fun `all services have unique ids`() {
        val ids = OttCatalog.services.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test
    fun `all services have non-blank name url and color`() {
        OttCatalog.services.forEach { service ->
            assertTrue("blank name: ${service.id}", service.name.isNotBlank())
            assertTrue("blank url: ${service.id}", service.url.isNotBlank())
            assertTrue("blank color: ${service.id}", service.colorHex.isNotBlank())
        }
    }

    @Test
    fun `all urls are https`() {
        OttCatalog.services.forEach { service ->
            assertTrue("non-https url: ${service.id}", service.url.startsWith("https://"))
        }
    }

    @Test
    fun `all colors are parseable hex`() {
        OttCatalog.services.forEach { service ->
            try {
                android.graphics.Color.parseColor(service.colorHex)
            } catch (e: Exception) {
                throw AssertionError("unparseable color '${service.colorHex}' for ${service.id}")
            }
        }
    }

    @Test
    fun `drm services are flagged`() {
        val drmIds = OttCatalog.services.filter { it.usesDrm }.map { it.id }
        assertTrue("netflix" in drmIds)
        assertTrue("primevideo" in drmIds)
        assertTrue("youtube" !in drmIds)
    }
}
