package com.cloud123.app.ui.trash

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.cloud123.app.AppGraph
import com.cloud123.app.core.AccountStorage
import com.cloud123.app.core.formatShortDateTime
import com.cloud123.app.core.formatSize
import com.cloud123.app.data.TrashSort
import com.cloud123.app.data.VerifyApi
import com.cloud123.app.model.Crumb
import com.cloud123.app.model.PanFile
import com.cloud123.app.ui.components.NoticeAction
import com.cloud123.app.ui.components.CloudSearch
import com.cloud123.app.ui.components.CollectionError
import com.cloud123.app.ui.components.CollectionNotice
import com.cloud123.app.ui.components.FileListPlaceholder
import com.cloud123.app.ui.components.noticeViewport
import com.cloud123.app.ui.components.FileListRow
import com.cloud123.app.ui.components.FileTypeIcon
import com.cloud123.app.ui.components.PageIconButton
import com.cloud123.app.ui.components.PageMessage
import com.cloud123.app.ui.components.PageScaffold
import com.cloud123.app.ui.components.SafetyVerifyConfig
import com.cloud123.app.ui.components.SafetyVerifySheet
import com.cloud123.app.ui.components.SelectionCheck
import com.cloud123.app.ui.files.AppSheet
import com.cloud123.app.ui.files.CloudFolderPickerSheet
import com.cloud123.app.ui.files.SelectionTopBar
import com.cloud123.app.ui.theme.Control
import com.cloud123.app.ui.theme.FontSize
import com.cloud123.app.ui.theme.MiuixSymbols
import com.cloud123.app.ui.theme.Space
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.FloatingToolbar
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.ProgressIndicatorDefaults
import top.yukonga.miuix.kmp.basic.PullToRefresh
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun TrashScreen(onClose: () -> Unit) {
    val vm: TrashViewModel = viewModel(
        key = "trash-${AccountStorage.namespace}",
        factory = viewModelFactory {
            initializer { TrashViewModel(AppGraph.files) { AppGraph.users.profile().passport } }
        },
    )
    val state = vm.state
    val listState = rememberLazyListState()
    var item by remember(vm) { mutableStateOf<PanFile?>(null) }
    val visible = remember(state.items, state.filter) { state.visibleItems }

    LaunchedEffect(vm) { vm.open() }
    LaunchedEffect(state.query, state.filter) { listState.scrollToItem(0) }
    LaunchedEffect(state.message) {
        if (state.message.isNotEmpty()) {
            delay(2400)
            vm.clearMessage()
        }
    }
    // 过滤仅匹配已加载的条目，避免零命中时自动遍历整个回收站。
    val autoLoad = state.canLoadMore && state.paginationError.isEmpty() && state.filter.isBlank() && item == null
    LaunchedEffect(autoLoad, visible.size, state.next) {
        if (!autoLoad || visible.isEmpty()) return@LaunchedEffect
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index }
            .collect { last -> if (last != null && last >= visible.size - 4) vm.loadMore() }
    }
    BackHandler {
        when {
            state.action != null -> vm.dismiss()
            item != null -> item = null
            state.selectionMode -> vm.clearSelection()
            else -> onClose()
        }
    }

    Box(Modifier.fillMaxSize().background(MiuixTheme.colorScheme.background)) {
        PageScaffold(
            title = "回收站",
            onBack = onClose,
            showTitle = !state.selectionMode,
            actions = {
                PageIconButton(onClick = vm::reload, enabled = !state.loading && !state.refreshing) {
                    Icon(MiuixSymbols.refresh, "刷新回收站")
                }
                if (state.items.isNotEmpty()) TextButton(
                    text = "清空回收站",
                    enabled = !state.refreshing,
                    onClick = { vm.prepare(TrashAction.Clear) },
                    colors = ButtonDefaults.textButtonColors(color = Color.Transparent, textColor = MiuixTheme.colorScheme.error),
                )
            },
        ) {
            if (state.selectionMode) {
                SelectionTopBar(
                    count = state.selectedIds.size,
                    allSelected = state.allVisibleSelected,
                    onClose = vm::clearSelection,
                    onToggleAll = vm::selectAll,
                )
            }
            CloudSearch(state.filter, vm::setFilter, "搜索回收站文件")
            if (!state.selectionMode) TrashSortRow(state.query.sort, state.query.ascending, vm::setSort)
            if (state.items.isNotEmpty() && state.error.isNotBlank()) {
                PageMessage("刷新失败，当前显示上次的列表。${state.error}", actionLabel = "重试", onAction = vm::reload)
            }
            PullToRefresh(
                isRefreshing = state.refreshing,
                onRefresh = vm::reload,
                modifier = Modifier.fillMaxSize(),
            ) {
                TrashList(
                    state = state,
                    visible = visible,
                    listState = listState,
                    onReload = vm::reload,
                    onMore = vm::loadMore,
                    onClearFilter = { vm.setFilter("") },
                    onItem = { item = it },
                    onRestore = { vm.prepare(TrashAction.Restore(listOf(it))) },
                    onToggle = vm::toggleSelection,
                )
            }
        }
        if (state.selectionMode) {
            Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding()) {
                FloatingToolbar {
                    Row(Modifier.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        SelectionAction(MiuixSymbols.undo, "还原", enabled = !state.refreshing) {
                            vm.prepare(TrashAction.Restore(state.selectedFiles))
                        }
                        SelectionAction(MiuixSymbols.delete, "彻底删除", enabled = !state.refreshing, danger = true) {
                            vm.prepare(TrashAction.Delete(state.selectedFiles))
                        }
                    }
                }
            }
        }
        if (state.message.isNotEmpty()) {
            PageMessage(state.message, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 88.dp))
        }
    }

    item?.let { file ->
        AppSheet(onDismiss = { item = null }, scrollable = true) {
            TrashItemContent(
                file = file,
                onDismiss = { item = null },
                onRestore = {
                    item = null
                    vm.prepare(TrashAction.Restore(listOf(file)))
                },
                onDelete = {
                    item = null
                    vm.prepare(TrashAction.Delete(listOf(file)))
                },
            )
        }
    }
    state.action?.let { action -> TrashConfirmation(vm, action) }
}

