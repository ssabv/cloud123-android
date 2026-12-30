package com.cloud123.app.data

import java.io.File
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** 只管理私有 updates 暂存目录，不操作用户下载目录中的安装包。 */
internal class UpdateCache(
    cacheDir: File,
    installedVersion: Int,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val directory = File(cacheDir, "updates")
    private val prefix = "installer-$installedVersion-"
    private val lock = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun onStartup() {
        scope.launch {
            // 重启不延长安装器的读取时间。多个安装包按各自的到期时间回收。
            while (true) {
                val remaining = sweep() ?: break
                delay(remaining)
            }
        }
    }

    /** 下载和启动清理互斥。仅在安装器需要私有文件时，才将暂存包改名并开始计时。 */
    suspend fun stage(
        install: suspend (destination: File, prepareForInstaller: suspend () -> File) -> Unit,
    ) = lock.withLock {
        val id = UUID.randomUUID()
        val download = File(directory, "download-$id.apk")
        val installer = File(directory, "$prefix$id.apk")
        var started = false
        try {
            install(download) {
                withContext(Dispatchers.IO) {
                    check(download.renameTo(installer)) { "无法准备安装包" }
                    installer.setLastModified(now())
                    installer
                }
            }
            started = true
        } finally {
            withContext<Unit>(NonCancellable + Dispatchers.IO) {
                download.delete()
                if (!started) {
                    installer.delete()
                } else if (installer.exists()) {
                    scope.launch {
                        delay(INSTALL_GRACE_MS)
                        installer.delete()
                    }
                }
            }
        }
    }

    /** 返回最早到期的安装包还需保留的毫秒数，没有待清理的文件时返回 null。 */
    suspend fun sweep(): Long? = withContext(Dispatchers.IO) {
        lock.withLock {
            val current = now()
            var nextExpiry: Long? = null
            for (file in directory.listFiles().orEmpty()) {
                if (!file.isFile) continue
                val apk = file.extension.equals("apk", ignoreCase = true)
                val age = current - file.lastModified()
                if (apk && file.name.startsWith(prefix) && age in 0L until INSTALL_GRACE_MS) {
                    nextExpiry = minOf(nextExpiry ?: INSTALL_GRACE_MS, INSTALL_GRACE_MS - age)
                } else if (apk || file.extension == "part") {
                    file.delete()
                }
            }
            nextExpiry
        }
    }

    companion object {
        const val INSTALL_GRACE_MS = 60L * 60 * 1000
    }
}
