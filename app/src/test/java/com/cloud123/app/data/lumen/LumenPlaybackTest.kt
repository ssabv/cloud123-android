package com.cloud123.app.data.lumen

import com.cloud123.app.data.SharedLinkFile
import com.cloud123.app.data.SharedLinkRef
import com.cloud123.app.data.SharedVideo
import com.cloud123.app.data.normalizeSharedSelection
import com.cloud123.app.data.parseSharedLinkPage
import com.cloud123.app.data.resolveSharedDownloads
import com.cloud123.app.data.stringAny
import com.cloud123.app.ui.player.playbackMimeTypeOf
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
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
        val downloads = mutableListOf<Pair<String, Boolean>>()
        val reads = mutableListOf<Long>()
        var failDownload = false
        var roots = listOf(
            SharedLinkFile("10", "Season 2", true, 0, ""),
            SharedLinkFile("20", "说明.txt", false, 40, "note"),
        )

        override suspend fun children(ref: SharedLinkRef, parent: Long): List<SharedLinkFile> {
            reads += parent
            return if (parent == 0L) roots else listOf(
                SharedLinkFile("11", "10.mp4", false, 10, "ten"),
                SharedLinkFile("12", "[2024] 第2季 第3集.mkv", false, 20, "three", "node"),
                SharedLinkFile("13", "S02E03.srt", false, 1, "subtitle"),
                SharedLinkFile("14", "第2集.mkv", false, 30, "two"),
            )
        }

        override suspend fun download(ref: SharedLinkRef, video: SharedLinkFile, refresh: Boolean): SharedVideo {
            assertEquals("fixture", ref.shareKey)
            assertFalse(video.isFolder)
            if (video.id == "12") assertEquals("node", video.s3KeyFlag)
            downloads += video.id to refresh
            if (failDownload) throw LumenError("未返回地址")
            return SharedVideo("https://example.org/media/${video.id}", "video/mp4", mapOf("Referer" to "https://example.org/"))
        }
    }

    @Test fun selectingSwitchingAndRetryingGetOnlyRequestedUrlsWithoutSaving() = runBlocking {
        val cloud = Cloud()
        val player = LumenPlayback(cloud)
        val selection = player.prepare(entry, ref)
        assertEquals(listOf(2, 3, 10), selection.videos.map { it.episode })
        assertTrue(selection.videos.all { it.season == 2 })
        val playlist = player.playlist(selection, selection.videos[1])
        assertTrue(cloud.downloads.isEmpty())
        val source = playlist.resolve(playlist.initial, false)
        assertEquals("https://example.org/media/12", source.url)
        assertEquals(1, source.episodeIndex)
        assertEquals("video/mp4", source.mimeType)
        assertEquals("https://example.org/", source.requestHeaders["Referer"])
        assertFalse(source.toString().contains(source.url))
        assertEquals("video/x-matroska", playbackMimeTypeOf(source.episodes[source.episodeIndex].name))
        assertTrue(source.episodes.all { it.id.startsWith("lumen:") && it.parentId.isEmpty() && it.downloadUrl.isEmpty() })
        assertEquals("https://example.org/media/11", playlist.resolve(source.episodes.last(), false).url)
        playlist.resolve(source.episodes.last(), true)
        assertEquals(listOf("12" to false, "11" to false, "11" to true), cloud.downloads)
        assertEquals(listOf(0L, 10L), cloud.reads)
    }

    @Test fun releaseYearFollowingATitleEndingInEIsNotAnEpisode() = runBlocking {
        val cloud = Cloud().apply {
            roots = listOf(
                SharedLinkFile("10", "Example 2024 S02E11.mkv", false, 8, "eleven"),
                SharedLinkFile("11", "Example 2024 S02E02.mkv", false, 9, "two"),
            )
        }
        val player = LumenPlayback(cloud)
        val selection = player.prepare(entry, ref)
        assertEquals(listOf(2, 11), selection.videos.map { it.episode })
        assertEquals(listOf("11", "10"), selection.videos.map { it.id })
        assertTrue(cloud.downloads.isEmpty())
        assertEquals(listOf(0L), cloud.reads)
    }

    @Test fun episodeOnlyDoesNotOverrideFolderSeasonAndUnnumberedPartsSortNaturally() = runBlocking {
        val cloud = Cloud().apply { roots = listOf(SharedLinkFile("10", "第 5 季", true, 0, "")) }
        val player = LumenPlayback(cloud)
        assertEquals(5, player.prepare(entry, ref).videos.single { it.id == "14" }.season)
        cloud.roots = listOf(
            SharedLinkFile("10", "Part10.mp4", false, 20, "ten"),
            SharedLinkFile("11", "Part2.mp4", false, 30, "two"),
        )
        assertEquals(listOf("11", "10"), player.prepare(entry, ref).videos.map { it.id })
    }

    @Test fun rejectsForeignSelectionAndNeverFallsBackToCopyOnDownloadFailure() = runBlocking {
        val cloud = Cloud().apply { failDownload = true }
        val player = LumenPlayback(cloud)
        val selection = player.prepare(entry, ref)
        val item = selection.videos.first()
        assertTrue(runCatching { player.playlist(selection, item.copy(id = "99")) }.isFailure)
        val playlist = player.playlist(selection, item)
        assertTrue(runCatching { playlist.resolve(playlist.initial.copy(id = "99"), false) }.isFailure)
        assertTrue(cloud.downloads.isEmpty())
        assertTrue(runCatching { playlist.resolve(playlist.initial, false) }.isFailure)
        assertEquals(1, cloud.downloads.size)
        assertEquals(listOf(0L, 10L), cloud.reads)
    }

    @Test fun globalSelectionKeepsRootFoldersAndAttachmentsAndDropsCoveredEpisodes() = runBlocking {
        val cloud = Cloud()
        val episode = cloud.children(ref, 10L).first()
        val selected = normalizeSharedSelection(cloud.roots + episode) { cloud.children(ref, it.toLong()) }
        assertEquals(cloud.roots, selected)
        assertEquals(listOf(episode), normalizeSharedSelection(listOf(episode)) { error("不应读取目录") })
        assertTrue(cloud.downloads.isEmpty())
    }

    @Test fun displayNamesHideShareDetailsWithoutChangingDownloadSelection() = runBlocking {
        val original = SharedLinkFile("15", "S02_E03.fixture.mp4", false, 30, "three")
        val cloud = Cloud().apply { roots = listOf(original) }
        val player = LumenPlayback(cloud)
        val options = player.prepare(entry, ref)
        val video = options.videos.single()
        assertEquals(2, video.season)
        assertEquals(3, video.episode)
        assertFalse(video.name.contains(ref.shareKey))
        assertEquals("video/mp4", playbackMimeTypeOf(video.name))
        assertEquals(original, options.originals.single())
        val playlist = player.playlist(options, video)
        assertEquals("https://example.org/media/15", playlist.resolve(playlist.initial, false).url)
    }

    @Test fun emptyShareAndNonVideoDoNotRequestDownloads() = runBlocking {
        val cloud = Cloud().apply { roots = emptyList() }
        val player = LumenPlayback(cloud)
        assertTrue(runCatching { player.prepare(entry, ref) }.isFailure)
        cloud.roots = listOf(SharedLinkFile("42", "extra.srt", false, 1, "sub"))
        assertTrue(runCatching { player.prepare(entry, ref) }.isFailure)
        assertTrue(cloud.downloads.isEmpty())
    }

    @Test fun shareRowsRetainLocationAndDownloadRequestsUseTheExactSelection() = runBlocking {
        val response = Json.parseToJsonElement(
            """{"InfoList":[{"FileId":37,"FileName":"a.mp4","Size":91,"Type":0,"Etag":"test","S3KeyFlag":"node","DownloadUrl":"https://example.org/img_24_24"}]}""",
        ).jsonObject
        val video = parseSharedLinkPage(response, 1).files.single()
        val expected = "https://example.org/stream.mp4?part=1%2B2"
        val protectedRef = ref.copy(sharePwd = "example")
        val url = resolveSharedDownloads(protectedRef, video, false) { body ->
            assertEquals(setOf("FileID", "ShareKey", "SharePwd", "S3keyFlag", "Etag", "Size"), body.keys)
            assertEquals("37", body.stringAny("FileID"))
            assertEquals("fixture", body.stringAny("ShareKey"))
            assertEquals(protectedRef.sharePwd, body.stringAny("SharePwd"))
            assertEquals("node", body.stringAny("S3keyFlag"))
            assertEquals("test", body.stringAny("Etag"))
            assertEquals("91", body.stringAny("Size"))
            buildJsonObject { put("DownloadURL", expected) }
        }
        assertEquals(expected, url.single().url.toString())
        val listed = video.copy(downloadUrl = expected)
        assertFalse(listed.toString().contains(expected))
        assertEquals(expected, resolveSharedDownloads(ref, listed, false) { error("不重复取地址") }.single().url.toString())
        val http = listed.copy(downloadUrl = expected.replaceFirst("https://", "http://"))
        assertEquals(expected, resolveSharedDownloads(ref, http, false) { error("保留签名参数") }.single().url.toString())
        val renewed = resolveSharedDownloads(ref, listed, true) { buildJsonObject { put("DownloadUrl", "https://example.org/new") } }
        assertEquals("https://example.org/new", renewed.single().url.toString())
    }

    @Test fun foldersThumbnailsAndNonNetworkAddressesCannotBecomeMediaSources() = runBlocking {
        val file = SharedLinkFile("42", "a.mp4", false, 1, "example")
        for (url in listOf("", "file:///tmp/demo", "https://example.org/img_24_24", "https://example.org/a?trade_key=thumb")) {
            assertTrue(runCatching {
                resolveSharedDownloads(ref, file, false) { buildJsonObject { put("DownloadURL", url) } }
            }.isFailure)
        }
        assertTrue(runCatching {
            resolveSharedDownloads(ref, file.copy(isFolder = true), false) { throw AssertionError("不请求目录") }
        }.exceptionOrNull() is IllegalArgumentException)
    }
}