@Composable
private fun TrashSortRow(selected: TrashSort, ascending: Boolean, onSort: (TrashSort) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = Space.md), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
        TrashSort.entries.forEach { sort ->
            val active = sort == selected
            val color = if (active) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurfaceVariantSummary
            Button(
                modifier = Modifier.weight(1f).semantics { this.selected = active },
                onClick = { onSort(sort) },
                colors = ButtonDefaults.buttonColors(color = if (active) color.copy(alpha = 0.1f) else Color.Transparent),
                insideMargin = PaddingValues(horizontal = Space.sm, vertical = Space.xs),
                minWidth = 0.dp,
                minHeight = Control.touch,
            ) {
                Text(sort.label, fontSize = FontSize.sub, color = color)
                if (active) {
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        if (ascending) MiuixSymbols.expandLess else MiuixSymbols.expandMore1,
                        if (ascending) "升序" else "降序",
                        modifier = Modifier.size(18.dp), tint = color,
                    )
                }
            }
        }
    }
}

internal fun trashMetadata(file: PanFile): String = buildList {
    when {
        file.trashedAt > 0 -> add("删除于 ${formatShortDateTime(file.trashedAt)}")
        file.modifiedAt > 0 -> add("更新于 ${formatShortDateTime(file.modifiedAt)}")
    }
    if (file.isFolder) add("文件夹")
    if (!file.isFolder || file.size > 0) add(formatSize(file.size))
}.joinToString("  ·  ")

