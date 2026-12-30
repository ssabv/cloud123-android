package com.cloud123.app.data.lumen

import com.cloud123.app.data.BackupValidation
import com.cloud123.app.data.LibraryItem
import com.cloud123.app.data.SharedLinkRef
import com.cloud123.app.data.TmdbApi
import com.cloud123.app.data.intAny
import com.cloud123.app.data.parseSharedLink
import com.cloud123.app.data.stringAny
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.DecodeSequenceMode
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeToSequence

/** 仅复用媒体库的展示模型。远端 ID 和分享文件 ID 都不能当作自己的云盘 ID。 */
@kotlinx.serialization.Serializable
internal data class LumenEntry(
    val id: String,
    val item: LibraryItem,
    val fileCount: Int,
    val specs: String,
    val credits: String,
)

internal class LumenError(message: String, val status: Int = 0) : Exception(message)

private val imageName = Regex("[a-zA-Z0-9_-]+(?:\\.[a-zA-Z0-9]+)?")

internal fun lumenImage(path: String, size: String): String {
    val name = path.removePrefix("p:").removePrefix("b:").removePrefix("/")
    if (!imageName.matches(name)) return ""
    return if (path.startsWith("p:") || path.startsWith("b:")) {
        "https://img.wg4k.com/$size/${name.substringBeforeLast('.')}.webp"
    } else TmdbApi.posterUrl(name, size)
}

private fun JsonElement?.label(): String = when (this) {
    is JsonPrimitive -> contentOrNull.orEmpty()
    is JsonObject -> stringAny("nameZh", "name", "value", "rating", "score")
    is JsonArray -> asSequence().map { it.label() }.filter(String::isNotBlank).take(8).joinToString(" / ")
    else -> ""
}

private fun JsonObject.rating(): Double {
    val ratings = this["ratings"] as? JsonObject
    return listOf(ratings?.get("douban"), ratings?.get("tmdb"), ratings?.get("imdb"), this["rating"])
        .firstNotNullOfOrNull { it.label().toDoubleOrNull()?.takeIf { n -> n > 0 && n <= 10 } } ?: 0.0
}

private fun JsonObject.toEntry(previous: LumenEntry? = null): LumenEntry {
    val old = previous?.item
    val id = stringAny("id").ifBlank { previous?.id.orEmpty() }
    val title = stringAny("titleZh").ifBlank { old?.title.orEmpty() }
        .ifBlank { stringAny("title", "name") }.ifBlank { stringAny("titleEn", "originalTitle") }
    if (id.isBlank() || id.length > 256 || title.isBlank() || (previous != null && id != previous.id)) {
        throw LumenError("光影阁条目信息不完整，请刷新重试")
    }
    val type = when (stringAny("mediaType").lowercase()) {
        "movie" -> "movie"
        "tv", "series" -> "tv"
        else -> old?.mediaType ?: if (id.startsWith("tmdb-tv-")) "tv" else "movie"
    }
    val share = this["share"] as? JsonObject
    val count = share?.intAny("fileCount")?.takeIf { it > 0 } ?: previous?.fileCount ?: 0
    val specs = listOfNotNull(
        count.takeIf { it > 0 }?.let { "${it} 个文件" }, share?.get("quality").label(),
        share?.get("tags").label(), share?.stringAny("totalSize"),
        (this["mediaInfo"] as? JsonObject)?.get("summary").label(),
    ).filter(String::isNotBlank).distinct().joinToString(" · ")
    val credits = listOfNotNull(
        this["directors"].label().takeIf(String::isNotBlank)?.let { "导演  $it" },
        this["cast"].label().takeIf(String::isNotBlank)?.let { "主演  $it" },
    ).joinToString("\n")
    val item = LibraryItem(
        key = "lumen:$id",
        tmdbId = intAny("tmdbId").takeIf { it > 0 } ?: old?.tmdbId
            ?: id.takeIf { it.startsWith("tmdb-") }?.substringAfterLast('-')?.toIntOrNull() ?: 0,
        mediaType = type, title = title,
        originalTitle = stringAny("originalTitle", "titleOriginal", "titleEn").ifBlank { old?.originalTitle.orEmpty() },
        year = stringAny("year").ifBlank { old?.year.orEmpty() },
        posterPath = stringAny("posterUrl").ifBlank { old?.posterPath.orEmpty() },
        backdropPath = listOf("backdropUrl", "backdropPath", "backdrop_path")
            .map { stringAny(it).trim() }
            .firstOrNull { lumenImage(it, "w780").isNotBlank() } ?: old?.backdropPath.orEmpty(),
        overview = stringAny("overview").ifBlank { old?.overview.orEmpty() },
        rating = rating().takeIf { it > 0 } ?: old?.rating ?: 0.0,
        genres = this["genres"].label().ifBlank { old?.genres.orEmpty() },
        runtimeMinutes = intAny("runtime", "runtimeMinutes").takeIf { it > 0 } ?: old?.runtimeMinutes ?: 0,
        seasonCount = intAny("seasonCount").takeIf { it > 0 } ?: old?.seasonCount ?: 0,
        collectionName = "", folderId = "", folderName = "", parentId = "", isFolder = false,
        files = emptyList(), addedAt = 0, updatedAt = 0,
    )
    return LumenEntry(id, item, count, specs.ifBlank { previous?.specs.orEmpty() }, credits.ifBlank { previous?.credits.orEmpty() })
}

