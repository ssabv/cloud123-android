package com.cloud123.app.data

import com.cloud123.app.core.CancellableHttp
import com.cloud123.app.core.DeviceIdentity
import com.cloud123.app.core.Http
import java.util.Base64
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

/** 临时地址只用于本次选集，不写缓存或日志。 */
internal class SharedVideo(
    val url: String,
    val mimeType: String?,
    val headers: Map<String, String>,
)

/** 只携带本地生成的提示，播放器可安全显示。 */
internal class SharedVideoError(message: String) : Exception(message)

private fun sharedVideoHeaders(): Map<String, String> = mapOf(
    "User-Agent" to DeviceIdentity.headers().getValue("user-agent"),
    "Referer" to "https://yun.123pan.com/",
    "Accept" to "*/*",
    "Accept-Encoding" to "identity",
)

private fun decodeAddress(value: String): String? {
    val encoded = value.replace(' ', '+').replace('-', '+').replace('_', '/')
    return runCatching { Base64.getDecoder().decode(encoded).toString(Charsets.UTF_8) }.getOrNull()
}

/** 只接受网络下载地址。签名参数不拆开重组，也不把内嵌凭据交给播放器。 */
internal fun sharedDownloadAddress(value: String): HttpUrl? {
    if (value.isBlank() || value.length > 32_768) return null
    val raw = value.trim()
    val address = if ("://" in raw) raw else decodeAddress(raw) ?: return null
    val url = address.toHttpUrlOrNull() ?: return null
    if (url.username.isNotEmpty() || url.password.isNotEmpty() ||
        !MediaSourceRepository.isDirectMediaUrl(address)
    ) return null
    return url.newBuilder().scheme("https").fragment(null).build()
}

private fun unwrapDownload(url: HttpUrl): HttpUrl {
    val params = url.queryParameter("params") ?: return url
    val decoded = decodeAddress(params)
    if (decoded?.toHttpUrlOrNull() != null) {
        return sharedDownloadAddress(decoded) ?: throw SharedVideoError("分享下载地址无效")
    }
    if ("download-v2" in url.encodedPath) throw SharedVideoError("分享下载地址解码失败")
    return url
}

