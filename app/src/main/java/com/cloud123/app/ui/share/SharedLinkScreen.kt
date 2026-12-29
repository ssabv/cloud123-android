package com.cloud123.app.ui.share

import com.cloud123.app.ui.userMessage
import com.cloud123.app.ui.components.readPlainText

import com.cloud123.app.ui.components.copyPlainText

import androidx.compose.ui.platform.LocalContext

import com.cloud123.app.data.FastlinkImportResult
import com.cloud123.app.data.FastlinkImportStatus
import com.cloud123.app.data.FastlinkShareSelection
import com.cloud123.app.data.ParsedFastlink
import com.cloud123.app.data.SharedLinkInfo
import com.cloud123.app.ui.components.PageMessage
import com.cloud123.app.ui.components.SelectionCheck
import com.cloud123.app.ui.components.FileTypeIcon
import com.cloud123.app.ui.components.FolderIcon
import com.cloud123.app.ui.theme.MiuixSymbols
import top.yukonga.miuix.kmp.basic.BreadcrumbBar
import top.yukonga.miuix.kmp.basic.BreadcrumbItem
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.TextField
import androidx.compose.ui.unit.DpSize
import com.cloud123.app.ui.components.CloudSearch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.ProgressIndicatorDefaults
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.PaddingValues
import com.cloud123.app.ui.components.PageIconButton
import com.cloud123.app.ui.components.PageScaffold
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cloud123.app.AppGraph
import com.cloud123.app.core.ApiException
import com.cloud123.app.model.FileTypeFilter
import com.cloud123.app.data.SharedLinkFile
import com.cloud123.app.data.SharedLinkRef
import com.cloud123.app.data.lumen.displayLabel
import com.cloud123.app.data.parseSharedLink
import com.cloud123.app.data.parseFastlinkInput
import com.cloud123.app.data.community.CommunityDeadLinkApi
import com.cloud123.app.data.community.CommunityDeadLinkContext
import com.cloud123.app.data.community.DeadLinkErrorType
import com.cloud123.app.data.community.classifyDeadLinkError
import com.cloud123.app.data.community.shareKeyHash
import com.cloud123.app.data.community.shouldReportDeadLinkFromDirectory
import com.cloud123.app.ui.files.AppSheet
import com.cloud123.app.ui.files.CloudFolderPickerSheet
import com.cloud123.app.ui.theme.Control
import com.cloud123.app.ui.theme.FontSize
import com.cloud123.app.ui.theme.Radius
import com.cloud123.app.ui.theme.Space
import kotlinx.coroutines.launch

private data class SelectedSharedFile(
    val file: SharedLinkFile,
    /** 分享根目录下的相对路径；搜索结果缺少路径信息时保守使用文件名。 */
    val relativePath: String,
)

/** 自动打开的分享不回显上游错误，避免其中包含地址或提取码。 */
internal fun Throwable.shareFailureMessage(hideDetails: Boolean, fallback: String): String {
    if (this is kotlinx.coroutines.CancellationException) throw this
    return if (hideDetails) fallback else userMessage(fallback)
}

