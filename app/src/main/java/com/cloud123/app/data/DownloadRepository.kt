package com.cloud123.app.data

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import com.cloud123.app.core.formatSize
import com.cloud123.app.model.PanFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext

/** 一条下载记录（存 SharedPreferences，系统 DownloadManager 负责真正传输）。 */
data class DownloadRecord(
    val id: Long,
    val fileId: String,
    val name: String,
    val size: Long,
    val createdAt: Long,
)

data class DownloadSnapshot(
    val id: Long,
    val name: String,
    val totalBytes: Long,
    val bytes: Long,
    val status: Int,
    val speed: Long,
    val localUri: String,
    val managed: Boolean = false,
    val saving: Boolean = false,
    val error: String = "",
    val legacyFinished: Boolean = false,
    val verifying: Boolean = false,
) {
    val progress: Float
        get() = if (totalBytes <= 0) 0f else (bytes.toFloat() / totalBytes).coerceIn(0f, 1f)
    val running: Boolean
        get() = status == DownloadManager.STATUS_PENDING || status == DownloadManager.STATUS_RUNNING
    val paused: Boolean
        get() = status == DownloadManager.STATUS_PAUSED
    val successful: Boolean
        get() = status == DownloadManager.STATUS_SUCCESSFUL
    val failed: Boolean
        get() = status == DownloadManager.STATUS_FAILED

    fun statusLabel(): String = if (saving) "保存中" else if (error.isNotBlank()) error else when (status) {
        DownloadManager.STATUS_PENDING -> "等待中"
        DownloadManager.STATUS_RUNNING -> "下载中"
        DownloadManager.STATUS_PAUSED -> "已暂停"
        DownloadManager.STATUS_SUCCESSFUL -> "已完成"
        else -> "下载失败"
    }

    /** 例：2.3GB / 6.5GB · 3.2MB/s · 下载中。 */
    fun metaText(): String {
        val total = if (totalBytes > 0) formatSize(totalBytes) else "—"
        val head = "${formatSize(bytes)} / $total"
        val speedText = if (running && speed > 0) " · ${formatSize(speed)}/s" else ""
        return "$head$speedText · ${statusLabel()}"
    }
}

/** 旧系统任务继续保留，新任务使用可暂停的有界下载器。 */
class DownloadRepository(context: Context) {
    private val legacy = LegacySystemDownloads(context)
    // 系统查询、旧记录的读改写和速度采样共享状态；只允许在同一条 IO 队列上访问。
    private val legacyDispatcher = Dispatchers.IO.limitedParallelism(1)
    private val managed = ManagedDownloads(context)
    val storageError: String get() = listOf(managed.storageError, legacy.storageError).filter { it.isNotBlank() }.joinToString("；")
    fun enqueue(file: PanFile): Result<Long> = managed.enqueue(file)
    internal fun activeManagedTasks(): List<DownloadSnapshot> = managed.activeSnapshots()

    // 新任务由队列主动通知。旧任务仅在系统仍可能改变其状态时查询，查询与新任务进度互不触发。
    fun observeSnapshots(): Flow<List<DownloadSnapshot>> {
        val systemUpdates = flow {
            while (true) {
                val rows = legacy.snapshots()
                emit(rows)
                val interval = DownloadPolicy.legacyPollDelay(rows) ?: break
                delay(interval)
            }
        }.flowOn(legacyDispatcher)
        return combine(managed.snapshotUpdates(), systemUpdates) { current, previous ->
            (current + previous).sortedByDescending { if (it.managed) -it.id else it.id }
        }.flowOn(Dispatchers.Default)
    }

    suspend fun records(): List<DownloadRecord> = managed.records() + withContext(legacyDispatcher) { legacy.records() }
    internal suspend fun verifyLegacy(id: Long) = withContext(legacyDispatcher) { legacy.verify(id) }
    suspend fun cancel(id: Long) {
        if (id < 0) managed.remove(id) else withContext(legacyDispatcher) { legacy.cancel(id) }
    }
    fun pause(id: Long) { if(id<0)managed.pause(id) }
    fun retry(id: Long) { if(id<0)managed.retry(id) }
    internal suspend fun pauseForSessionEnd() = managed.pauseForSessionEnd()
    suspend fun resetSession() {
        var failure: Exception? = null
        try { managed.resetSession() }
        catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
        catch (error: Exception) { failure = error }
        try { withContext(legacyDispatcher) { legacy.resetSession() } }
        catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
        catch (error: Exception) { if (failure == null) failure = error else failure?.addSuppressed(error) }
        failure?.let { throw it }
    }
    fun pauseAll() = managed.pauseAll()
    suspend fun clearFinished() {
        managed.clearFinished()
        withContext(legacyDispatcher) { legacy.clearFinished() }
    }
    suspend fun setDestination(uri: Uri): Result<Unit> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main.immediate) { managed.setDestination(uri) }
    suspend fun setDirectDestination(directory: java.io.File): Result<Unit> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main.immediate) { managed.setDirectDestination(directory) }
    fun clearDestination() = managed.clearDestination()
    fun isDefaultDestination(): Boolean = managed.isDefaultDestination()
    fun destinationLabel(): String = managed.destinationLabel()
    fun hasActive(): Boolean = managed.hasActive()
}