/** 逐项解码，避免整个海报墙的 JSON 对象树常驻内存。 */
@OptIn(ExperimentalSerializationApi::class)
internal fun parseLumenIndex(bytes: ByteArray, checkActive: () -> Unit = {}): List<LumenEntry> {
    BackupValidation.depth(bytes.toString(Charsets.UTF_8), 48)
    val ids = hashSetOf<String>()
    return bytes.inputStream().use { stream ->
        Json.decodeToSequence<JsonObject>(stream, DecodeSequenceMode.ARRAY_WRAPPED).map {
            checkActive()
            val entry = it.toEntry()
            if (!ids.add(entry.id) || ids.size > 50000) throw LumenError("光影阁索引异常，请稍后刷新")
            entry
        }.toList()
    }
}

internal fun parseLumenDetail(response: JsonObject, entry: LumenEntry): LumenEntry {
    if (response.stringAny("id").ifBlank { entry.id } != entry.id) throw LumenError("光影阁详情与影片不匹配")
    val detail = response["detail"] as? JsonObject ?: response
    return detail.toEntry(entry)
}

internal fun parseLumenShare(response: JsonObject, id: String): SharedLinkRef {
    if (response.stringAny("id").ifBlank { id } != id) throw LumenError("光影阁资源与影片不匹配")
    val share = response["share"] as? JsonObject ?: response
    val link = parseSharedLink(share.stringAny("url").take(4096))
    val key = share.stringAny("shareKey", "ShareKey").ifBlank { link?.shareKey.orEmpty() }
    if (key.isBlank() || key.length > 1024 || (link != null && key != link.shareKey)) {
        throw LumenError("光影阁未返回有效资源，请稍后再试")
    }
    val pwd = share.stringAny("pwd").ifBlank { share.stringAny("sharePwd", "SharePwd") }
    return SharedLinkRef(key, pwd.ifBlank { link?.sharePwd.orEmpty() })
}

// 分享标题、昵称和文件名均由分享方提供。只替换展示文本，转存仍使用原始文件信息。
internal fun SharedLinkRef.displayLabel(value: String, fallback: String): String =
    if (value.contains("://") || value.contains(shareKey, ignoreCase = true) ||
        (sharePwd.isNotEmpty() && value.contains(sharePwd, ignoreCase = true)) ||
        value.contains("提取码") || value.contains("pwd=", ignoreCase = true)
    ) fallback else value
