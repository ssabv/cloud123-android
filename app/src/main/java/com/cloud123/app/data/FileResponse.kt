package com.cloud123.app.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull

/** 写操作依赖的目录事实必须完整；坏条目、缺失列表/游标不能退化成空目录。 */
internal object FileResponse {
    data class TrashState(val trashed: Boolean, val trashedAt: Long)

    fun integer(row: JsonObject, vararg keys: String): Long? =
        (keys.firstNotNullOfOrNull { row[it] } as? JsonPrimitive)?.longOrNull

    fun id(row: JsonObject): Long? = integer(row, "FileId", "FileID", "fileId", "fileID")

    fun parentId(row: JsonObject): Long? = integer(row, "ParentFileId", "ParentFileID", "parentFileId", "parentFileID")

    private val trashTimeKeys = listOf("TrashedAt", "trashedAt", "trashed_at", "TrashAt", "trashAt", "trash_at")
    private val recycleTimeKeys = trashTimeKeys + listOf("TrashedTime", "TrashTime", "DeletedAt", "DeleteAt", "DeleteTime")
    private val offsetSuffix = Regex("""\s*([+-]\d{2}):?(\d{2})(?:\s+[A-Z]{2,5})?$""")

    // 兼容 Go 的 2026-01-02 15:04:05.123 +0800 CST，保留数值时区。
    private fun trashTime(row: JsonObject, keys: List<String>): Long = keys.firstNotNullOfOrNull { key ->
        val text = (row[key] as? JsonPrimitive)?.contentOrNull?.trim() ?: return@firstNotNullOfOrNull null
        val normalized = if (offsetSuffix.containsMatchIn(text)) {
            offsetSuffix.replace(text, "$1:$2").replaceFirst(' ', 'T')
        } else text.removeSuffix(".0")
        parseDateTime(normalized).takeIf { it > 0L }
    } ?: 0L

    /** 普通列表以显式标记为准。回收站列表独立于普通目录，部分回包只给删除时间。 */
    fun trashState(row: JsonObject, inTrash: Boolean = false): TrashState {
        if (inTrash) return TrashState(true, trashTime(row, recycleTimeKeys))
        val explicit = listOf("Trashed", "trashed").firstNotNullOfOrNull { key ->
            val value = (row[key] as? JsonPrimitive)?.contentOrNull?.lowercase() ?: return@firstNotNullOfOrNull null
            when (value) {
                "true", "1" -> true
                "false", "0" -> false
                else -> null
            }
        }
        if (explicit == false) return TrashState(false, 0L)
        val trashedAt = trashTime(row, trashTimeKeys)
        return TrashState(explicit == true || trashedAt > 0L, trashedAt)
    }

    fun name(row: JsonObject): String {
        val value = (row["FileName"] ?: row["fileName"]) as? JsonPrimitive
        return value?.takeIf { it.isString }?.contentOrNull?.takeIf { it.isNotBlank() && it.length <= 4096 }
            ?: error("文件接口未返回真实名称，不能确认文件状态")
    }

    fun rows(data: JsonObject, inTrash: Boolean = false): List<JsonObject> {
        val array = listOf("InfoList", "infoList", "fileList").firstNotNullOfOrNull { data[it] } as? JsonArray
            ?: error("文件接口未返回有效列表，不能确认目录是否为空")
        require(array.size <= 20_000) { "文件接口单页条目超过上限" }
        val ids = mutableSetOf<Long>()
        return array.map { element ->
            val row = element as? JsonObject ?: error("文件接口包含无效条目，未完成读取")
            val id = id(row)
            require(id != null && id > 0 && ids.add(id)) { "文件接口包含无效或重复ID，未完成读取" }
            require(integer(row, "Type", "type") in listOf(0L, 1L)) { "文件类型无效，未完成读取" }
            // 原路径可能已被清除。回收站操作仅使用当前项目 ID，不能假定原目录是根目录。
            if (!inTrash) require(parentId(row)?.let { it >= 0 } == true) { "文件父目录信息缺失或无效，未完成读取" }
            row
        }
    }
    fun hasMore(data: JsonObject, count: Int, limit: Int): Boolean {
        require(limit > 0) { "目录分页参数无效" }
        val next = integer(data, "Next", "next")
        if (next == null) {
            // 个别目录页不返回游标：已有条目时按本页是否填满继续，空页仍拒绝，不把截断当空目录。
            require(count > 0) { "目录分页游标缺失或无效，未完成读取" }
            return count >= limit
        }
        require(next >= -1 && (next == -1L || count > 0)) { "目录分页为空但仍有后续，未完成读取" }
        return next != -1L
    }
}
