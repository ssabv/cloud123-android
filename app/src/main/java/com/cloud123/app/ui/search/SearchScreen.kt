package com.cloud123.app.ui.search

import com.cloud123.app.ui.userMessage
import com.cloud123.app.ui.components.copyPlainText

import androidx.compose.foundation.lazy.LazyListState
import com.cloud123.app.ui.components.PageMessage
import com.cloud123.app.ui.theme.MiuixSymbols
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import com.cloud123.app.ui.files.SelectionTopBar
import androidx.compose.foundation.layout.navigationBarsPadding
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.compose.ui.graphics.Color
import com.cloud123.app.ui.components.CloudSearch
import com.cloud123.app.ui.components.PageScaffold
import com.cloud123.app.ui.components.FullScreenLayer
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.lifecycle.viewmodel.initializer
import com.cloud123.app.AppGraph
import com.cloud123.app.core.SearchHistoryStore
import com.cloud123.app.data.LocalLibraryStore
import com.cloud123.app.data.TagRecord
import com.cloud123.app.data.ShareApi
import com.cloud123.app.data.parseSharedLink
import com.cloud123.app.data.isDefinitiveShareLinkFailure
import com.cloud123.app.model.FileTypeFilter
import com.cloud123.app.model.PanFile
import com.cloud123.app.model.rootCrumb
import com.cloud123.app.ui.components.ActiveFileType
import com.cloud123.app.ui.components.CollectionError
import com.cloud123.app.ui.components.CollectionNotice
import com.cloud123.app.ui.components.FileListPlaceholder
import com.cloud123.app.ui.components.noticeViewport
import com.cloud123.app.ui.components.FileListRow
import com.cloud123.app.ui.community.CommunityScreen
import com.cloud123.app.ui.files.BatchDeleteSheet
import com.cloud123.app.ui.files.BatchMoreSheet
import com.cloud123.app.ui.files.DeleteConfirmSheet
import com.cloud123.app.ui.files.SelectionBottomBar
import com.cloud123.app.ui.files.FileActionSheet
import com.cloud123.app.ui.files.FileDetailSheet
import com.cloud123.app.ui.files.FastlinkSheet
import com.cloud123.app.ui.files.MovePickerSheet
import com.cloud123.app.ui.files.NameInputSheet
import com.cloud123.app.ui.files.SafeBoxMoveSheet
import com.cloud123.app.ui.files.ShareSheet
import com.cloud123.app.ui.library.TagPickerSheet
import com.cloud123.app.ui.rename.BatchRenameScreen
import com.cloud123.app.ui.safebox.SafeBoxSession
import com.cloud123.app.ui.theme.Control
import com.cloud123.app.ui.theme.FontSize
import com.cloud123.app.ui.theme.Radius
import com.cloud123.app.ui.theme.Space
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private sealed interface SearchSheet {
    data class Actions(val file: PanFile) : SearchSheet
    data class Detail(val file: PanFile) : SearchSheet
    data class Rename(val file: PanFile) : SearchSheet
    data class Move(val file: PanFile) : SearchSheet
    data class Delete(val file: PanFile) : SearchSheet
    data class Share(val file: PanFile) : SearchSheet
    data class BatchShare(val files: List<PanFile>) : SearchSheet
    data object BatchMove : SearchSheet
    data class BatchCopy(val files: List<PanFile>) : SearchSheet
    data class BatchMore(val files: List<PanFile>) : SearchSheet
    data object BatchDelete : SearchSheet
    data class BatchTags(val files: List<PanFile>) : SearchSheet
}

