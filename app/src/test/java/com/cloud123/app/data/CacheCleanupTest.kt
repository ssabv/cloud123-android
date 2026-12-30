package com.cloud123.app.data

import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CacheCleanupTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun diskCleanupWaitsForPlayerAndPreloadAndChecksCurrentSetting() {
        var disabled = false
        var scheduled = 0
        var cleared = 0
        val usage = PlaybackCacheUsage({ disabled }, { scheduled++ })
        val player = requireNotNull(usage.acquire { "player" })
        val preload = requireNotNull(usage.acquire { "preload" })
        disabled = true
        assertNull(usage.acquire<String> { throw AssertionError("仅内存模式不能重新开盘") })
        usage.cleanIfDisabled { cleared++ }
        player.close()
        player.close()
        assertEquals(0, scheduled)
        preload.close()
        assertEquals(1, scheduled)
        disabled = false
        usage.cleanIfDisabled { cleared++ }
        assertEquals(0, cleared)
        disabled = true
        usage.cleanIfDisabled { cleared++ }
        assertEquals(1, cleared)
    }

    @Test fun disabledOnStartupAndFailedPlayerSetupDoNotLeaveDiskInUse() {
        var disabled = true
        var cleared = 0
        val usage = PlaybackCacheUsage({ disabled }, {})
        usage.cleanIfDisabled { cleared++ }
        disabled = false
        assertTrue(runCatching { usage.acquire<String> { error("setup") } }.isFailure)
        disabled = true
        usage.cleanIfDisabled { cleared++ }
        assertEquals(2, cleared)
    }

    @Test fun startupCleansOnlyPrivateUpdateFiles() = runBlocking {
        val root = temp.newFolder()
        val updates = root.resolve("updates").apply { mkdirs() }
        val old = updates.resolve("123cloud-1.1.38.apk").apply { writeText("old") }
        val part = updates.resolve(".old.apk.mirror.part").apply { writeText("partial") }
        val note = updates.resolve("keep.txt").apply { writeText("keep") }
        val exported = root.resolve("Download/123云盘/123cloud-1.1.38.apk").apply {
            parentFile!!.mkdirs()
            writeText("public")
        }
        assertFalse(UpdateCache(root, 2).sweep())
        assertFalse(old.exists())
        assertFalse(part.exists())
        assertTrue(note.exists())
        assertTrue(exported.exists())
    }

    @Test fun normalExportFailureAndCancellationAllReleaseStagingFiles() = runBlocking {
        val root = temp.newFolder()
        val cache = UpdateCache(root, 1)
        for (status in listOf("export", "cancel", "error")) {
            lateinit var file: File
            val result = runCatching {
                cache.stage {
                    file = it
                    it.parentFile!!.mkdirs()
                    it.writeText("apk")
                    when (status) {
                        "cancel" -> throw CancellationException()
                        "error" -> error("failed")
                        else -> false
                    }
                }
            }
            assertEquals(status == "export", result.isSuccess)
            assertFalse(file.exists())
        }
    }

    @Test fun installerFallbackSurvivesRestartUntilTimeoutOrUpgrade() = runBlocking {
        val root = temp.newFolder()
        var now = System.currentTimeMillis()
        val cache = UpdateCache(root, 1) { now }
        suspend fun handoff(): File {
            lateinit var apk: File
            cache.stage {
                apk = it
                it.parentFile!!.mkdirs()
                it.writeText("installer")
                true
            }
            return apk
        }
        val first = handoff()
        assertTrue(UpdateCache(root, 1) { now }.sweep())
        assertTrue(first.exists())
        now += UpdateCache.INSTALL_GRACE_MS
        assertFalse(cache.sweep())
        assertFalse(first.exists())
        val second = handoff()
        assertFalse(UpdateCache(root, 2) { now }.sweep())
        assertFalse(second.exists())
    }

    @Test fun cleanupDoesNotRaceOngoingDownload() = runBlocking {
        val cache = UpdateCache(temp.newFolder(), 1)
        val active = CompletableDeferred<File>()
        val finish = CompletableDeferred<Unit>()
        val download = launch {
            cache.stage {
                it.parentFile!!.mkdirs()
                val part = it.parentFile!!.resolve(".pending.part").apply { writeText("partial") }
                active.complete(part)
                finish.await()
                assertTrue(part.exists())
                false
            }
        }
        val part = active.await()
        val cleanup = async { cache.sweep() }
        finish.complete(Unit)
        download.join()
        cleanup.await()
        assertFalse(part.exists())
    }
}
