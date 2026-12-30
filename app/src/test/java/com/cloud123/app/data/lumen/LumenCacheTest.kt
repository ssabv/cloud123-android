package com.cloud123.app.data.lumen

import com.cloud123.app.data.LibraryFile
import com.cloud123.app.data.SharedLinkFile
import com.cloud123.app.data.SharedLinkRef
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

internal class LumenCacheTest {
    @get:Rule val temp = TemporaryFolder()
    private val entry = parseLumenIndex(
        """[{"id":"tmdb-tv-1","titleZh":"测试剧","mediaType":"tv","posterUrl":"p:cover","share":{"url":"https://private.invalid/"}}]""".toByteArray(),
    ).single()

    @Test fun restoresOnlyTheActiveSessionsDisplayDataAndEtag() = runBlocking {
        val dir = temp.newFolder()
        var valid = true
        val first = LumenCache(dir) { valid }
        val detail = entry.copy(credits = "导演", specs = "两集")
        first.saveIndex(LumenIndex(listOf(entry), "revision", false))
        first.saveDetail(detail)
        val restored = LumenCache(dir) { valid }
        assertEquals("revision", restored.index(false)?.etag)
        assertEquals(entry, restored.index(false)?.entries?.single())
        assertNull(restored.index(true))
        assertEquals(detail, restored.detail(entry.id))
        assertNull(restored.detail("../../other"))
        assertNull(LumenCache(temp.newFolder()) { true }.index(false))
        assertFalse(dir.walk().filter { it.isFile }.any { "private.invalid" in it.readText() })
        valid = false
        assertNull(restored.index(false))
        assertNull(restored.detail(entry.id))
        LumenCache.discard(dir)
        first.saveDetail(detail)
        assertFalse(dir.exists())
    }

    @Test fun restoredPostersBelongToTheSameSessionAndOriginalArtwork() = runBlocking {
        val dir = temp.newFolder()
        var active = true
        val cache = LumenCache(dir) { active }
        val missing = entry.copy(id = "other", item = entry.item.copy(posterPath = ""))
        val paths = mapOf(entry.posterKey() to "/fallback.jpg", missing.posterKey() to "/found.jpg")
        cache.savePosters(paths)
        val restored = LumenCache(dir) { active }
        assertEquals(paths, restored.posters())
        assertTrue(LumenCache(temp.newFolder()) { true }.posters().isEmpty())
        val newCover = entry.copy(item = entry.item.copy(posterPath = "p:new"))
        val rematched = entry.copy(item = entry.item.copy(tmdbId = 8))
        assertNull(restored.posters()[newCover.posterKey()])
        assertNull(restored.posters()[rematched.posterKey()])
        restored.savePosters(paths - entry.posterKey())
        assertEquals(mapOf(missing.posterKey() to "/found.jpg"), cache.posters())
        active = false
        assertTrue(restored.posters().isEmpty())
        LumenCache.discard(dir)
        restored.savePosters(paths)
        assertFalse(dir.exists())
    }

    @Test fun posterCacheIsBoundedAndIgnoresInvalidPathsAndCorruptFiles() = runBlocking {
        val dir = temp.newFolder()
        val cache = LumenCache(dir) { true }
        val paths = linkedMapOf("tmdb:broken" to "../invalid", "tmdb:external" to "https://private.invalid/")
        repeat(MAX_LUMEN_POSTERS + 1) { paths["tmdb:$it"] = "/poster$it.jpg" }
        cache.savePosters(paths)
        val restored = cache.posters()
        assertEquals(MAX_LUMEN_POSTERS, restored.size)
        assertFalse(restored.containsKey("tmdb:external"))
        assertFalse(restored.containsKey("tmdb:broken"))
        val file = dir.resolve("posters.json")
        assertFalse(file.readText().contains("private.invalid"))
        file.writeText("{")
        assertTrue(cache.posters().isEmpty())
        cache.savePosters(mapOf(entry.posterKey() to "/ok.jpg"))
        assertEquals("/ok.jpg", cache.posters()[entry.posterKey()])
    }

    @Test fun indexFreshnessSurvivesRestartAndOnlyRevalidationExtendsIt() = runBlocking {
        val dir = temp.newFolder()
        val cache = LumenCache(dir) { true }
        val checked = 1_800_000_000_000L
        cache.saveIndex(LumenIndex(listOf(entry), "revision", false))
        cache.markIndexChecked(checked)
        val cold = LumenCache(dir) { true }
        assertEquals("revision", cold.index(false)?.etag)
        assertTrue(isLumenIndexFresh(cold.indexCheckedAt(), checked + 300_000L))
        assertFalse(isLumenIndexFresh(cold.indexCheckedAt(), checked + 300_001L))
        assertFalse(isLumenIndexFresh(cold.indexCheckedAt(), checked - 1))
        assertFalse(isLumenIndexFresh(0, checked))
        cold.markIndexChecked(checked + 360_000L)
        assertTrue(isLumenIndexFresh(cache.indexCheckedAt(), checked + 400_000L))
        assertEquals("revision", cache.index(false)?.etag)
    }

    @Test fun cachedLabelsNeverSupplyPlaybackCredentialsOrSelectAReplacedFile() = runBlocking {
        val dir = temp.newFolder()
        val cache = LumenCache(dir) { true }
        val row = LibraryFile("10", "S01E02.mkv", "private-etag", "", 42, 1, 2)
        val original = SharedLinkFile("10", "private-name", false, row.size, row.etag, "private-node", "https://private.invalid/")
        val selection = LumenSelection(entry, SharedLinkRef("private-key", "private-code"), listOf(row), listOf(original))
        cache.saveEpisodes(selection)
        val label = cache.episodes(entry.id).single()
        assertEquals("", label.etag)
        assertFalse(dir.walk().filter { it.isFile }.any { "private" in it.readText() })
        assertSame(row, selection.matchEpisode(label))
        assertNull(selection.matchEpisode(label.copy(id = "99")))
        assertNull(selection.matchEpisode(label.copy(size = 1)))
        assertNull(selection.matchEpisode(label.copy(name = "different")))
    }

    @Test fun damagedDataIsAMissAndCanBeReplaced() = runBlocking {
        val dir = temp.newFolder()
        val cache = LumenCache(dir) { true }
        cache.saveIndex(LumenIndex(listOf(entry, entry), "duplicate", false))
        assertNull(cache.index(false))
        val row = LibraryFile("1", "S01E01.mkv", "", "", 42, 1, 1)
        cache.saveEpisodes(LumenSelection(entry, SharedLinkRef("key", ""), listOf(row, row), emptyList()))
        assertTrue(cache.episodes(entry.id).isEmpty())
        cache.saveIndex(LumenIndex(listOf(entry), "old", false))
        dir.resolve("index.json").writeText("{")
        assertNull(cache.index(false))
        cache.saveIndex(LumenIndex(listOf(entry), "new", false))
        assertEquals("new", cache.index(false)?.etag)
    }
}
