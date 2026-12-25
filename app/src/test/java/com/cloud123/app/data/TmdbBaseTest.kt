package com.cloud123.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class TmdbBaseTest {
    @Test fun normalize() {
        assertEquals("", TmdbApi.normalizeBase("  "))
        assertEquals("https://example.com/3", TmdbApi.normalizeBase("example.com"))
        assertEquals("https://example.com/3", TmdbApi.normalizeBase("https://example.com/3/"))
        assertEquals("https://example.com:8443/api/3", TmdbApi.normalizeBase("https://EXAMPLE.com:8443/api/"))
    }

    @Test fun onlyConfirmedHttpsOriginsCanPrecedeTheOfficialServers() {
        val official = listOf("https://api.tmdb.org/3", "https://api.themoviedb.org/3")
        assertEquals(official, TmdbApi.bases(""))
        assertEquals(official, TmdbApi.bases(official.first()))
        assertEquals(listOf("https://example.com/3") + official, TmdbApi.bases("example.com"))
        for (invalid in listOf(
            "http://192.168.1.2:8080", "https://", "https:///host", "https://a@host",
            "https://host/3?x=1", "https://host/3#path", "https://two words", "file:///3",
        )) {
            assertThrows(IllegalArgumentException::class.java) { TmdbApi.normalizeBase(invalid) }
            assertEquals(official, TmdbApi.bases(invalid))
        }
    }
}