/** 普通分享保留手工输入。光影阁直接使用已解析的分享，避免拼接带提取码的网址。 */
@Composable
fun SharedLinkScreen(
    onClose: () -> Unit,
    initialLink: String? = null,
    lumenShare: SharedLinkRef? = null,
) {
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboard.current
    val context = LocalContext.current
    var input by remember { mutableStateOf("") }
    var ref by remember { mutableStateOf(lumenShare) }
    var communityTid by remember { mutableStateOf<String?>(null) }
    var communityReplacedLinkHashes by remember { mutableStateOf<Set<String>>(emptySet()) }
    var info by remember { mutableStateOf<com.cloud123.app.data.SharedLinkInfo?>(null) }
    var pwdRequired by remember { mutableStateOf(false) }
    var pwdInput by remember { mutableStateOf("") }
    var files by remember { mutableStateOf<List<SharedLinkFile>>(emptyList()) }
    val crumbs = remember { mutableStateListOf<Pair<Long, String>>(0L to "分享根目录") }
    var loading by remember { mutableStateOf(lumenShare != null) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    val suppressSensitiveErrors = lumenShare != null || !initialLink.isNullOrBlank()
    var toast by remember { mutableStateOf("") }
    var searchMode by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var searchNext by remember { mutableStateOf("-1") }
    var browseSnapshot by remember { mutableStateOf<List<SharedLinkFile>>(emptyList()) }
    var pickerOpen by remember { mutableStateOf(false) }
    // id 作为稳定键，目录切换和搜索结果变化都不清除已勾选项。
    val selected = remember { mutableStateMapOf<String, SelectedSharedFile>() }
    var saveOutcomeUnknown by remember { mutableStateOf(false) }
    var confirmClearSavePending by remember { mutableStateOf(false) }
    var generating by remember { mutableStateOf(false) }
    var generatedLink by remember { mutableStateOf("") }
    var generatedJson by remember { mutableStateOf("") }
    var generatedFileCount by remember { mutableStateOf(0) }
    var generatedMissingEtag by remember { mutableStateOf(0) }
    var generatedUnavailableItems by remember { mutableStateOf<List<String>>(emptyList()) }
    var importInput by remember { mutableStateOf("") }
    var parsedImport by remember { mutableStateOf<ParsedFastlink?>(null) }
    var importResult by remember { mutableStateOf<FastlinkImportResult?>(null) }
    var importing by remember { mutableStateOf(false) }
    var importProgress by remember { mutableStateOf("") }
    var importTargetFolderId by remember { mutableStateOf("0") }
    var pickerForImport by remember { mutableStateOf(false) }

    var requestVersion by remember { mutableStateOf(0) }
    fun reportDeadIfDefinitive(target: SharedLinkRef, problem: Throwable) {
        val tid = communityTid ?: return
        val errorType = classifyDeadLinkError(problem.message, (problem as? ApiException)?.code ?: 0) ?: return
        scope.launch { CommunityDeadLinkApi.reportDead(tid, target.shareKey, errorType) }
    }

    fun load(target: SharedLinkRef, parentId: Long) {
        val version = ++requestVersion
        files = emptyList()
        loading = true
        error = ""
        scope.launch {
            runCatching { AppGraph.sharedLinks.listAll(target, parentId) }
                .onSuccess {
                    if (version == requestVersion) {
                        files = it
                        // 社区帖子的分享能打开但根目录是空的，资源等于没了，按失效上报。
                        if (it.isEmpty() && shouldReportDeadLinkFromDirectory(parentId)) {
                            communityTid?.let { tid ->
                                scope.launch {
                                    CommunityDeadLinkApi.reportDead(tid, target.shareKey, DeadLinkErrorType.DELETED)
                                }
                            }
                        }
                    }
                }
                .onFailure {
                    if (it is kotlinx.coroutines.CancellationException) throw it
                    if (version != requestVersion) return@onFailure
                    if (lumenShare == null && info?.hasPwd == true && target.sharePwd.isNotEmpty() &&
                        (it.message.orEmpty().contains("提取码") || it.message.orEmpty().contains("密码"))) {
                        ref = target.copy(sharePwd = "")
                        pwdRequired = true
                        toast = if (suppressSensitiveErrors) "无法打开分享，请检查链接后重试" else it.userMessage("提取码错误")
                    } else {
                        if (shouldReportDeadLinkFromDirectory(parentId)) reportDeadIfDefinitive(target, it)
                        error = if (suppressSensitiveErrors) "无法打开分享，请检查链接后重试" else it.userMessage("打开分享失败")
                    }
                }
            if (version == requestVersion) loading = false
        }
    }

    fun openShare(parsed: SharedLinkRef) {
        val currentHash = if (lumenShare == null) runCatching { shareKeyHash(parsed.shareKey) }.getOrNull() else null
        val transferContext = currentHash?.let(CommunityDeadLinkContext::consume)
        communityTid = transferContext?.tid
        communityReplacedLinkHashes = transferContext?.replacedLinkHashes.orEmpty()
        val version = ++requestVersion
        searchMode = false; searchQuery = ""; searchNext = "-1"
        files = emptyList()
        error = ""
        ref = parsed
        info = null
        pwdRequired = false
        pwdInput = ""
        selected.clear()
        saveOutcomeUnknown = AppGraph.sharedLinks.isSavePending(parsed.shareKey)
        confirmClearSavePending = false
        crumbs.clear()
        crumbs.add(Pair(0L, "分享根目录"))
        loading = true
        scope.launch {
            runCatching { AppGraph.sharedLinks.info(parsed) }
                .onSuccess { loaded ->
                    if (version != requestVersion) return@onSuccess
                    info = if (lumenShare == null) loaded else loaded.copy(
                        shareName = lumenShare.displayLabel(loaded.shareName, "光影阁分享"),
                        sharerName = lumenShare.displayLabel(loaded.sharerName, ""),
                    )
                    when {
                        loaded.expired -> {
                            communityTid?.let { tid ->
                                scope.launch { CommunityDeadLinkApi.reportDead(tid, parsed.shareKey, DeadLinkErrorType.EXPIRED) }
                            }
                            error = "分享已过期"
                            loading = false
                        }
                        loaded.hasPwd && parsed.sharePwd.isEmpty() -> {
                            if (lumenShare != null) error = "无法打开光影阁分享，请返回详情后重试"
                            else pwdRequired = true
                            loading = false
                        }
                        else -> load(parsed, 0)
                    }
                }
                .onFailure {
                    if (it is kotlinx.coroutines.CancellationException) throw it
                    if (version != requestVersion) return@onFailure
                    reportDeadIfDefinitive(parsed, it)
                    error = it.shareFailureMessage(suppressSensitiveErrors, "分享不存在或已失效")
                    loading = false
                }
        }
    }

    fun openLink(text: String) {
        val parsed = parseSharedLink(text)
        if (parsed == null) {
            error = "未识别到 123 云盘分享链接"
            return
        }
        openShare(parsed)
    }

    LaunchedEffect(initialLink, lumenShare) {
        if (lumenShare != null) openShare(lumenShare)
        else if (!initialLink.isNullOrBlank()) openLink(initialLink)
    }

    fun enterSearch(query: String) {
        val target = ref ?: return
        if (query.isBlank()) return
        val version = ++requestVersion
        if (!searchMode) browseSnapshot = files
        searchMode = true
        searchQuery = query
        searchNext = "-1"
        loading = true
        error = ""
        scope.launch {
            runCatching { AppGraph.sharedLinks.searchAll(target, query) }
                .onSuccess {
                    if (version != requestVersion) return@onSuccess
                    files = it
                    searchNext = "-1"
                }
                .onFailure {
                    if (it is kotlinx.coroutines.CancellationException) throw it
                    if (version == requestVersion) error = it.shareFailureMessage(suppressSensitiveErrors, "搜索失败")
                }
            if (version == requestVersion) loading = false
        }
    }

    fun exitSearch() {
        searchMode = false
        searchQuery = ""
        searchNext = "-1"
        val target = ref
        if (target != null) {
            // 取消搜索后按当前面包屑重新拉目录，避免沿用搜索前的旧快照（含返回时的并发响应）。
            load(target, crumbs.lastOrNull()?.first ?: 0L)
        } else {
            files = browseSnapshot
        }
    }

    fun save(destination: String) {
        if (saving) return
        if (saveOutcomeUnknown) {
            toast = "上次转存结果尚未确认；请先检查目标目录，重新打开分享后再操作"
            return
        }
        val target = ref ?: return
        val saveTarget = destination.toLongOrNull()?.takeIf { it >= 0 }
        if (saveTarget == null) {
            toast = "转存目录无效，请重新选择"
            return
        }
        val snapshot = selected.values.toList()
        if (snapshot.isEmpty()) {
            toast = "请先选择要转存的内容"
            return
        }
        saving = true
        val saveAccount = com.cloud123.app.core.AccountStorage.namespace
        scope.launch {
            var requestAccepted = false
            runCatching {
                val picked = AppGraph.sharedLinks.normalizeSelection(target, snapshot.map { it.file })
                require(picked.isNotEmpty()) { "没有可转存的选中项" }
                val taskId = AppGraph.sharedLinks.save(target, picked, saveTarget, saveAccount)
                requestAccepted = true
                try {
                    AppGraph.sharedLinks.awaitSave(taskId)
                } catch (failure: ApiException) {
                    // 只有轮询明确返回任务失败才解除保护，超时和中断仍需用户核对。
                    AppGraph.sharedLinks.clearSavePending(target.shareKey, saveAccount)
                    requestAccepted = false
                    throw failure
                }
                AppGraph.sharedLinks.clearSavePending(target.shareKey, saveAccount)
                picked
            }.onSuccess { picked ->
                toast = "已转存 ${picked.size} 项到我的云盘"
                selected.clear()
                saveOutcomeUnknown = false
                communityTid?.let { tid ->
                    scope.launch {
                        CommunityDeadLinkApi.reportAlive(tid, target.shareKey)
                        communityReplacedLinkHashes.forEach { oldHash ->
                            CommunityDeadLinkApi.reportAliveHash(tid, oldHash)
                        }
                    }
                }
            }.onFailure { error ->
                if (error is kotlinx.coroutines.CancellationException) throw error
                if (requestAccepted || error is com.cloud123.app.data.SaveResultPending) {
                    saveOutcomeUnknown = true
                    toast = "${error.shareFailureMessage(suppressSensitiveErrors, "转存结果不明")}；请核对云盘后再决定下一步"
                } else {
                    toast = "转存失败：${error.shareFailureMessage(suppressSensitiveErrors, "请稍后重试")}"
                }
            }
            saving = false
        }
    }

    fun generateFastlink() {
        if (generating || saving) return
        val target = ref ?: return
        if (selected.isEmpty() && searchMode) {
            toast = "搜索模式下请先勾选要生成秒传的文件"
            return
        }
        val snapshot = if (selected.isNotEmpty()) {
            selected.values.toList()
        } else {
            val base = crumbs.drop(1).map { it.second }
            files.map { file ->
                SelectedSharedFile(file, (base + file.name).joinToString("/"))
            }
        }
        if (snapshot.isEmpty()) {
            toast = "当前目录没有可生成的分享内容"
            return
        }
        generating = true
        generatedLink = ""
        generatedJson = ""
        generatedUnavailableItems = emptyList()
        scope.launch {
            runCatching {
                val normalized = if (selected.isEmpty()) snapshot.map { it.file }.distinctBy { it.id }
                    else AppGraph.sharedLinks.normalizeSelection(target, snapshot.map { it.file })
                val normalizedIds = normalized.mapTo(mutableSetOf()) { it.id }
                val picks = snapshot.filter { it.file.id in normalizedIds }
                val collection = AppGraph.fastlinkImporter.collectShareRecords(
                    sharedLinks = AppGraph.sharedLinks,
                    ref = target,
                    selected = picks.map { FastlinkShareSelection(it.file, it.relativePath) },
                ) { scanned, name ->
                    val label = lumenShare?.displayLabel(name, "文件") ?: name
                    toast = "正在读取分享校验信息 $scanned 项：$label"
                }
                // 秒传 JSON 含完整路径，避免将子目录名中的分享信息写入种子或剪贴板。
                if (lumenShare != null && collection.files.any { lumenShare.displayLabel(it.path, "").isEmpty() }) {
                    throw IllegalArgumentException("分享路径包含敏感信息")
                }
                val generated = if (collection.files.isEmpty()) null else AppGraph.fastlink.generateFromEntries(
                    name = info?.shareName.orEmpty().ifBlank { "分享秒传" },
                    entries = collection.files,
                )
                generated to collection
            }.onSuccess { (generated, collection) ->
                generatedLink = generated?.link.orEmpty()
                generatedJson = generated?.json.orEmpty()
                generatedFileCount = collection.files.size
                generatedMissingEtag = collection.missingEtag
                generatedUnavailableItems = collection.unusablePaths.map { path ->
                    lumenShare?.displayLabel(path, "已隐藏路径") ?: path
                }.ifEmpty {
                    if (generated == null) listOf("未找到可导出的文件；所选目录可能为空") else emptyList()
                }
                toast = if (generated == null) "没有可靠 etag/size，无法生成秒传；请查看未导出文件清单"
                    else if (collection.missingEtag > 0) "秒传已生成；${collection.missingEtag} 个文件缺少可靠 etag/size"
                    else "秒传已生成（${collection.files.size} 个文件）"
            }.onFailure { error ->
                if (error is kotlinx.coroutines.CancellationException) throw error
                toast = "生成秒传失败：${error.shareFailureMessage(suppressSensitiveErrors, "请稍后重试")}"
            }
            generating = false
        }
    }

    fun startImport() {
        if (importing) return
        if (importResult != null) {
            toast = "本次内容已有操作结果；请只重试明确失败项，或核对云端后清空重开"
            return
        }
        val parsed = try {
            parseFastlinkInput(importInput)
        } catch (error: Exception) {
            toast = error.userMessage("秒传内容解析失败")
            return
        }
        if (parsed.files.isEmpty()) {
            toast = "没有可导入的有效秒传条目（无效 ${parsed.invalid} 项）"
            return
        }
        parsedImport = parsed
        importProgress = "解析成功：${parsed.files.size} 个有效条目，${parsed.invalid} 个无效条目已跳过；重名不覆盖。"
        pickerForImport = true
        pickerOpen = true
    }

    fun runImport(targetFolderId: String, retry: Boolean = false) {
        if (importing) return
        val parsed = parsedImport
        val previous = importResult
        if (!retry && parsed == null) {
            toast = "请先解析秒传内容"
            return
        }
        if (retry && previous?.retryableCount == 0) {
            toast = "没有可安全重试的明确失败项"
            return
        }
        importTargetFolderId = targetFolderId
        importing = true
        importProgress = if (retry) "正在只重试明确失败项…" else "正在导入…"
        scope.launch {
            runCatching {
                val progress: (Int, Int, String) -> Unit = { done, total, name ->
                    importProgress = "正在秒传 $done/$total：$name"
                }
                if (retry) {
                    AppGraph.fastlinkImporter.retryFailed(previous!!, importTargetFolderId, progress)
                } else {
                    AppGraph.fastlinkImporter.importParsed(parsed!!, importTargetFolderId, progress)
                }
            }.onSuccess { report ->
                importResult = report
                importProgress = "完成：成功 ${report.succeeded}，未命中 ${report.misses}，失败 ${report.failures}，结果不明 ${report.unknown}"
                toast = importProgress
            }.onFailure { error ->
                if (error is kotlinx.coroutines.CancellationException) throw error
                importProgress = "导入未完成：${error.userMessage("请检查目标目录")}"
                toast = importProgress
            }
            importing = false
        }
    }

    fun resetImport() {
        if (importing) return
        importInput = ""
        parsedImport = null
        importResult = null
        importProgress = ""
        importTargetFolderId = "0"
    }

    BackHandler {
        if (searchMode) {
            exitSearch()
        } else if (crumbs.size > 1) {
            crumbs.removeAt(crumbs.lastIndex)
            ref?.let { load(it, crumbs.last().first) }
        } else {
            onClose()
        }
    }

    Box(Modifier.fillMaxSize().background(MiuixTheme.colorScheme.background)) {
        SharedLinkContent(
            input = input,
            hasLink = ref != null,
            crumbs = if (lumenShare == null) crumbs else crumbs.map { (id, name) ->
                id to lumenShare.displayLabel(name, "文件夹 $id")
            },
            files = files,
            fileLabel = { file ->
                lumenShare?.displayLabel(file.name, if (file.isFolder) "文件夹 ${file.id}" else "文件 ${file.id}")
                    ?: file.name
            },
            selected = selected.keys.toList(),
            info = info,
            searchMode = searchMode,
            searchQuery = searchQuery,
            pwdRequired = lumenShare == null && pwdRequired,
            pwdInput = pwdInput,
            saving = saving,
            loading = loading,
            error = error,
            saveOutcomeUnknown = saveOutcomeUnknown,
            generating = generating,
            importInput = importInput,
            importBusy = importing,
            importProgress = importProgress,
            importResult = importResult,
            onClose = onClose,
            onRefresh = {
                ref?.let { current ->
                    when {
                        info == null || info?.expired == true || (info?.hasPwd == true && current.sharePwd.isEmpty()) ->
                            openShare(current)
                        searchMode -> enterSearch(searchQuery)
                        else -> load(current, crumbs.last().first)
                    }
                }
            },
            onInput = { input = it },
            onPaste = {
                scope.launch {
                    val text = clipboard.readPlainText(context)
                    input = text
                    if (text.isNotEmpty()) openLink(text)
                }
            },
            onOpen = { openLink(input) },
            onCrumb = jump@{ index ->
                val crumb = crumbs.getOrNull(index) ?: return@jump
                while (crumbs.size > index + 1) crumbs.removeAt(crumbs.lastIndex)
                ref?.let { load(it, crumb.first) }
            },
            onSearchQuery = { searchQuery = it },
            onSearch = ::enterSearch,
            onExitSearch = { searchQuery = ""; exitSearch() },
            onPassword = { pwdInput = it },
            onUnlock = unlock@{
                val base = ref ?: return@unlock
                if (pwdInput.isBlank()) {
                    toast = "请输入提取码"
                    return@unlock
                }
                val next = base.copy(sharePwd = pwdInput.trim())
                ref = next
                pwdRequired = false
                load(next, 0)
            },
            onCheck = { file ->
                if (selected.containsKey(file.id)) {
                    selected.remove(file.id)
                } else if (!com.cloud123.app.data.sharedSaveSelectionFits(selected.size, 1)) {
                    toast = "单次最多勾选 ${com.cloud123.app.data.MAX_SHARED_SAVE_ITEMS} 项，请先取消部分项目"
                } else {
                    val path = if (searchMode) file.name else (crumbs.drop(1).map { it.second } + file.name).joinToString("/")
                    selected[file.id] = SelectedSharedFile(file, path)
                }
            },
            onFolder = { file ->
                if (searchMode) {
                    searchMode = false; searchNext = "-1"; searchQuery = ""
                    // 搜索结果的父路径未知时从分享根目录开始，避免伪造当前位置。
                    crumbs.clear(); crumbs.add(0L to "分享根目录")
                }
                crumbs.add(Pair(file.id.toLongOrNull() ?: 0L, file.name))
                ref?.let { load(it, file.id.toLongOrNull() ?: 0L) }
            },
            onSelectAll = {
                val allVisibleSelected = files.isNotEmpty() && files.all { selected.containsKey(it.id) }
                if (allVisibleSelected) {
                    files.forEach { selected.remove(it.id) }
                } else {
                    val additional = files.count { it.id !in selected }
                    if (!com.cloud123.app.data.sharedSaveSelectionFits(selected.size, additional)) {
                        toast = "单次最多勾选 ${com.cloud123.app.data.MAX_SHARED_SAVE_ITEMS} 项，请先取消部分项目"
                    } else {
                        files.forEach { file ->
                            val path = if (searchMode) file.name else (crumbs.drop(1).map { it.second } + file.name).joinToString("/")
                            selected[file.id] = SelectedSharedFile(file, path)
                        }
                    }
                }
            },
            onSave = {
                if (saveOutcomeUnknown) {
                    toast = "上次转存结果不明；先检查目标目录，再解除保护"
                } else if (selected.isEmpty()) {
                    toast = "请先选择要转存的内容"
                } else {
                    pickerForImport = false
                    pickerOpen = true
                }
            },
            onClearSavePending = { confirmClearSavePending = true },
            onGenerateFastlink = ::generateFastlink,
            onImportInput = { value ->
                importInput = value
                if (parsedImport != null || importResult != null) {
                    parsedImport = null
                    importResult = null
                    importProgress = "内容已修改，请重新解析"
                }
            },
            onImportPaste = {
                scope.launch {
                    val text = clipboard.readPlainText(context)
                    if (text.isNotEmpty()) {
                        importInput = text
                        parsedImport = null
                        importResult = null
                        importProgress = "已粘贴；请解析后选择导入目录"
                    }
                }
            },
            onImport = ::startImport,
            onRetryImport = { runImport(importTargetFolderId, retry = true) },
            onResetImport = ::resetImport,
        )

        if (confirmClearSavePending) {
            OverlayDialog(
                show = true,
                title = "解除转存重复提交保护？",
                onDismissRequest = { confirmClearSavePending = false },
            ) {
                Column(Modifier.fillMaxWidth()) {
                    Text("只有在检查目标目录并确认上次没有转存结果后，才解除此保护。否则再次提交可能产生重复文件。", color = MiuixTheme.colorScheme.onSurface)
                    Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TextButton(
                            modifier = Modifier.weight(1f), text = "保留保护",
                            onClick = { confirmClearSavePending = false },
                            colors = ButtonDefaults.textButtonColors(),
                            insideMargin = PaddingValues(horizontal = 8.dp, vertical = 4.dp), minWidth = 0.dp,
                        )
                        TextButton(
                            modifier = Modifier.weight(1f), text = "确认后解除",
                            onClick = {
                                val shareKey = ref?.shareKey
                                if (shareKey == null) {
                                    toast = "当前分享已关闭，未解除保护"
                                } else {
                                    try {
                                        val cleared = AppGraph.sharedLinks.clearSavePending(shareKey)
                                        saveOutcomeUnknown = AppGraph.sharedLinks.isSavePending(shareKey)
                                        toast = when {
                                            !saveOutcomeUnknown && cleared -> "已解除保护；请再次确认目标目录后再提交"
                                            !saveOutcomeUnknown -> "待核对记录已不存在，保护已解除"
                                            else -> "未能解除保护，请稍后重试"
                                        }
                                    } catch (failure: Exception) {
                                        toast = failure.shareFailureMessage(suppressSensitiveErrors, "解除保护失败，请重试")
                                    }
                                }
                                confirmClearSavePending = false
                            },
                            colors = ButtonDefaults.textButtonColors(color = Color.Transparent, textColor = MiuixTheme.colorScheme.error),
                            insideMargin = PaddingValues(horizontal = 8.dp, vertical = 4.dp), minWidth = 0.dp,
                        )
                    }
                }
            }
        }

        if (pickerOpen) {
            CloudFolderPickerSheet(
                title = if (pickerForImport) "选择秒传导入位置" else "选择转存位置",
                confirmText = if (pickerForImport) "导入到这里" else "转存到这里",
                onDismiss = { if (!saving && !importing) pickerOpen = false },
                busy = saving || importing,
                header = if (pickerForImport) {
                    {
                        parsedImport?.let { parsed ->
                            Text("${parsed.files.size} 个有效条目；${parsed.invalid} 个无效条目已跳过。重名不覆盖，秒传未命中不会补传。", fontSize = FontSize.caption, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                            parsed.files.take(5).forEach { entry ->
                                Text("${entry.path} · ${formatSharedSize(entry.size)}", fontSize = FontSize.caption, color = MiuixTheme.colorScheme.onSurfaceVariantSummary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (parsed.files.size > 5) Text("还有 ${parsed.files.size - 5} 项…", fontSize = FontSize.caption, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                        }
                    }
                } else null,
                onPick = { destination, _ ->
                    pickerOpen = false
                    if (pickerForImport) {
                        pickerForImport = false
                        runImport(destination)
                    } else {
                        save(destination)
                    }
                },
            )
        }

        if (generatedLink.isNotEmpty() || generatedUnavailableItems.isNotEmpty()) {
            AppSheet(onDismiss = { generatedLink = ""; generatedJson = ""; generatedUnavailableItems = emptyList() }, scrollable = true) {
                Text(if (generatedLink.isNotEmpty()) "分享秒传已生成" else "无法生成秒传", fontSize = FontSize.titleCompact, fontWeight = FontWeight.Medium, color = MiuixTheme.colorScheme.onSurface)
                Spacer(Modifier.height(Space.sm))
                Text("${generatedFileCount} 个文件可生成；${generatedMissingEtag} 个缺少可靠 etag/size", fontSize = FontSize.caption, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                if (generatedUnavailableItems.isNotEmpty()) {
                    Spacer(Modifier.height(Space.xs))
                    Text("未导出项目：", fontSize = FontSize.caption, fontWeight = FontWeight.Medium, color = MiuixTheme.colorScheme.onSurface)
                    generatedUnavailableItems.take(20).forEach { path ->
                        Text(path, fontSize = FontSize.caption, color = MiuixTheme.colorScheme.error, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (generatedUnavailableItems.size > 20) Text("还有 ${generatedUnavailableItems.size - 20} 项未列出", fontSize = FontSize.caption, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                }
                if (generatedLink.isNotEmpty()) {
                    Spacer(Modifier.height(Space.xs))
                    androidx.compose.foundation.text.selection.SelectionContainer {
                        Text(generatedLink, fontSize = FontSize.caption, color = MiuixTheme.colorScheme.onSurface)
                    }
                    Spacer(Modifier.height(Space.sm))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    Button(
                        onClick = {
                            scope.launch { clipboard.copyPlainText(generatedLink) }
                            toast = "已复制秒传链接"
                        },
                        modifier = Modifier.weight(1f).height(Control.buttonHeight),
                        colors = ButtonDefaults.buttonColorsPrimary(),
                        insideMargin = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    ) { Text("复制链接", fontSize = FontSize.body, color = MiuixTheme.colorScheme.onPrimary) }
                    Button(
                        onClick = {
                            scope.launch { clipboard.copyPlainText(generatedJson) }
                            toast = "已复制秒传 JSON"
                        },
                        modifier = Modifier.weight(1f).height(Control.buttonHeight),
                        insideMargin = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    ) { Text("复制 JSON", fontSize = FontSize.body) }
                    }
                    Spacer(Modifier.height(Space.sm))
                    androidx.compose.foundation.text.selection.SelectionContainer {
                        Text(
                            generatedJson.take(4000) + if (generatedJson.length > 4000) "\n…（已截断，复制按钮复制完整 JSON）" else "",
                            fontSize = FontSize.caption,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.heightIn(max = 240.dp),
                        )
                    }
                }
            }
        }

        if (toast.isNotEmpty()) {
            LaunchedEffect(toast) {
                kotlinx.coroutines.delay(2200)
                toast = ""
            }
            PageMessage(toast, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 80.dp))
        }
    }
}

@Composable
private fun SharedFileRow(
    file: SharedLinkFile,
    label: String,
    checked: Boolean,
    onCheck: () -> Unit,
    onOpen: (() -> Unit)?,
) {
    BasicComponent(
        title = label,
        summary = if (file.isFolder) null else formatSharedSize(file.size),
        startAction = {
            if (file.isFolder) FolderIcon(width = Control.listFileIcon)
            else FileTypeIcon(fileName = label, size = Control.listFileIcon)
            Spacer(Modifier.width(Space.sm))
        },
        endActions = { SelectionCheck(checked, onClick = onCheck) },
        onClick = { onOpen?.invoke() ?: onCheck() },
    )
}

private fun formatSharedSize(size: Long): String {
    if (size <= 0) return "—"
    val units = arrayOf("B", "KB", "MB", "GB", "TB")
    var value = size.toDouble()
    var index = 0
    while (value >= 1024 && index < units.lastIndex) {
        value /= 1024
        index++
    }
    return if (index == 0) "${size}B" else String.format(java.util.Locale.US, "%.1f%s", value, units[index])
}

@Composable
internal fun SharedLinkContent(
    input: String,
    hasLink: Boolean,
    crumbs: List<Pair<Long, String>>,
    files: List<SharedLinkFile>,
    fileLabel: (SharedLinkFile) -> String,
    selected: List<String>,
    info: SharedLinkInfo?,
    searchMode: Boolean,
    searchQuery: String,
    pwdRequired: Boolean,
    pwdInput: String,
    saving: Boolean,
    loading: Boolean,
    error: String,
    saveOutcomeUnknown: Boolean,
    generating: Boolean,
    importInput: String,
    importBusy: Boolean,
    importProgress: String,
    importResult: FastlinkImportResult?,
    onClose: () -> Unit,
    onRefresh: () -> Unit,
    onInput: (String) -> Unit,
    onPaste: () -> Unit,
    onOpen: () -> Unit,
    onCrumb: (Int) -> Unit,
    onSearchQuery: (String) -> Unit,
    onSearch: (String) -> Unit,
    onExitSearch: () -> Unit,
    onPassword: (String) -> Unit,
    onUnlock: () -> Unit,
    onCheck: (SharedLinkFile) -> Unit,
    onFolder: (SharedLinkFile) -> Unit,
    onSelectAll: () -> Unit,
    onSave: () -> Unit,
    onClearSavePending: () -> Unit,
    onGenerateFastlink: () -> Unit,
    onImportInput: (String) -> Unit,
    onImportPaste: () -> Unit,
    onImport: () -> Unit,
    onRetryImport: () -> Unit,
    onResetImport: () -> Unit,
) {
    PageScaffold(
        title = "转存分享",
        scrollState = if (!hasLink) rememberScrollState() else null,
        onBack = onClose,
        actions = {
            if (hasLink) {
                PageIconButton(onClick = onRefresh) {
                    Icon(MiuixSymbols.refresh, "刷新", Modifier.size(23.dp))
                }
            }
        },
    ) {

        if (!hasLink) {
            Column(Modifier.padding(horizontal = Space.md, vertical = Space.sm)) {
                Text("打开分享", fontSize = FontSize.sub, fontWeight = FontWeight.Medium, color = MiuixTheme.colorScheme.onSurface)
                Spacer(Modifier.height(Space.xs))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(Radius.sm))
                        .background(MiuixTheme.colorScheme.surface)
                        .padding(horizontal = Space.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextField(
                        value = input,
                        onValueChange = onInput,
                        modifier = Modifier.weight(1f),
                        label = "粘贴 123 分享链接",
                        useLabelAsPlaceholder = true,
                        singleLine = true,
                        insideMargin = DpSize(12.dp, 10.dp),
                        textStyle = TextStyle(fontSize = FontSize.body, color = MiuixTheme.colorScheme.onSurface),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    )
                    IconButton(onClick = onPaste, modifier = Modifier.size(Control.touch)) {
                        Icon(MiuixSymbols.paste, contentDescription = "粘贴分享链接", modifier = Modifier.size(24.dp), tint = MiuixTheme.colorScheme.primary)
                    }
                }
                Spacer(Modifier.height(Space.sm))
                Button(
                    onClick = onOpen,
                    enabled = input.isNotBlank() && !loading,
                    modifier = Modifier.fillMaxWidth().height(Control.buttonHeight),
                    colors = ButtonDefaults.buttonColorsPrimary(),
                    insideMargin = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                ) { Text(if (loading) "正在打开…" else "打开分享", fontSize = FontSize.body, color = MiuixTheme.colorScheme.onPrimary) }
                if (error.isNotEmpty()) {
                    Spacer(Modifier.height(Space.sm))
                    Text(error, fontSize = FontSize.caption, color = MiuixTheme.colorScheme.error)
                }

                Spacer(Modifier.height(Space.lg))
                HorizontalDivider(thickness = Control.hairline, color = MiuixTheme.colorScheme.dividerLine)
                Spacer(Modifier.height(Space.md))
                Text("秒传转存导入", fontSize = FontSize.sub, fontWeight = FontWeight.Medium, color = MiuixTheme.colorScheme.onSurface)
                Spacer(Modifier.height(Space.xs))
                Text(
                    "支持 JSON、123FLCP/123FSLink V1/V2、.123share 和多条链接。重名不覆盖、不自动保留副本；秒传未命中不会下载补传。二级种子会保留在目标目录，不自动删除。",
                    fontSize = FontSize.caption,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                Spacer(Modifier.height(Space.sm))
                TextField(
                    value = importInput,
                    onValueChange = onImportInput,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 96.dp, max = 210.dp),
                    label = "粘贴秒传 JSON / 链接",
                    useLabelAsPlaceholder = true,
                    singleLine = false,
                    insideMargin = DpSize(12.dp, 10.dp),
                    textStyle = TextStyle(fontSize = FontSize.caption, color = MiuixTheme.colorScheme.onSurface),
                )
                Spacer(Modifier.height(Space.xs))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(text = "粘贴", onClick = onImportPaste, enabled = !importBusy)
                    Button(
                        onClick = onImport,
                        enabled = importInput.isNotBlank() && !importBusy,
                        modifier = Modifier.weight(1f).height(Control.buttonHeight),
                        colors = ButtonDefaults.buttonColorsPrimary(),
                        insideMargin = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    ) { Text(if (importBusy) "正在导入…" else "解析并选择目录", fontSize = FontSize.body, color = MiuixTheme.colorScheme.onPrimary) }
                }
                if (importProgress.isNotBlank()) {
                    Spacer(Modifier.height(Space.xs))
                    Text(importProgress, fontSize = FontSize.caption, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                }
                importResult?.let { result ->
                    Spacer(Modifier.height(Space.sm))
                    Text(
                        "成功 ${result.succeeded} · 未命中 ${result.misses} · 失败 ${result.failures} · 结果不明 ${result.unknown} · 无效 ${result.invalid}",
                        fontSize = FontSize.caption,
                        fontWeight = FontWeight.Medium,
                        color = MiuixTheme.colorScheme.onSurface,
                    )
                    if (result.retainedSeeds.isNotEmpty()) {
                        Text("种子已保留：${result.retainedSeeds.joinToString("、")}", fontSize = FontSize.caption, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                    }
                    result.items.take(20).forEach { item ->
                        val label = when (item.status) {
                            FastlinkImportStatus.SUCCESS -> "成功"
                            FastlinkImportStatus.MISS -> "未命中"
                            FastlinkImportStatus.FAILED -> "失败"
                            FastlinkImportStatus.UNKNOWN -> "结果不明"
                        }
                        Text("$label：${item.entry.path}${item.message.takeIf(String::isNotBlank)?.let { "（$it）" }.orEmpty()}", fontSize = FontSize.caption, color = if (item.status == FastlinkImportStatus.UNKNOWN || item.status == FastlinkImportStatus.FAILED) MiuixTheme.colorScheme.error else MiuixTheme.colorScheme.onSurfaceVariantSummary)
                    }
                    if (result.items.size > 20) Text("其余 ${result.items.size - 20} 项请按统计信息核对", fontSize = FontSize.caption, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                        if (result.retryableCount > 0) {
                            TextButton(text = "仅重试明确失败 ${result.retryableCount} 项", onClick = onRetryImport, enabled = !importBusy)
                        }
                        TextButton(text = "清空 / 新建", onClick = onResetImport, enabled = !importBusy)
                    }
                }
            }

        } else {
            if (!searchMode) {
                BreadcrumbBar(
                    items = crumbs.map { BreadcrumbItem(path = it.first.toString(), text = it.second) },
                    onItemClick = onCrumb,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Space.md, vertical = Space.xs),
                )
            }

            info?.let { meta ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Space.md, vertical = Space.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = meta.shareName.ifEmpty { "分享内容" },
                        fontSize = FontSize.sub,
                        fontWeight = FontWeight.Medium,
                        color = MiuixTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (meta.sharerName.isNotEmpty()) {
                        Text(meta.sharerName, fontSize = FontSize.caption, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                    }
                }
            }

            if (!pwdRequired) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        CloudSearch(searchQuery, onSearchQuery, "搜索分享内容", onSearch = onSearch)
                    }
                    if (searchMode || searchQuery.isNotEmpty()) {
                        TextButton(text = "取消", onClick = onExitSearch)
                    } else {
                        TextButton(text = "搜索", onClick = { onSearch(searchQuery) })
                    }
                }
            }

            if (pwdRequired) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Space.md, vertical = Space.lg),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("请输入提取码", fontSize = FontSize.titleCompact, fontWeight = FontWeight.Medium, color = MiuixTheme.colorScheme.onSurface)
                    Spacer(Modifier.height(Space.sm))
                    TextField(
                        value = pwdInput,
                        onValueChange = onPassword,
                        modifier = Modifier.fillMaxWidth(0.8f),
                        label = "提取码",
                        useLabelAsPlaceholder = true,
                        singleLine = true,
                        insideMargin = DpSize(12.dp, 10.dp),
                        textStyle = TextStyle(fontSize = FontSize.body, color = MiuixTheme.colorScheme.onSurface),
                    )
                    Spacer(Modifier.height(Space.sm))
                    Button(
                        onClick = onUnlock,
                        colors = ButtonDefaults.buttonColorsPrimary(),
                        insideMargin = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Text("打开分享", fontSize = FontSize.body, color = MiuixTheme.colorScheme.onPrimary)
                    }
                }
            } else when {
                loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        strokeWidth = 2.5.dp,
                        colors = ProgressIndicatorDefaults.progressIndicatorColors(
                            foregroundColor = MiuixTheme.colorScheme.primary,
                        ),
                    )
                }
                error.isNotEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(error, fontSize = FontSize.sub, color = MiuixTheme.colorScheme.error)
                }
                files.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("分享内容为空", fontSize = FontSize.sub, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                }
                else -> LazyColumn(Modifier.weight(1f)) {
                    items(files, key = { it.id }) { file ->
                        SharedFileRow(
                            file = file,
                            label = fileLabel(file),
                            checked = file.id in selected,
                            onCheck = { onCheck(file) },
                            onOpen = if (file.isFolder) {
                                { onFolder(file) }
                            } else null,
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 52.dp, end = Space.md),
                            thickness = Control.hairline,
                            color = MiuixTheme.colorScheme.dividerLine,
                        )
                    }
                }
            }

            if (saveOutcomeUnknown) {
                Column(Modifier.fillMaxWidth().background(MiuixTheme.colorScheme.surface).padding(horizontal = Space.md, vertical = Space.xs)) {
                    Text(
                        "上次转存结果不明。请检查目标目录；当前分享会话已禁用再次提交。",
                        fontSize = FontSize.caption,
                        color = MiuixTheme.colorScheme.error,
                    )
                    TextButton(
                        text = "已检查目标目录，解除保护…",
                        onClick = onClearSavePending,
                        enabled = !saving,
                        colors = ButtonDefaults.textButtonColors(color = Color.Transparent, textColor = MiuixTheme.colorScheme.error),
                        insideMargin = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        minWidth = 0.dp,
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .background(MiuixTheme.colorScheme.surface)
                    .padding(horizontal = Space.md, vertical = Space.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    text = if (selected.isEmpty()) "全选" else "已选 ${selected.size} 项",
                    onClick = onSelectAll,
                    colors = ButtonDefaults.textButtonColors(
                        color = Color.Transparent,
                        textColor = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        disabledColor = Color.Transparent,
                    ),
                    insideMargin = PaddingValues(6.dp),
                    minWidth = 0.dp,
                    minHeight = Control.touch,
                )
                Spacer(Modifier.weight(1f))
                Button(
                    onClick = onGenerateFastlink,
                    enabled = !generating && !saving && (selected.isNotEmpty() || (!searchMode && files.isNotEmpty())),
                    colors = ButtonDefaults.buttonColors(color = MiuixTheme.colorScheme.secondaryContainer),
                    insideMargin = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Text(if (generating) "生成中…" else "生成秒传", fontSize = FontSize.body, color = MiuixTheme.colorScheme.onSurface)
                }
                Spacer(Modifier.width(Space.sm))
                Button(
                    onClick = onSave,
                    enabled = !saving && !saveOutcomeUnknown && selected.isNotEmpty(),
                    colors = ButtonDefaults.buttonColorsPrimary(),
                    insideMargin = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Text(if (saving) "正在转存…" else "转存", fontSize = FontSize.body, color = MiuixTheme.colorScheme.onPrimary)
                }
            }
        }
    }
}