/** 整页搜索：返回 + 搜索框 + 历史词 + 结果列表（结果复用文件行的图标与操作）。 */
@Composable
fun SearchScreen(
    onClose: () -> Unit,
    onOpenFolder: (PanFile) -> Unit = {},
    onOrganize: (List<PanFile>) -> Unit = {},
    onOpenSharedLink: (String) -> Unit = {},
    initialCommunityQuery: String? = null,
    onOpenCommunityShare: ((String, String) -> Unit)? = null,
    onCommunityQueryRestored: () -> Unit = {},
) {
    val vm: SearchViewModel = viewModel(
        factory = viewModelFactory {
            initializer { SearchViewModel(AppGraph.files, SearchHistoryStore(AppGraph.appContext)) }
        },
    )
    val state = vm.state
    var zyQuery by remember { mutableStateOf<String?>(null) }
    var communityQuery by rememberSaveable { mutableStateOf(initialCommunityQuery) }
    var communitySearchQuery by rememberSaveable { mutableStateOf(initialCommunityQuery.orEmpty()) }
    LaunchedEffect(initialCommunityQuery) {
        if (initialCommunityQuery != null) {
            communityQuery = initialCommunityQuery
            communitySearchQuery = initialCommunityQuery
            onCommunityQueryRestored()
        }
    }
    zyQuery?.let { keyword ->
        com.cloud123.app.ui.zy.ZyScreen(
            onClose = { zyQuery = null },
            initialQuery = keyword,
        )
    }
    val listState = rememberLazyListState()
    val keyboard = LocalSoftwareKeyboardController.current

    var sheet by remember { mutableStateOf<SearchSheet?>(null) }
    var toast by remember { mutableStateOf("") }
    var confirmClearCorruptHistory by remember { mutableStateOf(false) }
    val clipboard = LocalClipboard.current
    val context = LocalContext.current
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var fastlinkTargets by remember { mutableStateOf<List<PanFile>?>(null) }
    var batchBusy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val attemptedShareLinks = remember { mutableSetOf<Pair<String, String>>() }
    val validShareLinks = remember { mutableSetOf<Pair<String, String>>() }
    val failedShareLinks = remember { mutableSetOf<Pair<String, String>>() }
    val selectedFiles = state.results.filter { it.id in selectedIds }
    val tags = LocalLibraryStore.tags().take(10)
    var batchRenameFiles by remember { mutableStateOf<List<PanFile>?>(null) }
    var safeBoxTargets by remember { mutableStateOf<List<PanFile>>(emptyList()) }
    var safeBoxBusy by remember { mutableStateOf(false) }
    var safeBoxError by remember { mutableStateOf("") }

    fun searchOrOpenShare(text: String, alreadyDebounced: Boolean = false) {
        val ref = parseSharedLink(text)
        if (ref == null) {
            vm.search(text)
            return
        }
        val key = ref.shareKey to ref.sharePwd
        when {
            key in validShareLinks -> {
                vm.setQuery("")
                onOpenSharedLink(ShareApi.shareUrl(ref.shareKey, ref.sharePwd))
                return
            }
            key in failedShareLinks -> {
                vm.search(text)
                return
            }
            !attemptedShareLinks.add(key) -> return
        }
        scope.launch {
            if (!alreadyDebounced) delay(400)
            if (vm.state.query != text) {
                attemptedShareLinks.remove(key)
                return@launch
            }
            var cacheFailure = false
            try {
                val info = AppGraph.sharedLinks.info(ref)
                if (vm.state.query != text) {
                    attemptedShareLinks.remove(key)
                    return@launch
                }
                if (!info.expired) {
                    validShareLinks += key
                    vm.setQuery("")
                    onOpenSharedLink(ShareApi.shareUrl(ref.shareKey, ref.sharePwd))
                    return@launch
                }
                cacheFailure = true
            } catch (cancel: kotlinx.coroutines.CancellationException) {
                attemptedShareLinks.remove(key)
                throw cancel
            } catch (error: Exception) {
                // Invalid/unreachable links remain ordinary search text without another error.
                cacheFailure = isDefinitiveShareLinkFailure(error)
            }
            attemptedShareLinks.remove(key)
            if (cacheFailure && vm.state.query == text) failedShareLinks += key
            if (vm.state.query == text) vm.search(text)
        }
    }

    fun closeSheet() {
        sheet = null
    }

    fun download(file: PanFile) {
        AppGraph.downloads.enqueue(file)
            .onSuccess { toast = "已加入下载" }
            .onFailure { toast = it.userMessage("下载失败") }
    }

    fun moveToSafeBox(files: List<PanFile>, password: String? = null) {
        if (files.isEmpty() || safeBoxBusy) return
        scope.launch {
            safeBoxBusy = true
            safeBoxError = ""
            try {
                val boxId = if (SafeBoxSession.unlocked) {
                    SafeBoxSession.fileId
                } else {
                    AppGraph.safeBox.unlock(password.orEmpty()).also { SafeBoxSession.fileId = it }
                }
                AppGraph.files.move(files.map { it.id }, boxId.toString())
                safeBoxTargets = emptyList()
                selectedIds = emptySet()
                toast = "已移入保险箱 ${files.size} 项"
                vm.search()
            } catch (cancel: kotlinx.coroutines.CancellationException) {
                throw cancel
            } catch (error: Exception) {
                safeBoxError = error.userMessage("移入保险箱失败")
            } finally {
                safeBoxBusy = false
            }
        }
    }

    LaunchedEffect(state.query) {
        failedShareLinks.clear()
        selectedIds = emptySet()
        val text = state.query
        if (text.isBlank() || state.searched) return@LaunchedEffect
        delay(320)
        if (vm.state.query == text && !vm.state.searched) {
            searchOrOpenShare(text, alreadyDebounced = true)
        }
    }

    LaunchedEffect(listState, state.results.size, state.hasMore) {
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
            .collect { last -> if (last >= vm.state.results.size - 4) vm.loadMore() }
    }

    BackHandler {
        if (communityQuery != null) communityQuery = null
        else if (confirmClearCorruptHistory) confirmClearCorruptHistory = false
        else if (selectedIds.isNotEmpty()) selectedIds = emptySet() else onClose()
    }

    Box(modifier = Modifier.fillMaxSize().background(MiuixTheme.colorScheme.background)) {
        SearchContent(
            state = state,
            selectedIds = selectedIds,
            tags = tags,
            history = vm.history,
            historyError = vm.historyError,
            historyRecoveryAvailable = vm.historyRecoveryAvailable,
            listState = listState,
            onClose = onClose,
            onOpenFolder = onOpenFolder,
            onSelection = { selectedIds = it },
            onActions = { sheet = SearchSheet.Actions(it) },
            onZy = { zyQuery = it },
            onCommunity = {
                communityQuery = it
                communitySearchQuery = it
            },
            onRemember = { vm.rememberTerm() },
            onSearch = { searchOrOpenShare(state.query) },
            onSearchTerm = { searchOrOpenShare(it) },
            onLoadMore = { vm.loadMore() },
            onRetryMore = { vm.loadMore(retry = true) },
            onHideKeyboard = { keyboard?.hide() },
            onSetQuery = { text ->
                if (text != vm.state.query) failedShareLinks.clear()
                vm.setQuery(text)
            },
            onSetFileTypeFilter = vm::setFileTypeFilter,
            onClearHistory = vm::clearHistory,
            onCopyHistoryRecovery = {
                vm.historyRecoveryRaw()?.let { raw ->
                    scope.launch { clipboard.copyPlainText(raw) }
                    toast = "已复制原始搜索历史，请先另存备份"
                }
            },
            onClearCorruptHistory = { confirmClearCorruptHistory = true },
        )

        if (confirmClearCorruptHistory) {
            OverlayDialog(
                show = true,
                title = "清除损坏搜索历史？",
                onDismissRequest = { confirmClearCorruptHistory = false },
            ) {
                Column(Modifier.fillMaxWidth()) {
                    Text("原始 JSON 已保留。请先复制并另存；确认后才清除并重建搜索历史。", color = MiuixTheme.colorScheme.onSurface)
                    Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TextButton(
                            modifier = Modifier.weight(1f), text = "取消", onClick = { confirmClearCorruptHistory = false },
                            colors = ButtonDefaults.textButtonColors(), insideMargin = PaddingValues(horizontal = 8.dp, vertical = 4.dp), minWidth = 0.dp,
                        )
                        TextButton(
                            modifier = Modifier.weight(1f), text = "清除并重建",
                            onClick = {
                                vm.clearCorruptHistory()
                                toast = vm.historyError.ifBlank { "已清除损坏搜索历史" }
                                confirmClearCorruptHistory = false
                            },
                            colors = ButtonDefaults.textButtonColors(color = MiuixTheme.colorScheme.error, textColor = MiuixTheme.colorScheme.onPrimary),
                            insideMargin = PaddingValues(horizontal = 8.dp, vertical = 4.dp), minWidth = 0.dp,
                        )
                    }
                }
            }
        }

        if (selectedIds.isNotEmpty()) {
            SelectionBottomBar(
                onMove = { sheet = SearchSheet.BatchMove },
                onDelete = { sheet = SearchSheet.BatchDelete },
                onShare = { sheet = SearchSheet.BatchShare(selectedFiles) },
                onOrganize = { onOrganize(selectedFiles) },
                onFastlink = { fastlinkTargets = selectedFiles },
                onMore = { if (selectedFiles.isNotEmpty()) sheet = SearchSheet.BatchMore(selectedFiles) },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding().padding(bottom = 12.dp),
            )
        }

        if (toast.isNotEmpty()) {
            PageMessage(toast, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 12.dp))
        }

        communityQuery?.let { keyword ->
            CommunityScreen(
                onClose = { communityQuery = null },
                onOpenTransfer = { link ->
                    val openCommunityShare = onOpenCommunityShare
                    if (openCommunityShare != null) {
                        openCommunityShare(link, communitySearchQuery)
                    } else {
                        communityQuery = null
                        onOpenSharedLink(link)
                    }
                },
                initialQuery = keyword,
                onQueryChanged = { communitySearchQuery = it },
            )
        }
    }

    LaunchedEffect(toast) {
        if (toast.isNotEmpty()) {
            delay(1800)
            toast = ""
        }
    }

    when (val target = sheet) {
        null -> Unit
        is SearchSheet.Actions -> FileActionSheet(
            file = target.file,
            onDismiss = ::closeSheet,
            onDetail = { sheet = SearchSheet.Detail(target.file) },
            onRename = { sheet = SearchSheet.Rename(target.file) },
            onMove = { sheet = SearchSheet.Move(target.file) },
            onDelete = { sheet = SearchSheet.Delete(target.file) },
            onDownload = {
                val file = target.file
                closeSheet()
                download(file)
            },
            onShare = { sheet = SearchSheet.Share(target.file) },
        )

        is SearchSheet.Detail -> FileDetailSheet(
            file = target.file,
            location = "搜索结果",
            onDismiss = ::closeSheet,
        )

        is SearchSheet.Share -> ShareSheet(
            files = listOf(target.file),
            onDismiss = ::closeSheet,
        )

        is SearchSheet.Rename -> NameInputSheet(
            title = "重命名",
            initial = target.file.name,
            placeholder = "请输入新名称",
            confirmText = "保存",
            busy = state.busy,
            serverError = state.actionError,
            onDismiss = ::closeSheet,
            onConfirm = { name ->
                vm.rename(target.file, name) { result ->
                    if (result.isSuccess) {
                        toast = "已重命名"
                        closeSheet()
                    }
                }
            },
        )

        is SearchSheet.Move -> MovePickerSheet(
            fileName = target.file.name,
            excludeIds = setOf(target.file.id),
            sourceParentId = target.file.parentId,
            startCrumbs = listOf(rootCrumb()),
            busy = state.busy,
            serverError = state.actionError,
            onDismiss = ::closeSheet,
            onMove = { targetId ->
                vm.move(target.file, targetId) { result ->
                    if (result.isSuccess) {
                        toast = "已移动"
                        closeSheet()
                    }
                }
            },
        )

        is SearchSheet.BatchShare -> ShareSheet(
            files = target.files,
            onDismiss = ::closeSheet,
        )

        SearchSheet.BatchMove -> MovePickerSheet(
            fileName = "${selectedIds.size} 个文件",
            excludeIds = selectedIds,
            sourceParentId = null,
            startCrumbs = listOf(rootCrumb()),
            busy = batchBusy,
            serverError = "",
            onDismiss = { if (!batchBusy) closeSheet() },
            onMove = { targetId ->
                if (batchBusy) return@MovePickerSheet
                val ids = selectedIds.toList()
                batchBusy = true
                scope.launch {
                    try {
                        val result = try { Result.success(AppGraph.files.move(ids, targetId)) }
                        catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
                        catch (error: Exception) { Result.failure(error) }
                        closeSheet()
                        if (result.isSuccess) {
                            selectedIds = emptySet()
                            toast = "已移动 ${ids.size} 项"
                            vm.search()
                        } else {
                            toast = result.exceptionOrNull()?.userMessage("移动失败") ?: "移动失败"
                        }
                    } finally {
                        batchBusy = false
                    }
                }
            },
        )

        is SearchSheet.BatchCopy -> MovePickerSheet(
            fileName = "${target.files.size} 个文件",
            excludeIds = target.files.map { it.id }.toSet(),
            sourceParentId = null,
            startCrumbs = listOf(rootCrumb()),
            busy = batchBusy,
            serverError = "",
            title = "复制到",
            confirmText = "复制到这里",
            onDismiss = { if (!batchBusy) closeSheet() },
            onMove = { targetId ->
                if (batchBusy) return@MovePickerSheet
                val files = target.files
                batchBusy = true
                scope.launch {
                    try {
                        val result = try { Result.success(AppGraph.files.copyBatch(files, targetId)) }
                        catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
                        catch (error: Exception) { Result.failure(error) }
                        closeSheet()
                        if (result.isSuccess) {
                            selectedIds = emptySet()
                            toast = "已复制 ${files.size} 项"
                            vm.search()
                        } else {
                            toast = result.exceptionOrNull()?.userMessage("复制失败") ?: "复制失败"
                        }
                    } finally {
                        batchBusy = false
                    }
                }
            },
        )

        is SearchSheet.BatchMore -> BatchMoreSheet(
            files = target.files,
            onDismiss = ::closeSheet,
            onDownload = {
                val files = target.files
                val videos = files.filterNot { it.isFolder }
                closeSheet()
                if (videos.isEmpty()) {
                    toast = "没有可下载的文件"
                } else {
                    var ok = 0
                    var fail = 0
                    videos.forEach { file ->
                        AppGraph.downloads.enqueue(file).onSuccess { ok++ }.onFailure { fail++ }
                    }
                    toast = if (fail == 0) "已加入下载 $ok 项" else "已加入 $ok 项，$fail 项失败"
                }
            },
            onFavorite = {
                val result = LocalLibraryStore.addFavorites(target.files)
                closeSheet()
                toast = when {
                    result.added > 0 -> "已收藏 ${result.added} 项"
                    result.moved > 0 -> "已更新 ${result.moved} 项收藏分组"
                    else -> "所选文件都已在收藏中"
                }
            },
            onRename = {
                val files = target.files
                closeSheet()
                if (files.isNotEmpty()) batchRenameFiles = files
            },
            onMoveToSafeBox = {
                val files = target.files
                closeSheet()
                if (SafeBoxSession.unlocked) {
                    moveToSafeBox(files)
                } else {
                    safeBoxError = ""
                    safeBoxTargets = files
                }
            },
            onUnfavorite = {
                val files = target.files
                LocalLibraryStore.removeFavorites(files.map { it.id })
                closeSheet()
                toast = "已取消收藏 ${files.size} 项"
            },
            onCopy = { sheet = SearchSheet.BatchCopy(target.files) },
            onTags = { sheet = SearchSheet.BatchTags(target.files) },
            onDelete = { sheet = SearchSheet.BatchDelete },
            onEnableDirectLink = {
                val targets = target.files.filter { it.directLink == 2 || it.directLink == 3 }
                closeSheet()
                if (targets.isEmpty()) {
                    toast = "所选项目不支持直链空间"
                } else if (batchBusy) {
                    toast = "批量操作正在进行，请稍候"
                } else {
                    batchBusy = true
                    scope.launch {
                        try {
                            var ok = 0
                            var fail = 0
                            targets.forEach { file ->
                                try {
                                    AppGraph.files.enableDirectLink(file.id)
                                    ok++
                                } catch (cancel: kotlinx.coroutines.CancellationException) {
                                    throw cancel
                                } catch (_: Exception) {
                                    fail++
                                }
                            }
                            toast = if (fail == 0) "已开启 $ok 项直链空间" else "开启 $ok 项，失败 $fail 项"
                            vm.search()
                        } finally {
                            batchBusy = false
                        }
                    }
                }
            },
            onDisableDirectLink = {
                val targets = target.files.filter { it.directLink == 1 }
                closeSheet()
                if (targets.isEmpty()) {
                    toast = "所选项目没有已开启的直链"
                } else if (batchBusy) {
                    toast = "批量操作正在进行，请稍候"
                } else {
                    batchBusy = true
                    scope.launch {
                        try {
                            var ok = 0
                            var fail = 0
                            targets.forEach { file ->
                                try {
                                    AppGraph.files.disableDirectLink(file.id)
                                    ok++
                                } catch (cancel: kotlinx.coroutines.CancellationException) {
                                    throw cancel
                                } catch (_: Exception) {
                                    fail++
                                }
                            }
                            toast = if (fail == 0) "已关闭 $ok 项直链空间" else "关闭 $ok 项，失败 $fail 项"
                            vm.search()
                        } finally {
                            batchBusy = false
                        }
                    }
                }
            },
        )

        SearchSheet.BatchDelete -> BatchDeleteSheet(
            count = selectedIds.size,
            busy = batchBusy,
            error = "",
            onDismiss = { if (!batchBusy) closeSheet() },
            onConfirm = {
                if (batchBusy) return@BatchDeleteSheet
                val ids = selectedIds.toList()
                batchBusy = true
                scope.launch {
                    try {
                        val result = try { Result.success(AppGraph.files.trash(ids)) }
                        catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
                        catch (error: Exception) { Result.failure(error) }
                        closeSheet()
                        if (result.isSuccess) {
                            selectedIds = emptySet()
                            toast = "已移入回收站 ${ids.size} 项"
                            vm.search()
                        } else {
                            toast = result.exceptionOrNull()?.userMessage("删除失败") ?: "删除失败"
                        }
                    } finally {
                        batchBusy = false
                    }
                }
            },
        )

        is SearchSheet.BatchTags -> TagPickerSheet(
            files = target.files,
            onDismiss = ::closeSheet,
        )

        is SearchSheet.Delete -> DeleteConfirmSheet(
            file = target.file,
            busy = state.busy,
            error = state.actionError,
            onDismiss = ::closeSheet,
            onConfirm = {
                vm.trash(target.file) { result ->
                    if (result.isSuccess) {
                        toast = "已移入回收站"
                        closeSheet()
                    }
                }
            },
        )
    }

    fastlinkTargets?.let { files ->
        FastlinkSheet(
            files = files,
            onDismiss = { fastlinkTargets = null },
            onToast = { toast = it },
        )
    }

    if (safeBoxTargets.isNotEmpty()) {
        SafeBoxMoveSheet(
            fileName = "${safeBoxTargets.size} 项",
            busy = safeBoxBusy,
            error = safeBoxError,
            onDismiss = { if (!safeBoxBusy) safeBoxTargets = emptyList() },
            onConfirm = { password -> moveToSafeBox(safeBoxTargets, password) },
        )
    }

    batchRenameFiles?.let { files ->
        FullScreenLayer(onClose = { batchRenameFiles = null }) {
            BatchRenameScreen(
                files = files,
                folderName = "搜索结果",
                parentFolderName = "",
                onClose = { batchRenameFiles = null },
                onDone = { vm.search() },
            )
        }
    }
}

