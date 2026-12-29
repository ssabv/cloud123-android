package com.cloud123.app.data

import java.util.Base64
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** 保留协议来源用于排序和故障提示。签名 URL 不进入 toString。 */
internal class SharedAddress(val url: HttpUrl, val upgraded: Boolean)

private fun decodeAddress(value: String): String? {
    val encoded = value.replace(' ', '+').replace('-', '+').replace('_', '/')
    return runCatching { Base64.getDecoder().decode(encoded).toString(Charsets.UTF_8) }.getOrNull()
}

internal fun sharedDownloadAddress(value: String, base: HttpUrl? = null): SharedAddress? {
    if (value.isBlank() || value.length > 32_768) return null
    val raw = value.trim()
    val url = when {
        raw.startsWith("//") -> "https:$raw".toHttpUrlOrNull()
        raw.startsWith("http://", true) || raw.startsWith("https://", true) -> raw.toHttpUrlOrNull()
        else -> decodeAddress(raw)?.toHttpUrlOrNull() ?: base?.resolve(raw)
    } ?: return null
    if (url.username.isNotEmpty() || url.password.isNotEmpty() ||
        !MediaSourceRepository.isDirectMediaUrl(url.toString())
    ) return null
    // 不重组查询串，不允许跳转把临时签名降级为明文。
    return SharedAddress(url.newBuilder().scheme("https").fragment(null).build(), !url.isHttps)
}

/** 只有已知的下载包装页才解释 params，普通 CDN 的同名参数属于签名的一部分。 */
internal fun SharedAddress.unwrapped(): SharedAddress? {
    if ("download-v2" !in url.encodedPath) return null
    val params = url.queryParameter("params") ?: return null
    return decodeAddress(params)?.let { sharedDownloadAddress(it) }
}

internal fun JsonObject.sharedDownloadUrls(): List<String> =
    listOf("DownloadURL", "DownloadUrl", "downloadUrl", "downloadURL", "redirect_url", "redirectUrl")
        .mapNotNull { key -> stringAny(key).trim().takeIf { it.isNotEmpty() } }

/** 分享接口和中途的 JSON 调度都可能返回完整地址或相对路径和节点列表。 */
internal fun JsonObject.sharedAddresses(base: HttpUrl? = null): List<SharedAddress> {
    val data = this["data"] as? JsonObject ?: this
    val addresses = mutableListOf<SharedAddress>()
    for (url in data.sharedDownloadUrls()) {
        sharedDownloadAddress(url, base)?.let(addresses::add)
    }
    val path = data.stringAny("downloadPath").ifBlank { data.stringAny("DownloadPath") }.trim()
    if (path.isNotBlank() && path.length <= 32_768) {
        val absolute = sharedDownloadAddress(path)
        if (absolute != null) {
            addresses += absolute
        } else {
            val nodes = (data["dispatchList"] ?: data["DispatchList"]) as? JsonArray
            for (node in nodes.orEmpty().take(16)) {
                val prefix = when (node) {
                    is JsonObject -> node.stringAny("prefix", "Prefix")
                    is JsonPrimitive -> node.contentOrNull.orEmpty()
                    else -> ""
                }.trim().trimEnd('/')
                if (prefix.isEmpty()) continue
                sharedDownloadAddress("$prefix/${path.trimStart('/')}")?.let(addresses::add)
            }
        }
    }
    return addresses.sortedBy { it.upgraded }.distinctBy { it.url }.take(6)
}