@Composable
private fun TrashList(
    state: TrashUiState,
    visible: List<PanFile>,
    listState: LazyListState,
    onReload: () -> Unit,
    onMore: () -> Unit,
    onClearFilter: () -> Unit,
    onItem: (PanFile) -> Unit,
    onRestore: (PanFile) -> Unit,
    onToggle: (PanFile) -> Unit,
) {
    if (state.loading) {
        FileListPlaceholder(Modifier.navigationBarsPadding())
        return
    }
    if (visible.isEmpty()) {
        val viewport = Modifier.navigationBarsPadding()
            .padding(bottom = if (state.selectionMode) 96.dp else 0.dp)
            .noticeViewport()
        when {
            state.error.isNotEmpty() && state.items.isEmpty() -> CollectionError(
                title = "回收站加载失败",
                message = state.error,
                modifier = viewport,
                onRetry = onReload,
            )
            state.items.isEmpty() && state.next == null -> CollectionNotice(
                icon = MiuixSymbols.delete,
                title = "回收站是空的",
                modifier = viewport,
            )
            state.next == null && state.filter.isNotBlank() -> CollectionNotice(
                icon = MiuixSymbols.search,
                title = "没有匹配的文件",
                modifier = viewport,
            ) {
                NoticeAction("清空搜索", onClearFilter)
            }
            state.error.isEmpty() -> Column(
                modifier = viewport,
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                CollectionNotice(
                    icon = MiuixSymbols.search,
                    title = if (state.next == null) "没有匹配的文件" else "已加载的项目中没有匹配的文件",
                    modifier = Modifier,
                )
                TrashFooter(state, onMore)
            }
        }
        return
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().navigationBarsPadding(),
        contentPadding = PaddingValues(bottom = if (state.selectionMode) 96.dp else Space.xl),
    ) {
        items(visible, key = { it.id }, contentType = { it.isFolder }) { file ->
            FileListRow(
                file = file,
                metaText = remember(file) { trashMetadata(file) },
                onClick = {
                    if (state.selectionMode) onToggle(file) else if (!state.refreshing) onItem(file)
                },
                onLongClick = { onToggle(file) },
                selected = if (state.selectionMode) file.id in state.selectedIds else null,
                endAction = {
                    if (state.selectionMode) {
                        SelectionCheck(file.id in state.selectedIds, enabled = !state.refreshing) { onToggle(file) }
                    } else {
                        TextButton(text = "还原", enabled = !state.refreshing, onClick = { onRestore(file) })
                    }
                },
            )
            HorizontalDivider(
                modifier = Modifier.padding(start = Space.md + Control.listFileIcon + Space.sm, end = Space.md),
                thickness = Control.hairline,
                color = MiuixTheme.colorScheme.dividerLine,
            )
        }
        if (state.error.isEmpty() && !state.refreshing) {
            item(key = "footer") {
                Column(Modifier.fillMaxWidth().padding(Space.md), horizontalAlignment = Alignment.CenterHorizontally) {
                    TrashFooter(state, onMore)
                }
            }
        }
    }
}

@Composable
private fun TrashFooter(state: TrashUiState, onMore: () -> Unit) {
    when {
        state.loadingMore -> CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, size = 20.dp)
        state.paginationError.isNotBlank() -> {
            Text(state.paginationError, fontSize = FontSize.caption, color = MiuixTheme.colorScheme.error)
            TextButton(text = "重试加载", onClick = onMore)
        }
        state.next != null -> TextButton(text = if (state.filter.isBlank()) "加载更多" else "继续查找", onClick = onMore)
        state.items.isNotEmpty() && state.filter.isBlank() -> Text(
            "已加载全部内容", fontSize = FontSize.caption, color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
    }
}

private fun targetLabel(files: List<PanFile>): String =
    files.singleOrNull()?.let { "“${it.name}”" } ?: "所选的 ${files.size} 项"

@Composable
private fun TrashConfirmation(vm: TrashViewModel, action: TrashAction) {
    val state = vm.state
    val passport = state.verifyPassport
    var picking by remember(action) { mutableStateOf(false) }
    if (passport != null) {
        SafetyVerifySheet(
            SafetyVerifyConfig(
                passport = passport,
                sendSms = { captcha -> AppGraph.verify.sendSmsCode(passport, captcha, VerifyApi.OPERATION_FILE_DELETE) },
                checkSms = { code -> AppGraph.verify.checkSmsCode(passport, code, VerifyApi.OPERATION_FILE_DELETE) },
                onConfirm = vm::confirmVerified,
                onSuccess = {},
                onDismiss = vm::dismiss,
            ),
        )
        return
    }
    if (picking && action is TrashAction.Restore) {
        CloudFolderPickerSheet(
            title = "选择还原位置",
            confirmText = "选择此目录",
            onDismiss = { picking = false },
            onPick = { id, name -> vm.prepare(TrashAction.Restore(action.files, Crumb(id, name))) },
        )
        return
    }
    val title = when (action) {
        is TrashAction.Restore -> if (action.needsDestination) "选择还原位置" else "确认还原"
        is TrashAction.Delete -> "彻底删除"
        TrashAction.Clear -> "清空回收站"
    }
    val message = when (action) {
        is TrashAction.Restore -> {
            val label = targetLabel(action.files)
            val destination = action.destination?.let { "“${it.name}”" } ?: "原位置"
            if (action.needsDestination) "待还原：$label" else "将${label}还原到${destination}？"
        }
        is TrashAction.Delete -> "将永久删除${targetLabel(action.files)}，无法恢复。"
        TrashAction.Clear -> "将永久删除回收站内的全部文件和文件夹，包括尚未加载的项目。此操作无法恢复。"
    }
    val confirmText = when (action) {
        is TrashAction.Restore -> if (action.needsDestination) "选择目录" else "还原"
        is TrashAction.Delete -> "删除"
        TrashAction.Clear -> "清空"
    }
    AppSheet(onDismiss = vm::dismiss, allowDismiss = !state.busy, scrollable = true) {
        TrashConfirmContent(
            title = title,
            message = message,
            confirmText = confirmText,
            danger = action !is TrashAction.Restore,
            busy = state.busy,
            error = state.actionError,
            onDismiss = vm::dismiss,
            onConfirm = {
                if (action is TrashAction.Restore && action.needsDestination) picking = true
                else vm.confirm()
            },
        )
    }
}

