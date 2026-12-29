package com.cloud123.app.data.lumen

import com.cloud123.app.core.AccountStorage
import com.cloud123.app.core.ApiException
import com.cloud123.app.core.FileCategory
import com.cloud123.app.core.fileCategoryOf
import com.cloud123.app.core.sanitizeMediaName
import com.cloud123.app.data.FileApi
import com.cloud123.app.data.FolderUploadPlanner
import com.cloud123.app.data.LibraryFile
import com.cloud123.app.data.SharedLinkApi
import com.cloud123.app.data.SharedLinkFile
import com.cloud123.app.data.SharedLinkRef
import com.cloud123.app.model.PanFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

internal const val LUMEN_FOLDER = "光影阁"

/** 只在当前详情页持有分享引用，离开页面即丢弃，不写入海报、播放记录或磁盘。 */
internal class LumenSelection(
    val entry: LumenEntry,
    val ref: SharedLinkRef,
    val videos: List<LibraryFile>,
)

internal interface LumenCloud {
    suspend fun children(ref: SharedLinkRef, parent: Long): List<SharedLinkFile>
    suspend fun files(parent: String): List<PanFile>
    suspend fun mkdir(parent: String, name: String): String
    suspend fun save(ref: SharedLinkRef, video: SharedLinkFile, parent: String)
}

internal class PanLumenCloud(
    private val links: SharedLinkApi,
    private val files: FileApi,
    private val owner: String = AccountStorage.namespace,
) : LumenCloud {
    private fun checkOwner() {
        if (owner != AccountStorage.namespace || owner == "guest") throw CancellationException("账号已切换")
    }

    override suspend fun children(ref: SharedLinkRef, parent: Long): List<SharedLinkFile> {
        checkOwner()
        return links.listAll(ref, parent)
    }

    override suspend fun files(parent: String): List<PanFile> {
        checkOwner()
        return files.listAll(parent)
    }

    override suspend fun mkdir(parent: String, name: String): String {
        checkOwner()
        return files.mkdir(parent, name)
    }

    override suspend fun save(ref: SharedLinkRef, video: SharedLinkFile, parent: String) {
        checkOwner()
        val task = links.save(ref, listOf(video), parent.toLong(), owner)
        if (task.isEmpty()) return
        try {
            checkOwner()
            links.awaitSave(task)
        } catch (failure: ApiException) {
            // awaitSave 仅在任务明确失败时抛出 ApiException。未确认的请求保留防重标记。
            links.clearSavePending(ref.shareKey, owner)
            throw failure
        }
        links.clearSavePending(ref.shareKey, owner)
    }
}

internal class LumenPlayback(private val cloud: LumenCloud) {
    /** 仅点击播放后读取分享目录，不按文件数猜集号，也不转存父文件夹。 */
    suspend fun prepare(entry: LumenEntry, ref: SharedLinkRef): LumenSelection = withContext(Dispatchers.IO) {
        val rows = mutableMapOf<String, SharedLinkFile>()
        val plan = FolderUploadPlanner.scan(FolderUploadPlanner.Node("0", LUMEN_FOLDER, true)) { parent ->
            cloud.children(ref, parent.toLong()).map { child ->
                if (rows.put(child.id, child) != null) throw LumenError("资源包含重复文件，请刷新后重试")
                FolderUploadPlanner.Node(child.id, child.name, child.isFolder)
            }
        }
        val videos = plan.files.mapNotNull { (path, id) ->
            val file = rows.getValue(id)
            if (file.isFolder || fileCategoryOf(file.name) != FileCategory.VIDEO) return@mapNotNull null
            val (season, episode) = if (entry.item.mediaType == "tv") episodeNumbers(file.name, path) else 0 to 0
            LibraryFile(file.id, file.name, file.etag, "", file.size, season, episode)
        }.sortedWith(compareBy({ it.season }, { it.episode }, { it.name }))
        if (videos.isEmpty()) throw LumenError("该资源中没有可播放的视频")
        LumenSelection(entry, ref, videos)
    }

    suspend fun saveForPlayback(selection: LumenSelection, chosen: LibraryFile): PanFile = withContext(Dispatchers.IO) {
        val video = selection.videos.singleOrNull { it == chosen } ?: throw LumenError("选集已失效，请重新选择")
        val entry = selection.entry
        val root = folder("0", LUMEN_FOLDER)
        val title = sanitizeMediaName(entry.item.title).take(60)
        val series = folder(root, "$title [${sanitizeMediaName(entry.id).take(64)}]")
        val parent = if (entry.item.mediaType == "tv") folder(series, "S${video.season}") else series
        val existing = cloud.files(parent)
        fun matching(files: List<PanFile>): PanFile? = files.firstOrNull {
            !it.isFolder && !it.trashed && it.parentId == parent && it.id.toLongOrNull()?.let { n -> n > 0 } == true &&
                it.size == video.size && it.name == video.name &&
                (video.etag.isBlank() || it.etag.equals(video.etag, ignoreCase = true))
        }
        matching(existing)?.let { return@withContext it }
        if (existing.any { it.name == video.name }) throw LumenError("转存目录有同名文件，内容无法核对，请先检查云盘")
        currentCoroutineContext().ensureActive()
        cloud.save(selection.ref, SharedLinkFile(video.id, video.name, false, video.size, video.etag), parent)
        // 任务成功后，文件列表可能稍晚更新。只重查目录，不重发转存。
        repeat(6) { attempt ->
            if (attempt > 0) delay(500L * attempt)
            matching(cloud.files(parent))?.let { return@withContext it }
        }
        throw LumenError("已转存，云盘文件尚未同步，请稍后再点播放")
    }

    private suspend fun folder(parent: String, name: String): String {
        val existing = cloud.files(parent).firstOrNull { it.parentId == parent && it.name == name }
            ?: return cloud.mkdir(parent, name)
        if (!existing.isFolder || existing.trashed || existing.isSystem) throw LumenError("同名文件占用了转存目录，请检查云盘")
        return existing.id
    }
}

private val seasonPattern = Regex("""(?i)(?:season\s*|s|第\s*)(\d{1,2})(?:\s*季|\b|e\d)""")
private val episodePattern = Regex("""(?i)e(?:p|pisode)?[ ._-]*(\d{1,4})(?!\d)|第\s*(\d{1,4})\s*[集话]""")
private val bracketEpisode = Regex("""\[(\d{1,3})]""")
private val numberedEpisode = Regex("""(?:^|[ ._-])(\d{1,3})$""")

private fun episodeNumbers(name: String, path: List<String>): Pair<Int, Int> {
    val stem = name.substringBeforeLast('.')
    val season = (path + stem).asReversed().firstNotNullOfOrNull {
        seasonPattern.find(it)?.groupValues?.get(1)?.toIntOrNull()
    } ?: 1
    val episode = (episodePattern.find(stem) ?: bracketEpisode.find(stem) ?: numberedEpisode.find(stem))
        ?.groupValues?.drop(1)?.firstNotNullOfOrNull { it.toIntOrNull() } ?: 0
    return season to episode
}
