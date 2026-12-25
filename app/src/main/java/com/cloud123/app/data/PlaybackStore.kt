package com.cloud123.app.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import android.content.Context
import com.cloud123.app.core.AccountStorage
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * 单文件播放状态：断点、看完标记、片头/片尾、文件元数据（播放记录页展示与跳回）。
 * 不读写会过期的下载直链，历史回放用 fileId 重新解析。
 * etag 是 123 网盘文件的稳定身份（同名改名不变），作记录主键。
 */
data class PlaybackRecord(
    val etag: String = "",
    val fileId: String = "",
    val name: String = "",
    val parentId: String = "",
    val size: Long = 0,
    val positionMs: Long = 0,
    val finished: Boolean = false,
    /** 片头结束秒数（从片头开始跳到这里）。 */
    val introSeconds: Int = 0,
    /** 片头开始秒数；0 = 从开头（手动标记与旧记录都是 0，在线数据有 start 时才存）。 */
    val introStartSeconds: Int = 0,
    /** 片尾距结尾秒数。 */
    val outroSeconds: Int = 0,
    val durationMs: Long = 0,
    val subtitlesDisabled: Boolean = false,
    val updatedAt: Long = 0,
)

/** 播放历史 JSON 的纯解码结果；损坏时保留原始字节对应的文本并禁止写入。 */
internal data class PlaybackHistoryDecode(
    val records: List<PlaybackRecord>,
    val corruptRaw: String? = null,
) {
    val writable: Boolean get() = corruptRaw == null
}

internal fun decodePlaybackHistory(raw: String?): PlaybackHistoryDecode {
    if (raw == null) return PlaybackHistoryDecode(emptyList())
    return try {
        // Strict JSON: org.json leniently parses unquoted tokens (e.g. [broken]) and
        // optJSONObject would skip them, silently treating corrupt storage as valid.
        val array = Json.parseToJsonElement(raw) as? JsonArray
            ?: return PlaybackHistoryDecode(emptyList(), corruptRaw = raw)
        val rows = buildList {
            for (element in array) {
                val item = element as? JsonObject
                    ?: return PlaybackHistoryDecode(emptyList(), corruptRaw = raw)
                fun text(key: String): String =
                    (item[key] as? JsonPrimitive)?.contentOrNull.orEmpty()
                fun long(key: String): Long = (item[key] as? JsonPrimitive)
                    ?.let { it.longOrNull ?: it.contentOrNull?.toLongOrNull() } ?: 0L
                fun int(key: String): Int = (item[key] as? JsonPrimitive)
                    ?.let { it.intOrNull ?: it.contentOrNull?.toIntOrNull() } ?: 0
                fun bool(key: String): Boolean = (item[key] as? JsonPrimitive)
                    ?.let { it.booleanOrNull ?: it.contentOrNull?.toBooleanStrictOrNull() } ?: false
                val etag = text("etag")
                if (etag.isEmpty()) continue
                add(
                    PlaybackRecord(
                        etag = etag,
                        fileId = text("fileId"),
                        name = text("name"),
                        parentId = text("parentId"),
                        size = long("size"),
                        positionMs = long("positionMs"),
                        finished = bool("finished"),
                        introSeconds = int("introSeconds"),
                        introStartSeconds = int("introStartSeconds"),
                        outroSeconds = int("outroSeconds"),
                        durationMs = long("durationMs"),
                        subtitlesDisabled = bool("subtitlesDisabled"),
                        updatedAt = long("updatedAt"),
                    ),
                )
            }
        }
        PlaybackHistoryDecode(rows)
    } catch (_: Exception) {
        PlaybackHistoryDecode(emptyList(), corruptRaw = raw)
    }
}

/**
 * 播放进度与片头片尾持久化（单 JSON 存档，与 Android 端其余本地库同一实现方式）。
 * 超出容量的淘汰：按最近播放时间淘汰最旧的记录。
 */
class PlaybackStore(context: Context) {
    private val prefs = AccountStorage.preferences(context.applicationContext, "cloud123_playback")
    private val _revision = MutableStateFlow(0L)
    val revision: StateFlow<Long> = _revision
    // 每个账号使用独立的串行 IO 队列。退出播放器后，已提交的最后一次保存仍会完成。
    private val io = Dispatchers.IO.limitedParallelism(1)
    private val writer = CoroutineScope(SupervisorJob() + io)
    private var cachedRaw: String? = null
    private var cachedRows = emptyList<PlaybackRecord>()
    private var readFailed = false
    @Volatile private var corruptRaw: String? = null
    @Volatile var storageError: String = ""
        private set

    suspend fun load(etag: String): PlaybackRecord = withContext(io) {
        readAll().firstOrNull { it.etag == etag } ?: PlaybackRecord(etag = etag)
    }

    suspend fun list(): List<PlaybackRecord> = withContext(io) {
        readAll().filter { it.fileId.isNotEmpty() }.sortedByDescending { it.updatedAt }
    }