@Composable
private fun SelectionAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    enabled: Boolean,
    danger: Boolean = false,
    onClick: () -> Unit,
) {
    val color = if (danger) MiuixTheme.colorScheme.error else MiuixTheme.colorScheme.onSurface
    Button(
        onClick = onClick,
        enabled = enabled,
        colors = ButtonDefaults.buttonColors(color = Color.Transparent),
        insideMargin = PaddingValues(horizontal = Space.md, vertical = Space.xs),
        minWidth = 0.dp,
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp), tint = color)
        Spacer(Modifier.width(4.dp))
        Text(label, fontSize = FontSize.caption, color = color)
    }
}

@Composable
private fun TrashConfirmContent(
    title: String,
    message: String,
    confirmText: String,
    danger: Boolean,
    busy: Boolean,
    error: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    Text(
        title,
        fontSize = FontSize.title,
        fontWeight = FontWeight.Bold,
        color = MiuixTheme.colorScheme.onSurface,
        modifier = Modifier.padding(vertical = Space.xs),
    )
    Spacer(Modifier.height(Space.xs))
    Text(message, fontSize = FontSize.body, lineHeight = 22.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
    if (error.isNotEmpty()) {
        Spacer(Modifier.height(Space.xs))
        Text(error, fontSize = FontSize.caption, color = MiuixTheme.colorScheme.error)
    }
    Spacer(Modifier.height(Space.lg))
    Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
        TextButton(
            text = "取消",
            onClick = onDismiss,
            enabled = !busy,
            modifier = Modifier.weight(1f).height(Control.buttonHeight),
            colors = ButtonDefaults.textButtonColors(color = Color.Transparent, textColor = MiuixTheme.colorScheme.onSurfaceVariantSummary),
            insideMargin = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            minWidth = 0.dp,
        )
        Button(
            onClick = onConfirm,
            enabled = !busy,
            modifier = Modifier.weight(1f).height(Control.buttonHeight),
            colors = if (danger) {
                ButtonDefaults.buttonColors(color = MiuixTheme.colorScheme.error)
            } else {
                ButtonDefaults.buttonColorsPrimary()
            },
            insideMargin = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        ) {
            if (busy) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    colors = ProgressIndicatorDefaults.progressIndicatorColors(
                        foregroundColor = MiuixTheme.colorScheme.onPrimary,
                    ),
                    size = 18.dp,
                )
            } else {
                Text(confirmText, fontSize = FontSize.body, fontWeight = FontWeight.Medium, color = MiuixTheme.colorScheme.onPrimary)
            }
        }
    }
}

@Composable
private fun TrashItemContent(
    file: PanFile,
    onDismiss: () -> Unit,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        FileTypeIcon(file, 44.dp)
        Spacer(Modifier.width(Space.sm))
        Column(Modifier.weight(1f)) {
            Text(
                file.name,
                fontSize = FontSize.titleCompact,
                fontWeight = FontWeight.Medium,
                color = MiuixTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                trashMetadata(file),
                fontSize = FontSize.caption,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
    }
    Spacer(Modifier.height(Space.md))
    TextButton(
        text = "还原",
        onClick = onRestore,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(Space.xs))
    TextButton(
        text = "彻底删除",
        onClick = onDelete,
        modifier = Modifier.fillMaxWidth(),
        colors = ButtonDefaults.textButtonColors(
            color = MiuixTheme.colorScheme.error.copy(alpha = 0.1f),
            textColor = MiuixTheme.colorScheme.error,
        ),
    )
    Spacer(Modifier.height(Space.xs))
    TextButton(
        text = "取消",
        onClick = onDismiss,
        modifier = Modifier.fillMaxWidth().height(Control.buttonHeight),
        colors = ButtonDefaults.textButtonColors(color = Color.Transparent, textColor = MiuixTheme.colorScheme.onSurfaceVariantSummary),
        insideMargin = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
        minWidth = 0.dp,
    )
}
