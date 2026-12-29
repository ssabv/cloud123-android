package com.cloud123.app.data.lumen

import com.cloud123.app.data.SaveResultPending
import com.cloud123.app.data.SharedLinkFile
import com.cloud123.app.data.SharedLinkRef
import com.cloud123.app.model.PanFile
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

internal class LumenPlaybackTest {
    private val entry = parseLumenIndex(
        """[{"id":"tmdb-tv-1","titleZh":"测试剧","mediaType":"tv"}]""".toByteArray(),
    ).single()
    private val ref = SharedLinkRef("fixture", "")

    private class Cloud : LumenCloud {
        val saved = mutableListOf<SharedLinkFile>()
        val mine = mutableListOf<PanFile>()
        var uncertain = false
        var empty = false
        var collision = false
        var delayed = false

        override suspend fun children(ref: SharedLinkRef, parent: Long): List<SharedLinkFile> = when {
            empty -> emptyList()
            parent == 0L -> listOf(SharedLinkFile("10", "Season 2", true, 0, ""))
            else -> listOf(
                SharedLinkFile("11", "10.mp4", false, 10, "ten"),
                SharedLinkFile("12", "[2024] 第2季 第3集.mkv", false, 20, "three"),
                SharedLinkFile("13", "S02E03.srt", false, 1, "subtitle"),
                SharedLinkFile("14", "第2集.mkv", false, 30, "two"),
            )
        }

        override suspend fun files(parent: String): List<PanFile> {
            if (delayed && saved.isNotEmpty()) {
                delayed = false
                return emptyList()
            }
            return mine.filter { it.parentId == parent }
        }

        override suspend fun mkdir(parent: String, name: String): String {
            val folder = row(parent, name, true)
            mine += folder
            if (collision && name == "S2") mine += row(folder.id, "[2024] 第2季 第3集.mkv", false, 20, "different")
            return folder.id
        }

        override suspend fun save(ref: SharedLinkRef, video: SharedLinkFile, parent: String) {
            saved += video
            if (uncertain) throw SaveResultPending("test")
            mine += row(parent, video.name, false, video.size, video.etag)
        }

        private fun row(parent: String, name: String, folder: Boolean, size: Long = 0, etag: String = "") =
            PanFile((100 + mine.size).toString(), name, folder, size, size, 0, 0,
                false, parent, etag, "", "", "", 0, 0, "")
    }

    @Test fun selectingOneEpisodeSavesOnlyThatVideoAndReturnsTheOwnedFile() = runBlocking {
        val cloud = Cloud()
        val player = LumenPlayback(cloud)
        val selection = player.prepare(entry, ref)
        assertEquals(listOf(2, 3, 10), selection.videos.map { it.episode })
        assertTrue(selection.videos.all { it.season == 2 })
        assertTrue(cloud.saved.isEmpty())
        assertTrue(cloud.mine.isEmpty())
        val third = selection.videos[1]
        val file = player.saveForPlayback(selection, third)
        assertEquals("12", cloud.saved.single().id)
        assertFalse(cloud.saved.single().isFolder)
        assertEquals("[2024] 第2季 第3集.mkv", file.name)
        assertEquals("S2", cloud.mine.single { it.id == file.parentId }.name)
        assertEquals(LUMEN_FOLDER, cloud.mine.single { it.parentId == "0" }.name)
        assertTrue(file.id != third.id)
        assertEquals(file, player.saveForPlayback(selection, third))
        assertEquals(1, cloud.saved.size)
    }

    @Test fun rejectsFileFromAnotherSelectionAndConflictingDestination() = runBlocking {
        val cloud = Cloud().apply { collision = true }
        val player = LumenPlayback(cloud)
        val selection = player.prepare(entry, ref)
        val episode = selection.videos[1]
        assertTrue(runCatching { player.saveForPlayback(selection, episode.copy(id = "99")) }.isFailure)
        assertTrue(cloud.mine.isEmpty())
        assertTrue(runCatching { player.saveForPlayback(selection, episode) }.exceptionOrNull() is LumenError)
        assertTrue(cloud.saved.isEmpty())
    }

    @Test fun delayedListingRetriesOnlyTheRead() = runBlocking {
        val cloud = Cloud().apply { delayed = true }
        val player = LumenPlayback(cloud)
        val selection = player.prepare(entry, ref)
        val owned = player.saveForPlayback(selection, selection.videos.last())
        assertEquals("10.mp4", owned.name)
        assertFalse(cloud.delayed)
        assertEquals(1, cloud.saved.size)
    }

    @Test fun unknownSaveDoesNotProduceAPlaybackFileOrRetry() = runBlocking {
        val cloud = Cloud().apply { uncertain = true }
        val player = LumenPlayback(cloud)
        val selection = player.prepare(entry, ref)
        val result = runCatching { player.saveForPlayback(selection, selection.videos.first()) }
        assertTrue(result.exceptionOrNull() is SaveResultPending)
        assertEquals(1, cloud.saved.size)
        assertFalse(cloud.mine.any { !it.isFolder })
    }

    @Test fun noPlayableFilesDoesNotCreateAnyFolder() = runBlocking {
        val cloud = Cloud().apply { empty = true }
        assertTrue(runCatching { LumenPlayback(cloud).prepare(entry, ref) }.exceptionOrNull() is LumenError)
        assertTrue(cloud.mine.isEmpty())
    }
}