    fun saveAsync(record: PlaybackRecord): Deferred<Boolean> = writer.async {
        if (record.etag.isEmpty()) return@async true
        val rows = readAll()
        if (readFailed) return@async false
        val next = rows.filterNot { it.etag == record.etag }.toMutableList()
        next += record.copy(updatedAt = System.currentTimeMillis())
        writeAll(next.sortedByDescending { it.updatedAt }.take(MAX_ENTRIES))
    }

    suspend fun remove(etag: String): Boolean = withContext(io) {
        val rows = readAll()
        !readFailed && writeAll(rows.filterNot { it.etag == etag })
    }

    suspend fun clear(): Boolean = withContext(io) {
        readAll()
        if (readFailed) return@withContext false
        val previous = try { prefs.getString(KEY, null) } catch (error: Exception) {
            storageError = "无法读取播放记录，未清除：${error.message}"
            return@withContext false
        }
        val removed = try { prefs.edit().remove(KEY).commit() } catch (_: Exception) { false }
        if (removed) {
            cachedRaw = null
            cachedRows = emptyList()
            storageError = ""
            _revision.value = _revision.value + 1L
            return@withContext true
        }
        val restored = restoreRaw(previous)
        storageError = "播放记录清除失败，原数据仍保留" + if (restored) "" else "；旧数据回写也未确认，请保留备份"
        return@withContext false
    }

    /** Exact corrupt JSON stays in SharedPreferences until the user copies it or explicitly clears it. */
    fun recoveryRaw(): String? = corruptRaw

    /** Called only after the UI has exposed the preserved raw JSON and received explicit confirmation. */
    suspend fun clearCorruptHistory(): Boolean = withContext(io) {
        if (!readFailed || corruptRaw == null) return@withContext false
        val removed = try { prefs.edit().remove(KEY).commit() } catch (_: Exception) { false }
        if (!removed) {
            val restored = restoreRaw(corruptRaw)
            storageError = "清除损坏记录失败，原数据仍保留" + if (restored) "" else "；旧数据回写也未确认，请保留备份"
            return@withContext false
        }
        readFailed = false
        corruptRaw = null
        cachedRaw = null
        cachedRows = emptyList()
        storageError = ""
        _revision.value = _revision.value + 1L
        return@withContext true
    }

    private fun readAll(): List<PlaybackRecord> {
        if (readFailed) return emptyList()
        val raw = try { prefs.getString(KEY, null) } catch (error: Exception) {
            readFailed = true
            storageError = "无法读取播放记录，禁止覆盖原数据：${error.message}"
            return emptyList()
        }
        // 备份还原也会修改此项，按原文校验缓存，避免用旧内存记录覆盖导入内容。
        if (raw == cachedRaw) return cachedRows
        val decoded = decodePlaybackHistory(raw)
        if (!decoded.writable) {
            readFailed = true
            corruptRaw = decoded.corruptRaw
            storageError = "播放记录 JSON 损坏；原始数据已保留。请先复制原始 JSON，或确认清除后重建。"
        }
        if (decoded.writable) {
            cachedRaw = raw
            cachedRows = decoded.records
        }
        return decoded.records
    }

    private fun writeAll(rows: List<PlaybackRecord>): Boolean {
        if (readFailed) return false
        val array = JSONArray()
        rows.forEach { row ->
            array.put(
                JSONObject()
                    .put("etag", row.etag)
                    .put("fileId", row.fileId)
                    .put("name", row.name)
                    .put("parentId", row.parentId)
                    .put("size", row.size)
                    .put("positionMs", row.positionMs)
                    .put("finished", row.finished)
                    .put("introSeconds", row.introSeconds)
                    .put("introStartSeconds", row.introStartSeconds)
                    .put("outroSeconds", row.outroSeconds)
                    .put("durationMs", row.durationMs)
                    .put("subtitlesDisabled", row.subtitlesDisabled)
                    .put("updatedAt", row.updatedAt)
            )
        }
        val previous = try { prefs.getString(KEY, null) } catch (error: Exception) {
            storageError = "无法读取播放记录，修改未保存：${error.message}"
            return false
        }
        val raw = array.toString()
        val saved = try { prefs.edit().putString(KEY, raw).commit() } catch (_: Exception) { false }
        if (saved) {
            cachedRaw = raw
            cachedRows = rows
            storageError = ""
            _revision.value = _revision.value + 1L
            return true
        }
        val restored = restoreRaw(previous)
        storageError = "播放记录保存失败" + if (restored) "，原数据已恢复" else "，旧数据回写也未确认，请保留备份"
        return false
    }

    private fun restoreRaw(raw: String?): Boolean = try {
        val editor = prefs.edit()
        if (raw == null) editor.remove(KEY) else editor.putString(KEY, raw)
        editor.commit()
    } catch (_: Exception) { false }

    private companion object {
        const val KEY = "records"
        const val MAX_ENTRIES = 256
    }
}
