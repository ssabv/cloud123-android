package com.cloud123.app.ui.medialib

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PosterFailuresTest {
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
