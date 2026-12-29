package com.cloud123.app.data.lumen

import com.cloud123.app.data.SharedLinkRef
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

internal class LumenApiTest {
    private val indexJson = """[{"id":"tmdb-tv-8","tmdbId":8,"titleZh":"示例剧","mediaType":"tv",
        "year":2024,"posterUrl":"p:cover.jpg","backdropUrl":"b:scene.png","genres":["喜剧","剧情"],
        "ratings":{"douban":{"score":"8.2"}},"share":{"fileCount":12,"quality":"4K"}}]"""

    private fun api(reply: (Request) -> Pair<Int, String>) = LumenApi(
        OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            assertEquals("lumen.wg4k.com", request.url.host)
            assertTrue(request.isHttps)
            assertFalse(request.header("User-Agent").isNullOrBlank())
            val (code, body) = reply(request)
            Response.Builder().request(request).code(code).message("test").protocol(Protocol.HTTP_1_1)
                .header("ETag", "revision").body(body.toResponseBody()).build()
        }.build(),
    )

    private fun Request.field(key: String): String {
        val buffer = Buffer()
        body!!.writeTo(buffer)
        return Json.parseToJsonElement(buffer.readUtf8()).jsonObject.getValue(key).toString().trim('"')
    }

    @Test fun guestSessionExchangesPanTokenAndParsesSessionAndQuota() = runBlocking {
        val now = System.currentTimeMillis() / 1000
        val api = api { request ->
            assertEquals("/api/app/guest/session", request.url.encodedPath)
            assertEquals("POST", request.method)
            assertEquals("pan-token", request.field("token"))
            assertNull(request.header("Authorization"))
            assertNull(request.header("x-lumen"))
            200 to """{"ok":true,"guestToken":"g1.guest","expiresAt":${now + 7200},"quota":{"remaining":3,"poolRemaining":8,"day":"2026-12-30"}}"""
        }

        val session = api.guestSession("pan-token")

        assertEquals("g1.guest", session.bearer)
        assertTrue(session.guest)
        assertEquals(now + 7200, session.expiresAt)
        assertEquals(3, api.quota?.remaining)
        assertEquals(8, api.quota?.poolRemaining)
        assertEquals("2026-12-30", api.quota?.day)
    }

    @Test fun guestSessionUsesExpiresInWhenExpiresAtIsMissing() = runBlocking {
        val before = System.currentTimeMillis() / 1000
        val api = api { request ->
            assertEquals("/api/app/guest/session", request.url.encodedPath)
            200 to """{"ok":true,"guestToken":"g1.guest","expiresIn":1800}"""
        }

        val session = api.guestSession("pan-token")
        val after = System.currentTimeMillis() / 1000

        assertTrue(session.guest)
        assertTrue(session.expiresAt in (before + 1800)..(after + 1800))
    }

    @Test fun passcodeAndGuestUseDistinctRoutesAndDoNotTransferWhenBrowsing() = runBlocking {
        var transfers = 0
        val api = api { request ->
            val path = request.url.encodedPath
            val guest = "/guest/" in path
            if (path == "/api/app/login") {
                assertNull(request.header("Authorization"))
                assertEquals("POST", request.method)
                assertEquals("sample", request.field("passcode"))
                return@api 200 to """{"ok":true,"token":"demo","expiresIn":3600}"""
            }
            val expected = if (guest) "g1.example" else "demo"
            assertEquals("Bearer " + expected, request.header("Authorization"))
            assertEquals(if (guest) null else "1", request.header("x-lumen"))
            when (path) {
                "/api/app/guest/quota" -> 200 to """{"ok":true,"quota":{"remaining":2,"poolRemaining":7}}"""
                "/data.json", "/api/app/guest/data" -> {
                    if (request.header("If-None-Match") == "revision") 304 to "" else 200 to indexJson
                }
                "/api/detail", "/api/app/guest/detail" -> {
                    assertEquals("tmdb-tv-8", request.url.queryParameter("id"))
                    200 to """{"ok":true,"id":"tmdb-tv-8","detail":{"overview":"简介","cast":["演员"]}}"""
                }
                "/api/transfer" -> {
                    transfers++
                    assertEquals("POST", request.method)
                    assertEquals("https://lumen.wg4k.com", request.header("Origin"))
                    assertEquals("tmdb-tv-8", request.url.queryParameter("id"))
                    200 to """{"url":"https://www.123865.com/s/Example-Ab1?pwd=demo"}"""
                }
                "/api/app/guest/transfer" -> {
                    transfers++
                    assertEquals("POST", request.method)
                    assertEquals("tmdb-tv-8", request.field("id"))
                    200 to """{"ok":true,"share":{"shareKey":"Example-Ab1","pwd":"demo"},"quota":{"remaining":1,"poolRemaining":6}}"""
                }
                else -> error("请求路径与接入文档不符")
            }
        }
        val full = api.login("sample")
        val index = api.index(full, null)
        assertSame(index, api.index(full, index))
        val episode = index.entries.single()
        assertEquals("lumen:tmdb-tv-8", episode.item.key)
        assertTrue(episode.item.files.isEmpty())
        assertEquals(8.2, episode.item.rating, 0.0)
        assertEquals(12, episode.fileCount)
        val detail = api.detail(full, episode)
        assertEquals("简介", detail.item.overview)
        assertEquals("示例剧", detail.item.title)
        assertEquals(0, transfers)
        val fullRef = api.requestShare(full, episode.id)
        assertEquals("Example-Ab1", fullRef.shareKey)
        assertEquals("demo", fullRef.sharePwd)
        val access = lumenAccess(guest = true, confirmed = true, expiresAt = Long.MAX_VALUE) { "g1.example" }
        val guest = (access as LumenAccess.Ready).session
        assertEquals(7, api.guestQuota(guest)?.poolRemaining)
        assertEquals(2, api.quota?.remaining)
        val guestIndex = api.index(guest, index)
        assertTrue(guestIndex.guest)
        api.detail(guest, guestIndex.entries.single())
        assertEquals(1, transfers)
        assertEquals(fullRef, api.requestShare(guest, episode.id))
        assertEquals(1, api.quota?.remaining)
        assertEquals(2, transfers)
    }

    @Test fun quotaFailureIsSanitizedAndWriteIsNotRetried() = runBlocking {
        var attempts = 0
        val api = api {
            attempts++
            429 to """{"ok":false,"code":"QUOTA_EXCEEDED","error":"secret from upstream","quota":{"remaining":0}}"""
        }
        val failure = runCatching { api.requestShare(LumenSession("g1.example", true, Long.MAX_VALUE), "id") }.exceptionOrNull()
        assertTrue(failure is LumenError && failure.message!!.contains("额度"))
        assertFalse(failure!!.message!!.contains("secret"))
        assertEquals(0, api.quota?.remaining)
        assertEquals(1, attempts)
    }

    @Test fun passcodeTransfersNeverUseGuestQuotaOrDisplayGuestLimits() = runBlocking {
        var calls = 0
        val api = api { request ->
            assertEquals("/api/transfer", request.url.encodedPath)
            calls++
            if (calls <= 4) 200 to """{"shareKey":"example","quota":{"remaining":0}}"""
            else 429 to """{"ok":false,"code":"QUOTA_EXCEEDED","quota":{"remaining":0}}"""
        }
        val session = LumenSession("example", false, Long.MAX_VALUE)
        repeat(4) { assertEquals("example", api.requestShare(session, "id-$it").shareKey) }
        val failure = runCatching { api.requestShare(session, "id-4") }.exceptionOrNull()
        assertTrue(failure is LumenError)
        assertFalse(failure!!.message.orEmpty().contains("额度"))
        assertNull(api.quota)
        assertEquals(5, calls)
    }

    @Test fun invalidGuestCredentialNeverLeavesDevice() = runBlocking {
        val api = api { error("不应发起网络请求") }
        val expired = LumenSession("g1.example", true, 0)
        assertTrue(runCatching { api.guestQuota(expired) }.exceptionOrNull() is LumenError)
        assertTrue(runCatching { api.index(expired, null) }.exceptionOrNull() is LumenError)
        assertTrue(runCatching { api.requestShare(expired, "id") }.exceptionOrNull() is LumenError)
        val invalid = lumenAccess(guest = true, confirmed = true, expiresAt = Long.MAX_VALUE) { "invalid" }
        assertSame(LumenAccess.Passcode, invalid)
    }

    @Test fun consentGatesOnlyUnexpiredGuestSessionsAndDoesNotReadThemEarly() {
        assertSame(LumenAccess.NeedsConsent, lumenAccess(true, false, Long.MAX_VALUE) { error("未确认时不读取") })
        assertSame(LumenAccess.Passcode, lumenAccess(true, true, 0) { error("不读取已过期的会话") })
        assertSame(LumenAccess.Passcode, lumenAccess(true, true, Long.MAX_VALUE) { null })
        val passcode = lumenAccess(false, false, Long.MAX_VALUE) { "sample" } as LumenAccess.Ready
        assertFalse(passcode.session.guest)
        val guest = lumenAccess(true, true, Long.MAX_VALUE) { "g1.example" } as LumenAccess.Ready
        assertTrue(guest.session.guest)
        assertEquals(Long.MAX_VALUE, guest.session.expiresAt)
    }

    @Test fun unauthorizedReadIsReportedWithoutRetryingOrLeakingResponse() = runBlocking {
        var calls = 0
        val api = api {
            calls++
            401 to """{"ok":false,"code":"UNAUTHORIZED","error":"private response"}"""
        }
        val failure = runCatching { api.index(LumenSession("demo", false, Long.MAX_VALUE), null) }.exceptionOrNull()
        assertEquals(401, (failure as LumenError).status)
        assertFalse(failure.message.orEmpty().contains("private"))
        assertEquals(1, calls)
    }

    @Test fun loginRejectsMalformedOrExpiredGuestSessionsBeforeUse() = runBlocking {
        val past = System.currentTimeMillis() / 1000 - 60
        for (payload in listOf(
            """{"guestToken":"invalid","expiresIn":3600}""",
            """{"guestToken":"g1.","expiresIn":3600}""",
            """{"guestToken":"g1.example","expiresAt":$past,"expiresIn":3600}""",
            """{"guestToken":"g1.example","expiresIn":0}""",
        )) {
            val api = api { 200 to payload }
            assertTrue(runCatching { api.guestSession("sample") }.exceptionOrNull() is LumenError)
        }
        val future = System.currentTimeMillis() / 1000 + 3600
        val api = api { 200 to """{"guestToken":"g1.example","expiresAt":${future * 1000}}""" }
        assertEquals(future, api.guestSession("sample").expiresAt)
    }

    @Test fun indexRejectsDuplicateIdsAndDetailCannotChangeTitleIdentity() {
        val entry = parseLumenIndex(indexJson.toByteArray()).single()
        val duplicate = indexJson.dropLast(1) + "," + indexJson.drop(1)
        assertTrue(runCatching { parseLumenIndex(duplicate.toByteArray()) }.isFailure)
        val mismatch = Json.parseToJsonElement("""{"id":"another","detail":{}}""").jsonObject
        assertTrue(runCatching { parseLumenDetail(mismatch, entry) }.isFailure)
        assertTrue(runCatching { parseLumenShare(mismatch, entry.id) }.isFailure)
    }

    @Test fun structuredSharePreservesItsFieldsWithoutPrintingThem() {
        val response = Json.parseToJsonElement(
            """{"share":{"shareKey":"Example-Ab1","pwd":"sample+value"}}""",
        ).jsonObject
        val ref = parseLumenShare(response, "example")
        assertEquals(SharedLinkRef("Example-Ab1", "sample+value"), ref)
        assertFalse(ref.toString().contains(ref.shareKey))
        assertFalse(ref.toString().contains(ref.sharePwd))
        val alternate = Json.parseToJsonElement(
            """{"ShareKey":"Example-Ab1","SharePwd":"sample+value"}""",
        ).jsonObject
        assertEquals(ref, parseLumenShare(alternate, "example"))
    }

    @Test fun detailBackdropAcceptsPathAliasesAndKeepsIndexImageOnInvalidOverride() {
        val entry = parseLumenIndex(indexJson.toByteArray()).single()
        fun detail(fields: String) = parseLumenDetail(Json.parseToJsonElement(fields).jsonObject, entry).item
        assertEquals("/wide.jpg", detail("""{"backdropUrl":"","backdrop_path":"/wide.jpg"}""").backdropPath)
        assertEquals("b:wide.jpg", detail("""{"detail":{"backdropPath":"b:wide.jpg"}}""").backdropPath)
        assertEquals("b:scene.png", detail("""{"backdropUrl":"https://example.org/file.jpg"}""").backdropPath)
    }

    @Test fun posterAndBackdropUseDocumentedSizesWithoutArbitraryHosts() {
        assertEquals("https://img.wg4k.com/w342/cover.webp", lumenImage("p:cover.jpg", "w342"))
        assertEquals("https://img.wg4k.com/w1280/view.webp", lumenImage("b:view.png", "w1280"))
        assertEquals("https://image.tmdb.org/t/p/w500/poster.jpg", lumenImage("/poster.jpg", "w500"))
        assertEquals("", lumenImage("p:../path", "w342"))
        assertEquals("", lumenImage("https://example.org/file.jpg", "w342"))
    }
}
