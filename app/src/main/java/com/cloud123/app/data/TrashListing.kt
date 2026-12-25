package com.cloud123.app.data

import com.cloud123.app.core.ApiException
import com.cloud123.app.data.remote.ApiEnvelope
import com.cloud123.app.model.PanFile
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

internal enum class TrashSort(val label: String, val orderBy: String) {
    DELETED("删除时间", "trashed_at"),
    SIZE("文件大小", "size"),
}

/** Page 和 Next 同时随排序前进。Next 由服务端生成，不能由页码或文件 ID 推算。 */
internal data class TrashQuery(
    val sort: TrashSort = TrashSort.DELETED,
    val ascending: Boolean = false,
    val page: Int = 1,
    val marker: String = "0",
) {
    // 仅按页码翻页时，删除已加载的条目会让后面的文件前移，需从最后一个不满页接着读。
    fun afterRemoval(remaining: Int): TrashQuery =
        if (marker == "0" || remaining == 0) copy(page = remaining / LIMIT + 1, marker = "0") else this

    fun parameters(): Map<String, String> {
        require(page in 1..1000) { "回收站分页参数无效" }
        return linkedMapOf(
            "driveId" to "0",
            "limit" to LIMIT.toString(),
            "next" to marker,
            "orderBy" to sort.orderBy,
            "orderDirection" to if (ascending) "asc" else "desc",
            "parentFileId" to "0",
            "trashed" to "true",
            "Page" to page.toString(),
            "event" to "recycleListFile",
            "operateType" to "1",
            "fileTypes[]" to "0",
        )
    }

    fun parse(response: ApiEnvelope): TrashPage {
        if (response.code == 5007) return TrashPage(emptyList(), null)
        if (response.code != 0 && response.code != 200) {
            throw ApiException(response.message.ifBlank { "回收站加载失败（${response.code}）" }, response.code)
        }
        val data = response.data ?: throw ApiException("回收站接口未返回数据")
        val total = FileResponse.integer(data, "Total", "total")
        val rawNext = data["Next"] ?: data["next"]
        val next = (rawNext as? JsonPrimitive)?.contentOrNull?.trim()
        require(rawNext == null || rawNext == JsonNull || !next.isNullOrEmpty() && next.length <= 4096) {
            "回收站分页游标无效，请刷新重试"
        }
        val list = data["InfoList"] ?: data["infoList"] ?: data["fileList"]
        if (total == 0L && (list == null || list == JsonNull) && (next == null || next == "-1" || next == "0")) {
            return TrashPage(emptyList(), null)
        }

        val rows = FileResponse.rows(data, inTrash = true)
        val files = rows.map { toPanFile(it, inTrash = true) }
        val hasMore = when (next) {
            "-1" -> false
            null, "0" -> when {
                total != null -> total > (page - 1) * LIMIT + files.size
                else -> files.size >= LIMIT
            }
            else -> true
        }
        require(!hasMore || files.isNotEmpty()) { "回收站返回空页但仍有后续项目，请刷新重试" }
        val following = if (hasMore) copy(page = page + 1, marker = next ?: "0") else null
        return TrashPage(files, following)
    }

    private companion object {
        const val LIMIT = 100
    }
}

internal data class TrashPage(val files: List<PanFile>, val next: TrashQuery?) {
    fun appendTo(existing: List<PanFile>): List<PanFile> {
        val seen = existing.mapTo(mutableSetOf()) { it.id }
        val added = files.filter { seen.add(it.id) }
        require(files.isEmpty() || added.isNotEmpty()) { "回收站返回重复分页，请下拉刷新" }
        require(existing.size + added.size <= 20_000) { "列表超过 20000 项，请切换排序查看" }
        return existing + added
    }
}
