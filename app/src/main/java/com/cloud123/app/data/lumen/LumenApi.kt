package com.cloud123.app.data.lumen

import com.cloud123.app.core.CancellableHttp
import com.cloud123.app.core.Http
import com.cloud123.app.data.BackupValidation
import com.cloud123.app.data.BoundedInput
import com.cloud123.app.data.SharedLinkRef
import com.cloud123.app.data.boolAny
import com.cloud123.app.data.intAny
import com.cloud123.app.data.longAny
import com.cloud123.app.data.parseDateTime
import com.cloud123.app.data.sharedQuery
import com.cloud123.app.data.stringAny
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

internal class LumenSession(val bearer: String, val guest: Boolean, val expiresAt: Long) {
    fun isValid(): Boolean = expiresAt > System.currentTimeMillis() / 1000 &&
        bearer.isNotBlank() && bearer.all { it.code in 33..126 } &&
        (!guest || (bearer.startsWith("g1.") && bearer.length > 3))
}
@kotlinx.serialization.Serializable
internal class LumenIndex(val entries: List<LumenEntry>, val etag: String, val guest: Boolean)
internal data class LumenQuota(val remaining: Int, val poolRemaining: Int, val day: String)

private const val SITE = "https://lumen.wg4k.com"
private const val GUEST = "/api/app/guest"
private val jsonType = "application/json; charset=utf-8".toMediaType()

/** 单独的客户端，不附加云盘请求头，不跟随重定向，也不自动重发登录和分享请求。 */
internal class LumenApi(http: OkHttpClient = Http.client) {
    private val client = http.newBuilder().followRedirects(false).followSslRedirects(false)
        .retryOnConnectionFailure(false).build()
    var quota: LumenQuota? = null
        private set

    suspend fun login(passcode: String): LumenSession {
        if (passcode.isBlank()) throw LumenError("请输入光影阁口令")
        val request = request("/api/app/login").post(body("passcode", passcode)).build()
        val result = json(request)
        quota = null
        return LumenSession(result.stringAny("token"), false, expiry(result)).takeIf { it.isValid() }
            ?: throw LumenError("口令登录未成功，请检查口令")
    }

    suspend fun guestSession(panToken: String): LumenSession {
        if (panToken.isBlank()) throw LumenError("123 登录已失效，请重新登录")
        quota = null
        val result = json(request("$GUEST/session").post(body("token", panToken)).build())
        return LumenSession(result.stringAny("guestToken"), true, expiry(result)).takeIf { it.isValid() }
            ?: throw LumenError("游客登录未成功，请稍后重试")
    }

    suspend fun guestQuota(session: LumenSession): LumenQuota? {
        if (!session.guest) throw LumenError("仅游客会话可查询游客额度")
        quota = null
        json(request("$GUEST/quota", session).build())
        return quota
    }

    private fun expiry(json: JsonObject): Long {
        // 已过期的绝对时间不能被 expiresIn 延长。仅在缺少绝对时间时使用有效时长。
        val absolute = json.stringAny("expiresAt")
        if (absolute.isNotBlank()) return parseDateTime(absolute) / 1000
        val seconds = json.longAny("expiresIn").takeIf { it > 0 } ?: return 0
        return System.currentTimeMillis() / 1000 + seconds.coerceAtMost(31L * 86400)
    }

    suspend fun index(session: LumenSession, previous: LumenIndex?): LumenIndex = withContext(Dispatchers.IO) {
        val cached = previous?.takeIf { it.guest == session.guest && it.etag.isNotBlank() }
        val request = request(if (session.guest) "$GUEST/data" else "/data.json", session).apply {
            if (cached != null) header("If-None-Match", cached.etag)
        }.build()
        CancellableHttp.use(client.newCall(request)) { response, job ->
            if (response.code == 304 && cached != null) return@use cached
            if (!response.isSuccessful) throw failure(response.code, errorBody(response), session.guest)
            val bytes = response.body?.byteStream()?.use { input ->
                BoundedInput.read(input, 32L * 1024 * 1024) { job.ensureActive() }
            } ?: throw LumenError("光影阁索引为空")
            LumenIndex(parseLumenIndex(bytes) { job.ensureActive() }, response.header("ETag").orEmpty(), session.guest)
        }
    }

    suspend fun detail(session: LumenSession, entry: LumenEntry): LumenEntry {
        val path = if (session.guest) "$GUEST/detail" else "/api/detail"
        return parseLumenDetail(json(request(path, session, entry.id).build()), entry)
    }

    suspend fun requestShare(session: LumenSession, id: String): SharedLinkRef {
        val request = if (session.guest) {
            request("$GUEST/transfer", session).post(body("id", id))
        } else {
            request("/api/transfer", session, id).header("Origin", SITE).post(ByteArray(0).toRequestBody())
        }
        return sharedQuery { parseLumenShare(json(request.build()), id) }
    }

    private fun body(key: String, value: String) =
        buildJsonObject { put(key, value) }.toString().toRequestBody(jsonType)

    private fun request(path: String, session: LumenSession? = null, id: String? = null): Request.Builder {
        if (session != null && !session.isValid()) throw LumenError("光影阁登录已过期，请重新登录", 401)
        val url = (SITE + path).toHttpUrl().newBuilder().apply {
            if (id != null) addQueryParameter("id", id)
        }.build()
        return Request.Builder().url(url).header("Accept", "application/json")
            .header("User-Agent", "Cloud123/1.1 (Android)").apply {
                if (session != null) {
                    header("Authorization", "Bearer ${session.bearer}")
                    if (!session.guest) header("x-lumen", "1")
                }
            }
    }

    private suspend fun json(request: Request): JsonObject =
        CancellableHttp.use(client.newCall(request)) { response, job ->
            val guest = request.url.encodedPath.startsWith("$GUEST/")
            if (!response.isSuccessful) throw failure(response.code, errorBody(response), guest)
            val text = response.body?.byteStream()?.use { input ->
                BoundedInput.read(input, 4L * 1024 * 1024) { job.ensureActive() }.toString(Charsets.UTF_8)
            }.orEmpty()
            BackupValidation.depth(text, 48)
            val result = Json.parseToJsonElement(text).jsonObject
            if ("ok" in result && !result.boolAny("ok")) throw failure(response.code, result, guest)
            if (guest) updateQuota(result)
            result
        }

    private fun updateQuota(response: JsonObject?) {
        val q = response?.get("quota") as? JsonObject ?: return
        quota = LumenQuota(q.intAny("remaining"), q.intAny("poolRemaining"), q.stringAny("day"))
    }

    private fun errorBody(response: okhttp3.Response): JsonObject? = runCatching {
        val text = response.peekBody(65536).string()
        BackupValidation.depth(text)
        Json.parseToJsonElement(text).jsonObject
    }.getOrNull()

    // 不回显服务端原文，避免透出分享信息、口令或令牌。
    private fun failure(status: Int, response: JsonObject?, guest: Boolean): LumenError {
        if (guest) updateQuota(response)
        val reason = when (response?.takeIf { guest }?.stringAny("code")) {
            "QUOTA_EXCEEDED" -> "今日个人转存额度已用完，上海时间零点重置"
            "POOL_EXCEEDED" -> "今日游客总额度已用完，上海时间零点重置"
            else -> when (status) {
                401 -> "光影阁登录已失效或口令不正确，请重新登录"
                404 -> "该资源已下架，请刷新海报墙"
                429 -> "请求过于频繁，请稍后再试"
                503 -> "光影阁暂时不可用，请稍后再试"
                else -> "光影阁请求失败，请稍后重试"
            }
        }
        return LumenError(reason, status)
    }
}
