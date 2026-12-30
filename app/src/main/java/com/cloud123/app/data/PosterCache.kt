package com.cloud123.app.data

import android.content.Context
import coil.ImageLoader
import coil.memory.MemoryCache
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Scale
import com.cloud123.app.AppGraph
import com.cloud123.app.core.Http
import java.io.Closeable
import java.io.File
import okhttp3.Cache
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request

internal const val DEFAULT_POSTER_MB = 512
internal const val MAX_POSTER_MB = 8192
internal const val POSTER_MB = 1024L * 1024

internal fun posterLimitMb(input: String): Int? = input.toIntOrNull()?.takeIf { it in 1..MAX_POSTER_MB }

/** 仅供公开海报与横幅。换上限时先关闭旧缓存，保留同一路径的 LRU 日志和有效图片。 */
internal class PosterDisk(private val directory: File, private val http: OkHttpClient, initialMb: Int) : Closeable {
    private fun open(mb: Int): OkHttpClient {
        require(mb in 1..MAX_POSTER_MB)
        return http.newBuilder().cache(Cache(directory, mb * POSTER_MB))
            .addNetworkInterceptor { chain ->
                val response = chain.proceed(chain.request())
                // 尺寸和路径共同标识静态海报，错误页不能长期占用这个 URL。
                val image = response.code == 200 && response.body?.contentType()?.type == "image"
                response.newBuilder()
                    .removeHeader("Pragma")
                    .header("Cache-Control", if (image) "public, max-age=31536000" else "no-store")
                    .build()
            }.build()
    }

    @Volatile private var client = open(initialMb)
    val calls = object : Call.Factory {
        override fun newCall(request: Request): Call = client.newCall(request)
    }

    @Synchronized fun resize(mb: Int) {
        require(mb in 1..MAX_POSTER_MB)
        if (client.cache!!.maxSize() == mb * POSTER_MB) return
        close()
        client = open(mb)
        client.cache!!.apply {
            initialize()
            flush() // 立即按新上限淘汰旧图片，即使接下来没有新下载。
        }
    }

    @Synchronized override fun close() = client.cache!!.close()
    @Synchronized fun size(): Long = client.cache!!.size()
    @Synchronized fun clear() = client.cache!!.evictAll()
    @Synchronized fun remove(url: String) {
        val urls = client.cache!!.urls()
        while (urls.hasNext()) {
            if (urls.next() == url) {
                urls.remove()
                break
            }
        }
    }
}

internal object PosterCache {
    private val context get() = AppGraph.appContext
    private val prefs by lazy { context.getSharedPreferences("poster_cache", Context.MODE_PRIVATE) }
    val limitMb: Int get() = prefs.getInt("limit_mb", DEFAULT_POSTER_MB).coerceIn(1, MAX_POSTER_MB)
    private val disk by lazy { PosterDisk(File(context.cacheDir, "posters"), Http.client, limitMb) }

    // 由独立的 HTTP 缓存负责磁盘读写，避免 Coil 再向通用图片目录写第二份。
    val loader by lazy {
        ImageLoader.Builder(context)
            .memoryCache { MemoryCache.Builder(context).maxSizePercent(0.10).build() }
            .diskCache(null)
            .callFactory(disk.calls)
            .build()
    }

    /** 只从共享磁盘缓存解码，不为尚未打开的光影阁发起下载。 */
    suspend fun warmFromDisk(urls: List<String>) {
        for (url in urls.distinct()) {
            if (url.isBlank()) continue
            val request = ImageRequest.Builder(context)
                .data(url)
                .memoryCacheKey(url)
                .size(342, 513)
                .scale(Scale.FILL)
                .diskCachePolicy(CachePolicy.READ_ONLY)
                .networkCachePolicy(CachePolicy.DISABLED)
                .build()
            loader.execute(request)
        }
    }

    fun size(): Long = disk.size()
    fun remove(url: String) = disk.remove(url)
    fun clear() {
        loader.memoryCache?.clear()
        disk.clear()
    }

    fun resize(mb: Int) {
        disk.resize(mb)
        prefs.edit().putInt("limit_mb", mb).apply()
    }
}
