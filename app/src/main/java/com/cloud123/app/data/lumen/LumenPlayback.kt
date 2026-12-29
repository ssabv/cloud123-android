package com.cloud123.app.data.lumen

import com.cloud123.app.core.AccountStorage
import com.cloud123.app.core.ApiException
import com.cloud123.app.core.FileCategory
import com.cloud123.app.core.fileCategoryOf
import com.cloud123.app.data.FolderUploadPlanner
import com.cloud123.app.data.LibraryFile
import com.cloud123.app.data.MAX_SHARED_SAVE_ITEMS
import com.cloud123.app.data.MediaSource
import com.cloud123.app.data.SharedLinkApi
import com.cloud123.app.data.SharedLinkFile
import com.cloud123.app.data.SharedLinkRef
import com.cloud123.app.model.PanFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

internal const val LUMEN_FOLDER = "光影阁"

/** 分享引用和临时下载地址不写进个人云盘文件历史。 */
internal class LumenSelection(
    val entry: LumenEntry,
    val ref: SharedLinkRef,
    val videos: List<LibraryFile>,
    val originals: List<SharedLinkFile>,
)

internal interface LumenCloud {
    suspend fun children(ref: SharedLinkRef, parent: Long): List<SharedLinkFile>
    suspend fun download(ref: SharedLinkRef, video: SharedLinkFile, refresh: Boolean): String
    suspend fun save(ref: SharedLinkRef, roots: List<SharedLinkFile>, destination: Long)
    suspend fun clearPending(ref: SharedLinkRef)
}

internal class PanLumenCloud(
    private val links: SharedLinkApi,
    private val owner: String = AccountStorage.namespace,
) : LumenCloud {
    private suspend fun checkOwner() {
        currentCoroutineContext().ensureActive()
        if (owner != AccountStorage.namespace || owner == "guest") throw CancellationException("账号已切换")
    }

    override suspend fun children(ref: SharedLinkRef, parent: Long): List<SharedLinkFile> {
        checkOwner()
        return links.listAll(ref, parent).also { checkOwner() }
    }

    override suspend fun download(ref: SharedLinkRef, video: SharedLinkFile, refresh: Boolean): String {
        checkOwner()
        return links.downloadUrl(ref, video, refresh).also { checkOwner() }
    }

    override suspend fun clearPending(ref: SharedLinkRef) {
        checkOwner()
        links.clearSavePending(ref.shareKey, owner)
    }

    override suspend fun save(ref: SharedLinkRef, roots: List<SharedLinkFile>, destination: Long) {
        checkOwner()
        val task = links.save(ref, roots, destination, owner)
        if (task.isEmpty()) return
        try {
            checkOwner()
            links.awaitSave(task)
        } catch (failure: ApiException) {
            // 只有明确失败才解除保护。超时、取消或结果不明时不重复提交。
            links.clearSavePending(ref.shareKey, owner)
            throw failure
        }
        links.clearSavePending(ref.shareKey, owner)
    }
}

/** 播放器的临时片单。切集或重试时才取对应视频的地址，绝不查询个人文件。 */
internal class LumenPlaylist(
    private val selection: LumenSelection,
    chosen: LibraryFile,
    private val cloud: LumenCloud,
) {
    private val episodes = selection.videos.map { file ->
        PanFile(
            id = "lumen:${selection.entry.id}:${file.id}", name = file.name, isFolder = false,
            size = file.size, downloadSize = file.size, modifiedAt = 0, createdAt = 0,
            isSystem = false, parentId = "", etag = "", s3KeyFlag = "", downloadUrl = "",
            thumbnail = "", directLink = 0, liveSize = 0, liveLink = "",
        )
    }
    val initial = episodes.getOrNull(selection.videos.indexOf(chosen))
        ?: throw LumenError("选集已失效，请重新选择")

    suspend fun resolve(file: PanFile, refresh: Boolean): MediaSource {
        val index = episodes.indexOf(file)
        val original = selection.originals.getOrNull(index) ?: throw LumenError("选集已失效，请重新选择")
        val url = cloud.download(selection.ref, original, refresh)
        return MediaSource(url, emptyList(), episodes, index)
    }
}

internal class LumenPlayback(private val cloud: LumenCloud) {
    /** 浏览时不请求直链。递归读取文件夹，只为可播放的视频建立片单。 */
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
        LumenSelection(entry, ref, videos, videos.map { rows.getValue(it.id) })
    }

    fun playlist(selection: LumenSelection, chosen: LibraryFile) = LumenPlaylist(selection, chosen, cloud)

    /** 仅在用户明确选择转存后提交根层条目，服务端保留文件夹、子目录和非视频文件。 */
    suspend fun saveAll(ref: SharedLinkRef, destination: String): Int = withContext(Dispatchers.IO) {
        val target = destination.toLongOrNull()?.takeIf { it >= 0 } ?: throw LumenError("转存目录无效")
        val roots = cloud.children(ref, 0)
        if (roots.isEmpty()) throw LumenError("分享内没有可转存的内容")
        if (roots.size > MAX_SHARED_SAVE_ITEMS) throw LumenError("分享顶层项目过多，无法一次转存")
        currentCoroutineContext().ensureActive()
        cloud.save(ref, roots, target)
        roots.size
    }

    suspend fun clearPending(ref: SharedLinkRef) = withContext(Dispatchers.IO) { cloud.clearPending(ref) }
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
