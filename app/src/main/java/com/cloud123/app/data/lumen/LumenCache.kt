package com.cloud123.app.data.lumen

import com.cloud123.app.core.AccountStorageKeys
import com.cloud123.app.data.LibraryFile
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.encodeToStream

internal const val MAX_LUMEN_POSTERS = 2048

internal fun isLumenIndexFresh(checkedAt: Long, now: Long): Boolean =
    checkedAt > 0 && now - checkedAt in 0L..300_000L

/** 原海报或匹配对象变更时，不能让上次补图覆盖新图片。 */
internal fun LumenEntry.posterKey(): String {
    val match = if (item.tmdbId > 0) item.tmdbId.toString() else "${item.title}:${item.year}"
    return "tmdb:${id.length}:$id:${item.mediaType}:$match:${lumenImage(item.posterPath, "w342")}"
}

private fun Map<String, String>.validPosters(): Map<String, String> = entries.asSequence()
    .filter { (key, path) ->
        key.startsWith("tmdb:") && key.length <= 768 && path.length <= 256 &&
            lumenImage(path, "w342").isNotBlank()
    }
    .take(MAX_LUMEN_POSTERS)
    .associate { it.key to it.value }

/** 只缓存解析过的展示数据。分享引用、原始响应和临时下载地址不进入缓存。 */
@OptIn(ExperimentalSerializationApi::class)
internal class LumenCache(private val directory: File, private val active: () -> Boolean) {
    private val indexFile = File(directory, "index.json")
    private val postersFile = File(directory, "posters.json")
    private val entries = File(directory, "entries")
    private fun entryFile(id: String, kind: String) =
        File(entries, "${AccountStorageKeys.sessionFingerprint(id)}.$kind")

    // 本地 JSON 即使可解析，也要满足和在线列表相同的唯一键约束，否则 Compose 会崩溃。
    suspend fun index(guest: Boolean): LumenIndex? = access {
        val index = readFile<LumenIndex>(indexFile) ?: return@access null
        val seen = hashSetOf<String>()
        index.takeIf {
            it.guest == guest && it.entries.size <= 50_000 &&
                it.entries.all { row -> row.id.isNotBlank() && row.item.key == "lumen:${row.id}" && seen.add(row.id) }
        }
    }

    suspend fun saveIndex(index: LumenIndex) = write(indexFile, index)

    suspend fun indexCheckedAt(): Long = access { indexFile.lastModified() } ?: 0L

    /** 304 只更新校验时间，避免重写整个片单。 */
    suspend fun markIndexChecked(time: Long) = access { indexFile.setLastModified(time) }

    suspend fun posters(): Map<String, String> = withContext(Dispatchers.IO) {
        read<Map<String, String>>(postersFile).orEmpty().validPosters()
    }

    suspend fun savePosters(paths: Map<String, String>) = withContext(Dispatchers.IO) {
        write(postersFile, paths.validPosters())
    }

    suspend fun detail(id: String): LumenEntry? =
        read<LumenEntry>(entryFile(id, "detail"))?.takeIf { it.id == id && it.item.key == "lumen:$id" }

    suspend fun saveDetail(entry: LumenEntry) = write(entryFile(entry.id, "detail"), entry)

    suspend fun episodes(id: String): List<LibraryFile> = access {
        val seen = hashSetOf<String>()
        readFile<List<LibraryFile>>(entryFile(id, "episodes"))?.takeIf { rows ->
            rows.all { it.id.isNotBlank() && seen.add(it.id) }
        }
    }.orEmpty()

    suspend fun saveEpisodes(selection: LumenSelection) {
        withContext(Dispatchers.IO) {
            val labels = selection.videos.map { it.copy(etag = "", parentId = "") }
            write(entryFile(selection.entry.id, "episodes"), labels)
        }
    }

    private suspend fun <T> access(action: () -> T): T? = withContext(Dispatchers.IO) {
        lock.withLock {
            if (!active()) return@withLock null
            try {
                action().takeIf { active() }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // 缓存损坏、空间不足或系统已回收时仍可联网使用。
                null
            }
        }
    }

    private inline fun <reified T> readFile(file: File): T? {
        if (!file.isFile || file.length() !in 1..limit(file)) return null
        val data = file.inputStream().buffered().use { Json.decodeFromStream<T>(it) }
        if (file.parentFile == entries) file.setLastModified(System.currentTimeMillis())
        return data
    }

    private suspend inline fun <reified T> read(file: File): T? = access { readFile<T>(file) }

    private suspend inline fun <reified T> write(file: File, value: T) {
        val context = currentCoroutineContext()
        access<Unit> {
            val parent = requireNotNull(file.parentFile)
            parent.mkdirs()
            val temp = File.createTempFile("pending", ".tmp", parent)
            try {
                temp.outputStream().buffered().use { Json.encodeToStream(value, it) }
                context.ensureActive()
                if (!active() || temp.length() > limit(file)) return@access
                Files.move(temp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
                if (file.parentFile == entries) trimEntries()
            } finally {
                temp.delete()
            }
        }
    }

    private fun limit(file: File): Long = if (file == indexFile) 64L * 1024 * 1024 else 4L * 1024 * 1024

    private fun trimEntries() {
        val files = entries.listFiles().orEmpty()
        var size = files.sumOf { it.length() }
        if (files.size <= 512 && size <= ENTRY_BYTES) return
        var count = files.size
        for (file in files.sortedBy { it.lastModified() }) {
            if (count <= 512 && size <= ENTRY_BYTES) break
            val bytes = file.length()
            if (file.delete()) {
                size -= bytes
                count--
            }
        }
    }

    companion object {
        private const val ENTRY_BYTES = 64L * 1024 * 1024
        private val lock = Mutex()
        suspend fun discard(directory: File) = withContext(Dispatchers.IO) {
            lock.withLock { directory.deleteRecursively() }
        }
    }
}