/** 禁用自动跳转，逐跳识别下载调度页。只读取开头 8 KiB，不把云盘鉴权头发给下载节点。 */
internal class SharedVideoResolver(
    http: OkHttpClient = Http.client,
    private val headers: Map<String, String> = sharedVideoHeaders(),
) {
    private val client = http.newBuilder().followRedirects(false).followSslRedirects(false).build()

    suspend fun resolve(initial: String, expectedSize: Long): SharedVideo = withTimeoutOrNull(20_000) {
        val outer = sharedDownloadAddress(initial) ?: throw SharedVideoError("分享播放地址无效")
        val origin = outer.newBuilder().encodedPath("/").query(null).build().toString()
        val visited = hashSetOf<HttpUrl>()
        var address = outer
        repeat(6) { hop ->
            val url = unwrapDownload(address)
            if (!visited.add(url)) throw SharedVideoError("分享播放地址循环跳转")
            // 调度接口使用云盘 Referer。最终节点只带外层地址的来源，不透传路径、签名和提取码。
            val playbackHeaders = if (hop == 0) headers else headers + ("Referer" to origin)
            val request = Request.Builder().url(url).apply {
                playbackHeaders.forEach { (key, value) -> header(key, value) }
            }.header("Range", "bytes=0-8191").build()
            val result = CancellableHttp.use(client.newCall(request)) { response, _ ->
                inspectResponse(response, expectedSize)
            }
            address = result.redirect ?: return@withTimeoutOrNull SharedVideo(url.toString(), result.mimeType, playbackHeaders)
        }
        throw SharedVideoError("分享播放地址跳转过多")
    } ?: throw SharedVideoError("获取分享播放地址超时，请重试")

    private class Probe(val redirect: HttpUrl? = null, val mimeType: String? = null)

    private fun redirect(response: Response, target: String?): Probe {
        val next = target?.takeIf { it.isNotBlank() && it.length <= 32_768 }
            ?.let { response.request.url.resolve(it) }
            ?.let { sharedDownloadAddress(it.toString()) }
            ?: throw SharedVideoError("分享未返回有效的视频地址")
        return Probe(redirect = next)
    }

    private fun inspectResponse(response: Response, expectedSize: Long): Probe {
        if (response.isRedirect) return redirect(response, response.header("Location"))
        if (response.code != 200 && response.code != 206) {
            throw SharedVideoError("分享视频暂时无法读取（HTTP ${response.code}），请重试")
        }
        val bytes = response.peekBody(8192).bytes()
        if (bytes.isEmpty()) throw SharedVideoError("分享视频响应为空")
        val type = response.header("Content-Type").orEmpty().substringBefore(';').trim().lowercase()
        val head = bytes.toString(Charsets.ISO_8859_1)
        val text = bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF").trimStart()
        if (text.startsWith("{") || type.contains("json")) {
            val root = runCatching {
                BackupValidation.depth(text, 16)
                Json.parseToJsonElement(text) as? JsonObject
            }.getOrNull() ?: throw SharedVideoError("分享下载调度响应无效")
            val data = root["data"] as? JsonObject ?: root
            return redirect(response, data.stringAny("redirect_url", "redirectUrl"))
        }
        if (text.startsWith("#EXTM3U") && "#EXT-X-" in text) return Probe(mimeType = "application/x-mpegURL")
        val mime = when {
            head.startsWith("\u001aE\u00df\u00a3") -> if ("webm" in head.take(128)) "video/webm" else "video/x-matroska"
            head.startsWith("ftyp", 4) || head.startsWith("moov", 4) || head.startsWith("mdat", 4) -> "video/mp4"
            head.startsWith("RIFF") && head.startsWith("AVI ", 8) -> "video/x-msvideo"
            head.startsWith("FLV") -> "video/x-flv"
            head.startsWith("G") && head.getOrNull(188) == 'G' && head.getOrNull(376) == 'G' -> "video/mp2t"
            text.startsWith("<") || text.startsWith("[") || type.startsWith("text/") ||
                type.startsWith("image/") || type.contains("xml") || head.startsWith("\u0089PNG") ||
                head.startsWith("\u00ff\u00d8\u00ff") || head.startsWith("WEBP", 8) || head.startsWith("GIF8") ||
                head.take(512).all { it in ' '..'~' || it.isWhitespace() } ->
                throw SharedVideoError("分享返回了网页、文本或图片，未取得视频流")
            else -> null // 其他二进制容器继续由 Media3 探测。
        }
        val size = if (response.code == 206) {
            val range = response.header("Content-Range").orEmpty()
            if (!range.startsWith("bytes 0-", ignoreCase = true)) throw SharedVideoError("视频节点未返回文件开头")
            range.substringAfter('/').toLongOrNull()
        } else response.body?.contentLength()
        if (size != null && size > 0 && expectedSize > 0 && size != expectedSize) {
            throw SharedVideoError("下载节点返回的文件与所选视频大小不符")
        }
        return Probe(mimeType = mime)
    }
}

/** 列表中的 DownloadUrl 可能是预览页或已过期。只为当前所选视频重新查询一次。 */
internal suspend fun verifiedSharedVideo(
    ref: SharedLinkRef,
    file: SharedLinkFile,
    refresh: Boolean,
    verify: suspend (String, Long) -> SharedVideo,
    request: suspend (JsonObject) -> JsonObject?,
): SharedVideo {
    val listed = !refresh && sharedDownloadAddress(file.downloadUrl) != null
    val first = resolveSharedDownload(ref, file, refresh, request)
    return try {
        verify(first, file.size)
    } catch (cancel: CancellationException) {
        throw cancel
    } catch (failure: Exception) {
        if (!listed) throw failure
        verify(resolveSharedDownload(ref, file, true, request), file.size)
    }
}
