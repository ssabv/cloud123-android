package com.cloud123.app.data

import java.util.Base64
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SharedVideoResolverTest {
    private val ref = SharedLinkRef("fixture", "")
    private val video = SharedLinkFile("37", "episode.mkv", false, 4096, "fixture")
    private val headers = mapOf(
        "User-Agent" to "test",
        "Referer" to "https://yun.123pan.com/",
        "Accept-Encoding" to "identity",
    )
    private val mp4 = byteArrayOf(0, 0, 0, 24) + "ftypisom".toByteArray()

    private fun resolver(reply: (Request) -> Response.Builder): SharedVideoResolver {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            assertEquals("GET", request.method)
            assertEquals("bytes=0-8191", request.header("Range"))
            assertNull(request.header("Authorization"))
            assertNull(request.header("Cookie"))
            assertTrue(request.isHttps)
            reply(request).request(request).message("test").protocol(Protocol.HTTP_1_1).build()
        }.build()
        return SharedVideoResolver(client, headers)
    }

    private fun response(text: String, code: Int = 200) =
        Response.Builder().code(code).body(text.toResponseBody())

    @Test fun unwrapsParamsAndFollowsJsonAndRelativeRedirectsWithoutLeakingTheWrapper() = runBlocking {
        val dispatch = "https://dispatch.example.org/start?q=a%2Bb%2Fc%3D"
        val encoded = Base64.getUrlEncoder().withoutPadding().encodeToString(dispatch.toByteArray())
        val outer = "https://share.example.org/download-v2?params=$encoded"
        val final = "https://cdn.example.org/video?s=a%2Bb%2Fc%3D"
        var calls = 0
        val resolver = resolver { request ->
            when (++calls) {
                1 -> {
                    assertEquals(dispatch, request.url.toString())
                    assertEquals(headers["Referer"], request.header("Referer"))
                    response("""{"data":{"redirect_url":"https://cdn.example.org/download"}}""")
                }
                2 -> response("", 302).header("Location", "/video?s=a%2Bb%2Fc%3D")
                3 -> {
                    assertEquals(final, request.url.toString())
                    assertEquals("https://share.example.org/", request.header("Referer"))
                    Response.Builder().code(206).header("Content-Range", "bytes 0-11/4096")
                        .body(mp4.toResponseBody())
                }
                else -> error("不应继续跳转")
            }
        }
        val result = resolver.resolve(outer, video.size)
        assertEquals(3, calls)
        assertEquals(final, result.url)
        assertEquals("video/mp4", result.mimeType)
        assertEquals(headers + ("Referer" to "https://share.example.org/"), result.headers)
        assertFalse(result.toString().contains(final))
    }

    @Test fun previewResponseTriggersExactlyOneRefreshForTheChosenFile() = runBlocking {
        val listed = video.copy(downloadUrl = "http://example.org/preview")
        val requests = mutableListOf<String>()
        val resolver = resolver { request ->
            requests += request.url.encodedPath
            if (request.url.encodedPath == "/preview") response("  <!doctype html><title>preview</title>")
            else Response.Builder().code(206).header("Content-Range", "bytes 0-3/4096")
                .body(byteArrayOf(0x1a, 0x45, 0xdf.toByte(), 0xa3.toByte()).toResponseBody())
        }
        var downloads = 0
        val result = verifiedSharedVideo(ref, listed, false, resolver::resolve) { body ->
            downloads++
            assertEquals("37", body.stringAny("fileId"))
            buildJsonObject { put("DownloadURL", "https://example.org/file") }
        }
        assertEquals(listOf("/preview", "/file"), requests)
        assertEquals(1, downloads)
        assertEquals("video/x-matroska", result.mimeType)
        assertEquals(headers, result.headers)
    }

    @Test fun rejectsNonVideoAndWrongFileEvenOnHttpSuccess() = runBlocking {
        val invalid = listOf(
            response("""{"code":403,"message":"private error"}"""),
            response("Access Denied"),
            response("<Error>private error</Error>"),
            response("GIF89a"),
            response(""),
            response("private error", 403),
            Response.Builder().code(206).header("Content-Range", "bytes 100-111/4096").body(mp4.toResponseBody()),
            Response.Builder().code(206).header("Content-Range", "bytes 0-11/9999").body(mp4.toResponseBody()),
            Response.Builder().code(200).body(mp4.toResponseBody()),
        )
        for (reply in invalid) {
            val error = runCatching {
                resolver { reply }.resolve("https://example.org/media", video.size)
            }.exceptionOrNull()
            assertTrue(error is SharedVideoError)
            assertFalse(error!!.message.orEmpty().contains("private"))
        }
    }

    @Test fun supportsAnHlsManifestAtAnExtensionlessAddress() = runBlocking {
        val resolver = resolver { response("#EXTM3U\n#EXT-X-VERSION:3\n#EXTINF:5,\nseg1.ts") }
        val result = resolver.resolve("https://example.org/media", video.size)
        assertEquals("application/x-mpegURL", result.mimeType)
    }

    @Test fun invalidUrlsRedirectLoopsAndCancellationDoNotRetryIndefinitely() = runBlocking {
        for (value in listOf("https://name@example.org/file", "file:///tmp/media", "https://example.org/a?trade_key=thumb")) {
            assertNull(sharedDownloadAddress(value))
        }
        var calls = 0
        val resolver = resolver {
            calls++
            response("", 302).header("Location", "/media")
        }
        val loop = runCatching { resolver.resolve("https://example.org/media", video.size) }.exceptionOrNull()
        assertTrue(loop is SharedVideoError)
        assertEquals(1, calls)
        val listed = video.copy(downloadUrl = "https://example.org/old")
        var downloads = 0
        val cancel = runCatching {
            verifiedSharedVideo(ref, listed, false, { _, _ -> throw CancellationException() }) {
                downloads++
                null
            }
        }.exceptionOrNull()
        assertTrue(cancel is CancellationException)
        assertEquals(0, downloads)
        val failed = runCatching {
            verifiedSharedVideo(ref, listed, true, resolver::resolve) {
                downloads++
                buildJsonObject { put("DownloadURL", "https://example.org/media") }
            }
        }.exceptionOrNull()
        assertTrue(failed is SharedVideoError)
        assertEquals(1, downloads)
    }
}