internal fun searchTypeColumns(available: Dp, labelWidth: Dp): Int {
    val cellWidth = maxOf(Control.touch, labelWidth + Space.xs)
    return ((available + Space.xxs) / (cellWidth + Space.xxs)).toInt().coerceIn(1, 5)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SearchHistory(
    selectedType: FileTypeFilter?,
    onType: (FileTypeFilter?) -> Unit,
    history: List<String> = emptyList(),
    historyError: String = "",
    historyRecoveryAvailable: Boolean = false,
    onCopyRecovery: () -> Unit = {},
    onClearCorrupt: () -> Unit = {},
    onHistory: (String) -> Unit = {},
    onClearHistory: () -> Unit = {},
    tags: List<TagRecord> = emptyList(),
    onTag: (TagRecord) -> Unit = {},
) {
    Column(
        Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(Space.md),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "搜索历史",
                fontSize = FontSize.sub,
                fontWeight = FontWeight.Medium,
                color = MiuixTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            if (history.isNotEmpty()) {
                TextButton(
                    text = "清空",
                    onClick = onClearHistory,
                    colors = ButtonDefaults.textButtonColors(
                        color = Color.Transparent,
                        textColor = MiuixTheme.colorScheme.primary,
                        disabledColor = Color.Transparent,
                    ),
                    insideMargin = PaddingValues(horizontal = Space.xs, vertical = Space.xxs),
                    minWidth = 0.dp,
                    minHeight = Control.touch,
                )
            }
        }
        Spacer(Modifier.height(Space.sm))
        if (historyError.isNotBlank()) {
            Column(Modifier.fillMaxWidth().background(MiuixTheme.colorScheme.surface).padding(Space.sm)) {
                Text(historyError, fontSize = FontSize.caption, color = MiuixTheme.colorScheme.error)
                if (historyRecoveryAvailable) {
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                        TextButton(text = "复制原始 JSON", onClick = onCopyRecovery)
                        TextButton(
                            text = "清除损坏历史…", onClick = onClearCorrupt,
                            colors = ButtonDefaults.textButtonColors(color = MiuixTheme.colorScheme.error, textColor = MiuixTheme.colorScheme.onPrimary),
                        )
                    }
                }
            }
            Spacer(Modifier.height(Space.sm))
        }
        if (history.isEmpty()) {
            Text("暂无搜索记录", fontSize = FontSize.caption, color = MiuixTheme.colorScheme.onSurfaceVariantActions)
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Space.xs),
                verticalArrangement = Arrangement.spacedBy(Space.xs),
            ) {
                history.take(10).forEach { term ->
                    Button(
                        onClick = { onHistory(term) },
                        colors = ButtonDefaults.buttonColors(color = MiuixTheme.colorScheme.surface),
                        minWidth = 0.dp,
                        insideMargin = PaddingValues(horizontal = Space.sm, vertical = Space.xs),
                    ) {
                        Text(
                            text = term,
                            fontSize = FontSize.body,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
        if (tags.isNotEmpty()) {
            Spacer(Modifier.height(Space.xl))
            Text(
                text = "标签",
                fontSize = FontSize.sub,
                fontWeight = FontWeight.Medium,
                color = MiuixTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(Space.sm))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Space.xs),
                verticalArrangement = Arrangement.spacedBy(Space.xs),
            ) {
                tags.forEach { tag ->
                    Button(
                        onClick = { onTag(tag) },
                        colors = ButtonDefaults.buttonColors(color = MiuixTheme.colorScheme.surface),
                        insideMargin = PaddingValues(horizontal = Space.sm, vertical = Space.xs),
                        minWidth = 0.dp,
                        minHeight = Control.touch,
                    ) {
                        Box(
                            Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(
                                    runCatching { androidx.compose.ui.graphics.Color(android.graphics.Color.parseColor(tag.color)) }
                                        .getOrDefault(MiuixTheme.colorScheme.primary),
                                ),
                        )
                        Spacer(Modifier.width(Space.xxs))
                        Text(
                            text = tag.name,
                            overflow = TextOverflow.Ellipsis,
                            fontSize = FontSize.body,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(Space.xl))
        // 类型名最长三个字。按系统字号预留宽度，常规屏幕保持五列。
        Text(
            text = "搜索指定内容",
            fontSize = FontSize.sub,
            fontWeight = FontWeight.Medium,
            color = MiuixTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(Space.sm))
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val labelWidth = with(LocalDensity.current) { (FontSize.sub * 3).toDp() }
            val columns = searchTypeColumns(maxWidth, labelWidth)
            Column {
                SEARCH_TYPES.chunked(columns).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.xxs)) {
                        row.forEach { type ->
                            val selected = selectedType == type.filter
                            val color = if (selected) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurface
                            Button(
                                onClick = { onType(if (selected) null else type.filter) },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(color = Color.Transparent, disabledColor = Color.Transparent),
                                insideMargin = PaddingValues(vertical = Space.sm),
                                minWidth = 0.dp,
                                minHeight = Control.touch,
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    Icon(
                                        imageVector = type.icon,
                                        contentDescription = null,
                                        modifier = Modifier.size(Control.iconLg),
                                        tint = color,
                                    )
                                    Spacer(Modifier.height(Space.xs))
                                    Text(
                                        text = type.label,
                                        fontSize = FontSize.sub,
                                        color = color,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }

    }
}

private data class SearchTypeEntry(
    val label: String,
    val icon: ImageVector,
    val filter: FileTypeFilter,
)

private val SEARCH_TYPES = listOf(
    SearchTypeEntry("图片", MiuixSymbols.image, FileTypeFilter.IMAGE),
    SearchTypeEntry("视频", MiuixSymbols.video, FileTypeFilter.VIDEO),
    SearchTypeEntry("音频", MiuixSymbols.music1, FileTypeFilter.AUDIO),
    SearchTypeEntry("压缩包", MiuixSymbols.compress, FileTypeFilter.ARCHIVE),
    SearchTypeEntry("文档", MiuixSymbols.document, FileTypeFilter.DOCUMENT),
    SearchTypeEntry("文件夹", MiuixSymbols.folder, FileTypeFilter.FOLDER),
    SearchTypeEntry("程序", MiuixSymbols.gridView, FileTypeFilter.APPLICATION),
    SearchTypeEntry("光盘", MiuixSymbols.album1, FileTypeFilter.DISC),
    SearchTypeEntry("字幕", MiuixSymbols.editSubtitle, FileTypeFilter.SUBTITLE),
    SearchTypeEntry("游戏", MiuixSymbols.gameConsole, FileTypeFilter.GAME),
    SearchTypeEntry("设计", MiuixSymbols.doodlePen, FileTypeFilter.DESIGN),
    SearchTypeEntry("系统", MiuixSymbols.settings, FileTypeFilter.SYSTEM),
    SearchTypeEntry("代码", MiuixSymbols.htmlViewer, FileTypeFilter.CODE),
    SearchTypeEntry("种子", MiuixSymbols.download, FileTypeFilter.TORRENT),
    SearchTypeEntry("其他", MiuixSymbols.file, FileTypeFilter.OTHER),
)

@Composable
private fun SearchShortcut(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    val colors = MiuixTheme.colorScheme
    Button(
        modifier = modifier,
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(color = colors.secondaryContainer),
        insideMargin = PaddingValues(horizontal = Space.xs, vertical = Space.xs),
        minWidth = 0.dp,
        minHeight = Control.touch,
    ) {
        Icon(icon, null, Modifier.size(Control.iconSm), tint = colors.primary)
        Spacer(Modifier.width(Space.xxs))
        Text(label, fontSize = FontSize.sub, color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun SearchContent(
    state: SearchUiState,
    selectedIds: Set<String>,
    tags: List<TagRecord>,
    history: List<String>,
    historyError: String = "",
    historyRecoveryAvailable: Boolean = false,
    listState: LazyListState = rememberLazyListState(),
    onClose: () -> Unit,
    onOpenFolder: (PanFile) -> Unit,
    onSelection: (Set<String>) -> Unit,
    onActions: (PanFile) -> Unit,
    onZy: (String) -> Unit,
    onCommunity: (String) -> Unit,
    onRemember: () -> Unit,
    onSearch: () -> Unit,
    onSearchTerm: (String) -> Unit,
    onLoadMore: () -> Unit,
    onRetryMore: () -> Unit,
    onHideKeyboard: () -> Unit,
    onSetQuery: (String) -> Unit,
    onSetFileTypeFilter: (FileTypeFilter?) -> Unit,
    onClearHistory: () -> Unit,
    onCopyHistoryRecovery: () -> Unit = {},
    onClearCorruptHistory: () -> Unit = {},
) {
    PageScaffold(
        title = "搜索",
        onBack = onClose,
        showTitle = selectedIds.isEmpty(),
    ) {
        if (selectedIds.isNotEmpty()) {
            val all = state.results.isNotEmpty() && state.results.all { it.id in selectedIds }
            SelectionTopBar(
                count = selectedIds.size,
                allSelected = all,
                onClose = { onSelection(emptySet()) },
                onToggleAll = {
                    onSelection(if (all) emptySet() else state.results.map { it.id }.toSet())
                },
            )
        } else {
            CloudSearch(
                query = state.query,
                onQueryChange = onSetQuery,
                label = "搜索文件",
                onSearch = {
                    onRemember()
                    onSearch()
                    onHideKeyboard()
                },
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = Space.md, vertical = Space.xxs),
            horizontalArrangement = Arrangement.spacedBy(Space.xs),
        ) {
            val keyword = state.query.trim()
            val preview = keyword.take(25)
            SearchShortcut(
                MiuixSymbols.video,
                if (keyword.isEmpty()) "在臻影搜影片" else "臻影搜「$preview」",
                Modifier.weight(1f),
            ) {
                onHideKeyboard()
                onZy(keyword)
            }
            SearchShortcut(
                MiuixSymbols.community,
                if (keyword.isEmpty()) "在社区搜帖子" else "社区搜「$preview」",
                Modifier.weight(1f),
            ) {
                onHideKeyboard()
                onCommunity(keyword)
            }
        }
        if (selectedIds.isEmpty() && !state.query.trimStart().startsWith("#")) {
            state.fileTypeFilter?.let { filter ->
                ActiveFileType(filter, Modifier.padding(start = Space.md, top = Space.xxs)) {
                    onSetFileTypeFilter(null)
                }
            }
        }
        if (state.query.isBlank() && state.fileTypeFilter == null) {
            SearchHistory(
                selectedType = state.fileTypeFilter,
                onType = onSetFileTypeFilter,
                history = history,
                historyError = historyError,
                historyRecoveryAvailable = historyRecoveryAvailable,
                onCopyRecovery = onCopyHistoryRecovery,
                onClearCorrupt = onClearCorruptHistory,
                onHistory = { term ->
                    onSetQuery(term)
                    onSearchTerm(term)
                    onHideKeyboard()
                },
                onClearHistory = onClearHistory,
                tags = tags,
                onTag = { tag ->
                    onSetQuery("#${tag.name}")
                    onHideKeyboard()
                },
            )
        } else {
            when {
                state.loading && state.results.isEmpty() -> FileListPlaceholder(Modifier.navigationBarsPadding(), "正在搜索文件")

                state.error.isNotEmpty() && state.results.isEmpty() -> CollectionError(
                    title = "搜索失败",
                    message = state.error,
                    modifier = Modifier.navigationBarsPadding().noticeViewport(),
                    onRetry = onSearch,
                )

                state.results.isEmpty() && state.searched -> CollectionNotice(
                    icon = MiuixSymbols.search,
                    title = "没有找到相关文件",
                    description = state.tagHint.ifBlank {
                        if (state.fileTypeFilter != null) "试试清除类型筛选" else "试试更短的关键词或检查文件名"
                    },
                    modifier = Modifier.navigationBarsPadding().noticeViewport(),
                )

                state.results.isEmpty() && state.query.isBlank() && state.fileTypeFilter != null -> Box(
                    modifier = Modifier.fillMaxSize().navigationBarsPadding(),
                    contentAlignment = Alignment.Center,
                ) {
                    TextButton(text = "查看全部${state.fileTypeFilter.label}", onClick = onSearch)
                }

                state.results.isEmpty() -> FileListPlaceholder(Modifier.navigationBarsPadding(), "正在搜索文件")

                else -> LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize().navigationBarsPadding(),
                    contentPadding = PaddingValues(bottom = if (selectedIds.isEmpty()) 0.dp else 76.dp),
                ) {
                    item {
                        Text(
                            text = if (state.hasMore) "已加载 ${state.results.size} 项" else "找到 ${state.results.size} 项",
                            fontSize = FontSize.caption,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(horizontal = Space.md, vertical = Space.xs),
                        )
                    }
                    items(state.results, key = { it.id }) { file ->
                        FileListRow(
                            file = file,
                            onClick = {
                                if (selectedIds.isNotEmpty()) {
                                    onSelection(if (file.id in selectedIds) selectedIds - file.id else selectedIds + file.id)
                                } else {
                                    onRemember()
                                    if (file.isFolder) onOpenFolder(file) else onActions(file)
                                }
                            },
                            onLongClick = {
                                onSelection(if (file.id in selectedIds) selectedIds - file.id else selectedIds + file.id)
                            },
                            onMore = if (selectedIds.isEmpty()) ({
                                onRemember()
                                onActions(file)
                            }) else null,
                            selected = if (selectedIds.isEmpty()) null else file.id in selectedIds,
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(start = Space.md + Control.listFileIcon + Space.sm, end = Space.md),
                            thickness = Control.hairline,
                            color = MiuixTheme.colorScheme.dividerLine,
                        )
                    }
                    if (state.loading) {
                        item {
                            Box(
                                Modifier.fillMaxWidth().padding(Space.md),
                                contentAlignment = Alignment.Center,
                            ) { CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                size = 20.dp,
                            ) }
                        }
                    } else if (state.paginationError.isNotEmpty()) {
                        item {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(vertical = Space.md),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    "加载更多失败：${state.paginationError}",
                                    color = MiuixTheme.colorScheme.error,
                                    fontSize = FontSize.caption,
                                    textAlign = TextAlign.Center,
                                )
                                TextButton(
                                    text = "重试加载",
                                    onClick = onRetryMore,
                                    modifier = Modifier.height(Control.touch),
                                    colors = ButtonDefaults.textButtonColorsPrimary(),
                                    insideMargin = PaddingValues(horizontal = Space.md, vertical = Space.xs),
                                    minWidth = 0.dp,
                                )
                            }
                        }
                    } else if (state.hasMore) {
                        item {
                            TextButton(
                                text = "加载更多",
                                onClick = onLoadMore,
                                modifier = Modifier.fillMaxWidth().height(Control.touch),
                                colors = ButtonDefaults.textButtonColors(
                                    color = Color.Transparent,
                                    textColor = MiuixTheme.colorScheme.primary,
                                ),
                                insideMargin = PaddingValues(vertical = Space.xs),
                                minWidth = 0.dp,
                            )
                        }
                    } else {
                        item { Spacer(Modifier.height(Space.xxl)) }
                    }
                }
            }
        }
    }
}
