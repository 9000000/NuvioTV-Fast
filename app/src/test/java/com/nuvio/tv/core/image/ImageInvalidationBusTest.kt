package com.nuvio.tv.core.image

import org.junit.Assert.assertEquals
import org.junit.Test

class ImageInvalidationBusTest {

    @Test
    fun `versionFor increments only the invalidated URL`() {
        val urlA = "https://example.com/poster-pr1-a-${System.nanoTime()}.jpg"
        val urlB = "https://example.com/poster-pr1-b-${System.nanoTime()}.jpg"

        val initialA = ImageInvalidationBus.versionFor(urlA)
        val initialB = ImageInvalidationBus.versionFor(urlB)

        ImageInvalidationBus.notifyInvalidated(urlA)

        assertEquals(initialA + 1, ImageInvalidationBus.versionFor(urlA))
        assertEquals(initialB, ImageInvalidationBus.versionFor(urlB))
    }
}
