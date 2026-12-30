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
            if (sweep()) scheduleExpiry()
        }
    }

    /** 同一进程从下载、校验到唤起安装器串行执行，启动清理不能误删正在写入的文件。 */
    suspend fun stage(install: suspend (File) -> Boolean) = lock.withLock {
        val file = File(directory, "$prefix${UUID.randomUUID()}.apk")
        var installerNeedsFile = false
        try {
            installerNeedsFile = install(file)
        } finally {
            withContext(NonCancellable + Dispatchers.IO) {
                if (installerNeedsFile) {
                    file.setLastModified(now())
                    scheduleExpiry()
                } else {
                    file.delete()
                }
            }
        }
    }

    private fun scheduleExpiry() {
        scope.launch {
            delay(INSTALL_GRACE_MS)
            sweep()
        }
    }

    /** 只有安装器直接使用私有文件时留出读取时间。升级后启动会直接移除旧版本的暂存文件。 */
    suspend fun sweep(): Boolean = withContext(Dispatchers.IO) {
        lock.withLock {
            var pending = false
            for (file in directory.listFiles().orEmpty()) {
                if (!file.isFile) continue
                val apk = file.extension.equals("apk", ignoreCase = true)
                if (apk && file.name.startsWith(prefix) && now() - file.lastModified() in 0L until INSTALL_GRACE_MS) {
                    pending = true
                } else if (apk || file.extension == "part") {
                    file.delete()
                }
            }
            pending
        }
    }

    companion object {
        const val INSTALL_GRACE_MS = 60L * 60 * 1000
    }
}
