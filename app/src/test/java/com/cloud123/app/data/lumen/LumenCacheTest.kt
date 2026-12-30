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
        cache.saveIndex(LumenIndex(listOf(entry), "old", false))
        dir.resolve("index.json").writeText("{")
        assertNull(cache.index(false))
        cache.saveIndex(LumenIndex(listOf(entry), "new", false))
        assertEquals("new", cache.index(false)?.etag)
    }
}
