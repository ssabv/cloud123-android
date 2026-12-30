package com.cloud123.app.ui.medialib

import com.cloud123.app.data.lumen.lumenImage
import java.net.SocketTimeoutException
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PosterFailuresTest {
    @Test fun onlyMissingOrUndecodablePostersLoseTheirSavedLookup() {
        fun http(code: Int) = coil.network.HttpException(
            Response.Builder().request(Request.Builder().url("https://example.invalid/cover.jpg").build())
                .protocol(Protocol.HTTP_1_1).code(code).message("test").build(),
        )
        assertFalse(isPosterInvalid(SocketTimeoutException()))
        assertFalse(isPosterInvalid(http(429)))
        assertFalse(isPosterInvalid(http(503)))
        assertFalse(isPosterInvalid(http(504)))
        assertTrue(isPosterInvalid(http(404)))
        assertTrue(isPosterInvalid(http(410)))
        assertTrue(isPosterInvalid(IllegalStateException("decode")))
    }

    @Test fun detailsUseTheSameBackdropOrderAndFallBackToTheWallPoster() {
        val posters = listOf("https://img.wg4k.com/w500/cover.webp", "https://img.wg4k.com/w342/cover.webp")
        assertEquals(
            listOf("https://img.wg4k.com/w780/view.webp", "https://img.wg4k.com/w1280/view.webp") + posters,
            detailBackgrounds("b:view.jpg", "p:cover.jpg", ::lumenImage),
        )
        assertEquals(posters, detailBackgrounds("", "p:cover.jpg", ::lumenImage))
        assertEquals(
            "https://image.tmdb.org/t/p/w780/scene.jpg",
            detailBackgrounds("/scene.jpg", "/poster.jpg", ::lumenImage).first(),
        )
    }

    @Test fun badPostersAndLookupsAreSuppressedUntilRefreshOrExpiry() {
        var time = 0L
        val failures = PosterFailures { time }
        failures.record("original")
        failures.record("tmdb:1")
        time = 299_999L
        assertTrue(failures.blocked("original"))
        assertTrue(failures.blocked("tmdb:1"))
        assertFalse(failures.blocked("replacement"))
        time++
        assertFalse(failures.blocked("original"))
        failures.record("original")
        failures.clear()
        assertFalse(failures.blocked("original"))
    }
}
