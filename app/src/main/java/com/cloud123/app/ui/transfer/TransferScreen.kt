package com.cloud123.app.ui.transfer

import com.cloud123.app.ui.displayMessage
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.flow.retryWhen
import kotlin.math.roundToInt
import com.cloud123.app.ui.userMessage
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.RowScope
import com.cloud123.app.core.formatShortDateTime
import com.cloud123.app.core.formatSize
import com.cloud123.app.ui.theme.MiuixSymbols
import androidx.compose.ui.unit.Dp
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.ProgressIndicatorDefaults
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.TabRowWithContour
import top.yukonga.miuix.kmp.overlay.OverlayListPopup
import top.yukonga.miuix.kmp.basic.ListPopupColumn
import top.yukonga.miuix.kmp.theme.MiuixTheme
import com.cloud123.app.ui.components.CollectionError
import com.cloud123.app.ui.components.NoticeAction
import com.cloud123.app.ui.components.CollectionNotice
import com.cloud123.app.ui.components.FileListPlaceholder
import com.cloud123.app.ui.components.noticeViewport
import com.cloud123.app.ui.components.PageIconButton
import com.cloud123.app.ui.components.PageScaffold
import com.cloud123.app.ui.components.DirectFolderPicker
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.net.Uri
import com.cloud123.app.AppGraph
import com.cloud123.app.core.formatSpeed
import com.cloud123.app.data.DownloadSnapshot
import com.cloud123.app.data.OfflineTask
import com.cloud123.app.data.UploadConflictPolicy
import com.cloud123.app.data.UploadPhase
import com.cloud123.app.data.UploadTask
import com.cloud123.app.ui.components.FileTypeIcon
import com.cloud123.app.ui.files.AppSheet
import com.cloud123.app.ui.theme.Control
import com.cloud123.app.ui.theme.FontSize
import com.cloud123.app.ui.theme.Radius
import com.cloud123.app.ui.theme.Space
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

internal enum class TransferTab(val label: String) {
    UPLOAD("上传"),
    DOWNLOAD("下载"),
    OFFLINE("离线下载"),
}

/** 传输中心：保留历史系统下载，新下载支持暂停继续与目录保存。 */
@Composable
fun TransferScreen(bottomClearance: Dp, offlineRequest: Int = 0, downloadRequest: Int = 0, uploadRequest: Int = 0, active: Boolean = true) {
    val repository = AppGraph.downloads
    val context = androidx.compose.ui.platform.LocalContext.current
    var tab by remember { mutableStateOf(TransferTab.UPLOAD) }
    var snapshots by remember { mutableStateOf<List<DownloadSnapshot>?>(null) }
    var offlineTasks by remember { mutableStateOf<List<OfflineTask>?>(null) }
    var offlineError by remember { mutableStateOf("") }
    var offlineRefresh by remember { mutableStateOf(0) }
    var showOfflineAdd by remember { mutableStateOf(false) }
    var showAddMenu by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var downloadMessage by remember { mutableStateOf("") }
    var legacyRefresh by remember { mutableStateOf(0) }
    var downloadError by remember { mutableStateOf("") }
    var uploadError by remember { mutableStateOf("") }
    var destinationLabel by remember { mutableStateOf(repository.destinationLabel()) }
    var isDefaultDestination by remember { mutableStateOf(repository.isDefaultDestination()) }
    val destinationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if(uri!=null)scope.launch {
            val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { repository.setDestination(uri) }
            destinationLabel = repository.destinationLabel()
            isDefaultDestination = repository.isDefaultDestination()
            downloadMessage = result.fold({ "保存目录已更新；暂停或失败的任务请点击继续/重试" }, { it.userMessage("保存目录授权失败") })
        }
    }
    var showAllFilesDialog by remember { mutableStateOf(false) }
    var showDirectDestinationPicker by remember { mutableStateOf(false) }
    var pendingDestinationPick by remember { mutableStateOf(false) }
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME && pendingDestinationPick &&
                com.cloud123.app.data.PublicDownloads.hasDirectFilesystemAccess()
            ) {
                pendingDestinationPick = false
                showDirectDestinationPicker = true
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    var legacyStorageGranted by remember {
        mutableStateOf(
            android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q ||
                androidx.core.content.ContextCompat.checkSelfPermission(
                    context, android.Manifest.permission.WRITE_EXTERNAL_STORAGE,
                ) == android.content.pm.PackageManager.PERMISSION_GRANTED,
        )
    }
    val legacyStorageLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        legacyStorageGranted = granted
        if (!granted) downloadMessage = "未授予存储权限，旧系统无法保存到 Download/123云盘"
    }
    val uploadLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            tab = TransferTab.UPLOAD
            uploadError = ""
            scope.launch {
                runCatching { AppGraph.uploads.enqueueBatch(uris.map { it to "0" }) }
                    .onFailure { uploadError = it.userMessage("上传准备失败，请重新选择文件") }
            }
        }
    }

    LaunchedEffect(offlineRequest) {
        if (offlineRequest > 0) tab = TransferTab.OFFLINE
    }
    LaunchedEffect(downloadRequest) {
        if (downloadRequest > 0) tab = TransferTab.DOWNLOAD
    }
    LaunchedEffect(uploadRequest) {
        if (uploadRequest > 0) tab = TransferTab.UPLOAD
    }

    LaunchedEffect(tab, active, repository, legacyRefresh, lifecycleOwner) {
        if (!active || tab != TransferTab.DOWNLOAD) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            repository.observeSnapshots()
                .retryWhen { error, _ ->
                    if (error !is Exception) throw error
                    downloadError = error.userMessage("下载记录刷新失败，请稍后重试")
                    delay(5_000)
                    true
                }
                .collect { rows ->
                    snapshots = rows
                    downloadError = ""
                }
        }
    }
    LaunchedEffect(tab, offlineRefresh, active, lifecycleOwner) {
        if (!active || tab != TransferTab.OFFLINE) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (isActive) {
                try {
                    offlineTasks = AppGraph.offline.listAll()
                    offlineError = ""
                } catch (error: Exception) {
                    offlineError = error.userMessage("离线任务加载失败")
                }
                delay(5_000)
            }
        }
    }

    // 页面隐藏时不构建实时任务列表，传输管理器仍在后台运行。
    if (!active) return

    if (showOfflineAdd) {
        OfflineAddSheet(
            onDismiss = { showOfflineAdd = false },
            onFinished = {
                showOfflineAdd = false
                offlineRefresh++
            },
        )
    }

    if (showAllFilesDialog) {
        com.cloud123.app.ui.components.AllFilesAccessDialog(
            reason = "自选下载保存目录",
            onDismiss = { showAllFilesDialog = false },
            onAuthorize = { pendingDestinationPick = true },
            onContinueWithout = { pendingDestinationPick = false; destinationLauncher.launch(null) },
        )
    }
    if (showDirectDestinationPicker) {
        DirectFolderPicker(
            title = "选择下载保存目录",
            onDismiss = { showDirectDestinationPicker = false },
            onSelect = { directory ->
                showDirectDestinationPicker = false
                scope.launch {
                    val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        repository.setDirectDestination(directory)
                    }
                    destinationLabel = repository.destinationLabel()
                    isDefaultDestination = repository.isDefaultDestination()
                    downloadMessage = result.fold(
                        { "保存目录已更新；暂停或失败的任务请点击继续/重试" },
                        { it.userMessage("保存目录不可用") },
                    )
                }
            },
        )
    }
    TransferContent(
        tab = tab,
        showAddMenu = showAddMenu,
        onTab = { tab = it },
        onShowAddMenu = { showAddMenu = it },
        onAddOffline = { showOfflineAdd = true },
        onUpload = { uploadLauncher.launch(it) },
        content = {
            when (tab) {
                TransferTab.DOWNLOAD -> Column(Modifier.fillMaxSize()) {
                    if (repository.storageError.isNotBlank()) Text(repository.storageError, color = MiuixTheme.colorScheme.error, fontSize = FontSize.sub, modifier = Modifier.padding(Space.md))
                    Card(modifier = Modifier.fillMaxWidth().padding(horizontal = Space.md)) {
                        if (!legacyStorageGranted) {
                            ArrowPreference(
                                title = "存储权限",
                                summary = "旧系统保存到 Download/123云盘需要，点击授权",
                                onClick = { legacyStorageLauncher.launch(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) },
                            )
                        }
                        ArrowPreference(title = "保存目录", summary = destinationLabel, onClick = {
                            if (com.cloud123.app.data.PublicDownloads.hasDirectFilesystemAccess()) showDirectDestinationPicker = true
                            else if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) showAllFilesDialog = true
                            else destinationLauncher.launch(null)
                        })
                        if (!isDefaultDestination) {
                            BasicComponent(title = "恢复默认目录", summary = "Download/123云盘", onClick = {
                                runCatching { repository.clearDestination() }
                                    .onSuccess {
                                        destinationLabel = repository.destinationLabel()
                                        isDefaultDestination = true
                                        downloadMessage = "已恢复默认保存目录 Download/123云盘"
                                    }
                                    .onFailure { downloadMessage = it.userMessage("恢复默认目录失败") }
                            })
                        }
                    }
                    if (snapshots.isNullOrEmpty() && downloadError.isNotBlank()) {
                        CollectionError(
                            title = "下载记录加载失败",
                            message = downloadError,
                            modifier = Modifier.padding(bottom = bottomClearance).noticeViewport(),
                            onRetry = { legacyRefresh++ },
                        )
                        return@Column
                    }
                    if (downloadError.isNotBlank()) {
                        Text(downloadError, modifier = Modifier.padding(horizontal = Space.md), fontSize = FontSize.caption, color = MiuixTheme.colorScheme.error)
                    }
                    if (downloadMessage.isNotBlank()) {
                        Text(downloadMessage, modifier = Modifier.padding(horizontal = Space.md), fontSize = FontSize.caption, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                    }
                    val rows = snapshots
                    if (rows == null) {
                        FileListPlaceholder(Modifier.padding(bottom = bottomClearance), "正在加载下载记录")
                        return@Column
                    }
                    DownloadList(
                        bottomClearance = bottomClearance,
                        snapshots = rows,
                        onVerify = { id ->
                            scope.launch {
                                downloadMessage = ""
                                legacyRefresh++
                                runCatching { repository.verifyLegacy(id) }
                                    .onFailure { downloadMessage = it.userMessage("旧下载校验失败") }
                                legacyRefresh++
                            }
                        },
                        onPause = { id ->
                            runCatching { repository.pause(id) }.onFailure { downloadMessage = it.userMessage("暂停失败") }
                        },
                        onRetry = { id ->
                            runCatching { repository.retry(id) }.onFailure { downloadMessage = it.userMessage("重试失败") }
                        },
                        onCancel = { id ->
                            scope.launch {
                                runCatching { repository.cancel(id) }.onFailure { downloadMessage = it.userMessage("取消失败") }
                                if (id > 0) legacyRefresh++
                            }
                        },
                        onClearFinished = {
                            scope.launch {
                                runCatching { repository.clearFinished() }.onFailure { downloadMessage = it.userMessage("清理记录失败") }
                                legacyRefresh++
                            }
                        },
                        onOpen = { task ->
                            if (!openDownloadedFile(context, task)) downloadMessage = "没有可打开此文件的应用，或文件已被移动"
                        },
                    )
                }

                TransferTab.UPLOAD -> {
                    if (uploadError.isNotBlank()) {
                        Text(uploadError, color = MiuixTheme.colorScheme.error, fontSize = FontSize.sub, modifier = Modifier.padding(Space.md))
                    }
                    UploadList(bottomClearance) { showAddMenu = true }
                }

                TransferTab.OFFLINE -> OfflineList(
                    bottomClearance = bottomClearance,
                    tasks = offlineTasks.orEmpty(),
                    loading = offlineTasks == null,
                    error = offlineError,
                    onReload = { offlineRefresh++ },
                    onAdd = { showOfflineAdd = true },
                    onCancel = { task ->
                        scope.launch {
                            runCatching { AppGraph.offline.abort(listOf(task.id)) }
                                .onFailure { offlineError = it.userMessage("取消失败") }
                            offlineRefresh++
                        }
                    },
                    onRetry = { task ->
                        scope.launch {
                            runCatching { AppGraph.offline.retry(listOf(task.id)) }
                                .onFailure { offlineError = it.userMessage("重试失败") }
                            offlineRefresh++
                        }
                    },
                    onRemove = { task ->
                        scope.launch {
                            runCatching { AppGraph.offline.remove(listOf(task.id)) }
                                .onSuccess { offlineTasks = offlineTasks.orEmpty().filterNot { it.id == task.id }; offlineError = "" }
                                .onFailure { offlineError = it.userMessage("删除失败") }
                            offlineRefresh++
                        }
                    },
                    onClearFinished = {
                        scope.launch {
                            runCatching { AppGraph.offline.removeByStatus(listOf(2)) }
                                .onSuccess { offlineTasks = offlineTasks.orEmpty().filterNot { it.success }; offlineError = "" }
                                .onFailure { offlineError = it.userMessage("清空失败") }
                            offlineRefresh++
                        }
                    },
                )
            }
        },
    )
}

@Composable
private fun TransferSegments(current: TransferTab, onSelect: (TransferTab) -> Unit) {
    TabRowWithContour(
        tabs = TransferTab.entries.map { it.label },
        selectedTabIndex = current.ordinal,
        modifier = Modifier.fillMaxWidth().padding(horizontal = Space.md),
        maxWidth = 448.dp,
        onTabSelected = { onSelect(TransferTab.entries[it]) },
    )
}

@Composable
private fun UploadList(bottomClearance: Dp, onUpload: () -> Unit) {
    val repository = AppGraph.uploads
    val tasks = repository.tasks
    if (repository.storageError.isNotBlank()) {
        Text(repository.storageError, color = MiuixTheme.colorScheme.error, fontSize = FontSize.sub, modifier = Modifier.padding(Space.md))
        return
    }
    if (tasks.isEmpty()) {
        CollectionNotice(
            icon = MiuixSymbols.uploadCloud,
            title = "暂无上传任务",
            description = "如需上传整个文件夹，请前往「文件」页",
            modifier = Modifier.padding(bottom = bottomClearance).noticeViewport(),
        ) {
            NoticeAction("上传文件", onUpload)
        }
        return
    }
    UploadTasks(
        bottomClearance = bottomClearance,
        tasks = tasks,
        canRetry = repository::canRetry,
        onRetry = { repository.retry(it) },
        onConflict = { id, policy -> repository.resolveConflict(id, policy) },
        onPause = { repository.pause(it) },
        onRemove = { repository.remove(it) },
        onClear = { repository.clearFinished() },
    )
}

/** Keep the live status beside the icon. Progress and sizes get the entire card width. */
@Composable
internal fun TransferCard(
    name: String,
    status: String,
    bytes: Long,
    total: Long,
    speed: Long,
    progress: Float?,
    completed: Boolean,
    failed: Boolean,
    timestamp: Long = 0,
    onClick: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit,
    extra: @Composable () -> Unit = {},
) {
    val colors = MiuixTheme.colorScheme
    val detailStyle = MiuixTheme.textStyles.footnote2.copy(
        fontSize = FontSize.caption, lineHeight = 16.sp, fontFeatureSettings = "tnum",
    )
    Card(
        modifier = Modifier.fillMaxWidth().padding(vertical = Space.xxs),
        insideMargin = PaddingValues(horizontal = Space.sm, vertical = Space.sm),
        onClick = onClick,
        showIndication = onClick != null,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            FileTypeIcon(fileName = name, size = 40.dp)
            Spacer(Modifier.width(Space.sm))
            Column(Modifier.weight(1f)) {
                Text(name, fontSize = FontSize.body, fontWeight = FontWeight.Medium,
                    color = colors.onSurface, maxLines = 2, lineHeight = 24.sp, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(Space.xxs))
                val details = when {
                    completed -> "$status · ${formatSize(if (total > 0) total else bytes)}"
                    speed > 0 -> "$status · ${formatSpeed(speed)}"
                    else -> status
                }
                Text(details, style = detailStyle,
                    color = when {
                        failed -> colors.error
                        speed > 0 -> colors.primary
                        else -> colors.onSurfaceVariantSummary
                    },
                    maxLines = 3, overflow = TextOverflow.Ellipsis)
                if (timestamp > 0) {
                    Spacer(Modifier.height(Space.xxs))
                    Text(formatShortDateTime(timestamp), style = detailStyle, color = colors.onSurfaceVariantSummary)
                }
            }
            actions()
        }
        if (progress != null) {
            Spacer(Modifier.height(Space.xs))
            val percent = transferPercent(progress, total)
            if (percent != null) {
                LinearProgressIndicator(
                    progress = progress,
                    modifier = Modifier.fillMaxWidth().height(Space.xxs).clip(RoundedCornerShape(Radius.pill)),
                    colors = ProgressIndicatorDefaults.progressIndicatorColors(
                        foregroundColor = colors.primary, backgroundColor = colors.secondaryContainer,
                    ),
                    height = Space.xxs,
                )
                Spacer(Modifier.height(Space.xxs))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.xs),
            ) {
                Text(transferSizeLabel(bytes, total), modifier = Modifier.weight(1f),
                    style = detailStyle, color = colors.onSurfaceVariantSummary)
                if (percent != null) Text("$percent%", style = detailStyle,
                    fontWeight = FontWeight.Medium, color = colors.onSurface)
            }
        }
        extra()
    }
}

internal enum class TransferSection { ACTIVE, ATTENTION, DONE }

internal val DownloadSnapshot.section: TransferSection
    get() = when {
        successful -> TransferSection.DONE
        running && !legacyFinished -> TransferSection.ACTIVE
        else -> TransferSection.ATTENTION
    }

internal val UploadTask.section: TransferSection
    get() = when {
        phase == UploadPhase.DONE -> TransferSection.DONE
        active -> TransferSection.ACTIVE
        else -> TransferSection.ATTENTION
    }

/** Offline tasks can report progress before the size is known. Never round up to completion. */
internal fun transferPercent(progress: Float, total: Long): Int? = when {
    total <= 0 && progress <= 0f -> null
    progress >= 1f -> 100
    else -> (progress * 100).roundToInt().coerceIn(0, 99)
}

internal fun transferSizeLabel(bytes: Long, total: Long): String =
    if (total > 0) "${formatSize(bytes)} / ${formatSize(total)}" else "已传输 ${formatSize(bytes)}"

@Composable
internal fun TransferControl(label: String, onClick: () -> Unit) {
    TextButton(
        text = label, onClick = onClick,
        colors = ButtonDefaults.textButtonColors(color = Color.Transparent, textColor = MiuixTheme.colorScheme.primary),
        insideMargin = PaddingValues(horizontal = Space.xs, vertical = Space.xxs),
        minWidth = 48.dp, minHeight = 48.dp,
    )
}

@Composable
private fun RemoveControl(label: String, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(48.dp)) {
        Icon(MiuixSymbols.close1, label, Modifier.size(18.dp), tint = MiuixTheme.colorScheme.onSurfaceVariantSummary)
    }
}

@Composable
private fun UploadRow(task: UploadTask, retryAvailable: Boolean, onRetry: () -> Unit, onConflict: (UploadConflictPolicy) -> Unit, onCancel: () -> Unit) {
    val failed = task.phase == UploadPhase.ERROR
    val paused = task.phase == UploadPhase.PAUSED
    TransferCard(
        name = task.name,
        status = if (failed || paused) task.error.displayMessage(task.phase.label) else task.phase.label,
        bytes = task.bytes,
        total = task.size,
        speed = if (task.phase == UploadPhase.UPLOADING) task.speed else 0,
        progress = task.progress.takeIf { task.active || paused },
        completed = task.phase == UploadPhase.DONE,
        failed = failed,
        actions = {
            if (task.active) {
                IconButton(onClick = onCancel, modifier = Modifier.size(48.dp)) {
                    Icon(MiuixSymbols.pause, "暂停上传", Modifier.size(Control.iconLg), tint = MiuixTheme.colorScheme.primary)
                }
            } else {
                if ((paused || failed) && retryAvailable) TransferControl(if (paused) "继续" else "重试", onRetry)
                RemoveControl("移除记录", onCancel)
            }
        },
    ) {
        if (task.phase == UploadPhase.CONFLICT) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                listOf(UploadConflictPolicy.KEEP_BOTH, UploadConflictPolicy.OVERWRITE, UploadConflictPolicy.SKIP).forEach { policy ->
                    TransferControl(policy.label) { onConflict(policy) }
                }
            }
        }
    }
}

@Composable
internal fun DownloadList(
    bottomClearance: Dp,
    snapshots: List<DownloadSnapshot>,
    onVerify: (Long) -> Unit,
    onPause: (Long) -> Unit,
    onRetry: (Long) -> Unit,
    onCancel: (Long) -> Unit,
    onClearFinished: () -> Unit,
    onOpen: (DownloadSnapshot) -> Unit = {},
) {
    if (snapshots.isEmpty()) {
        CollectionNotice(
            icon = MiuixSymbols.download,
            title = "暂无下载任务",
            description = "在文件的更多操作中选择「下载」",
            modifier = Modifier.padding(bottom = bottomClearance).noticeViewport(),
        )
        return
    }
    val (active, needsAttention, done) = remember(snapshots) {
        val groups = snapshots.groupBy { it.section }
        Triple(
            groups[TransferSection.ACTIVE].orEmpty(),
            groups[TransferSection.ATTENTION].orEmpty(),
            groups[TransferSection.DONE].orEmpty(),
        )
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = Space.md, end = Space.md, bottom = bottomClearance),
    ) {
        if (active.isNotEmpty()) {
            item(key = "dl_header_active", contentType = "header") { TransferGroupHeader("进行中 ${active.size}") }
            items(active, key = { it.id }, contentType = { "download" }) { task ->
                DownloadRow(task, onCancel, onPause, onRetry, onVerify, onOpen)
            }
        }
        if (needsAttention.isNotEmpty()) {
            item(key = "dl_header_attention", contentType = "header") { TransferGroupHeader("待处理 ${needsAttention.size}") }
            items(needsAttention, key = { it.id }, contentType = { "download" }) { task ->
                DownloadRow(task, onCancel, onPause, onRetry, onVerify, onOpen)
            }
        }
        if (done.isNotEmpty()) {
            item(key = "dl_header_done", contentType = "header") {
                TransferGroupHeader("已完成 ${done.size}") {
                    TextButton(
                        text = "清除完成记录",
                        onClick = onClearFinished,
                        colors = ButtonDefaults.textButtonColors(
                            color = Color.Transparent,
                            textColor = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            disabledColor = Color.Transparent,
                        ),
                        insideMargin = PaddingValues(horizontal = Space.xs, vertical = 4.dp),
                        minWidth = 0.dp,
                        minHeight = Control.touch,
                    )
                }
            }
            items(done, key = { it.id }, contentType = { "download" }) { task ->
                DownloadRow(task, onCancel, onPause, onRetry, onVerify, onOpen)
            }
        }
    }
}

@Composable
internal fun TransferGroupHeader(title: String, action: @Composable (() -> Unit)? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = Space.md, bottom = Space.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title, modifier = Modifier.weight(1f), fontSize = FontSize.sub,
            fontWeight = FontWeight.SemiBold, color = MiuixTheme.colorScheme.onSurface,
        )
        action?.invoke()
    }
}

@Composable
private fun DownloadRow(task: DownloadSnapshot, onCancel: (Long) -> Unit, onPause: (Long) -> Unit, onRetry: (Long) -> Unit, onVerify: (Long) -> Unit, onOpen: (DownloadSnapshot) -> Unit = {}) {
    TransferCard(
        name = task.name,
        status = task.statusLabel().displayMessage("下载状态暂时不可用，请稍后重试"),
        bytes = task.bytes,
        total = task.totalBytes,
        speed = if (task.running) task.speed else 0,
        progress = task.progress.takeUnless { task.successful || task.failed || task.legacyFinished },
        completed = task.successful,
        failed = task.failed,
        onClick = if (task.successful && task.localUri.isNotBlank()) ({ onOpen(task) }) else null,
        actions = {
            if (task.legacyFinished && !task.verifying && !task.successful) {
                TransferControl("校验") { onVerify(task.id) }
            }
            if (task.managed && !task.successful) {
                if (task.running) {
                    IconButton(onClick = { onPause(task.id) }, modifier = Modifier.size(48.dp)) {
                        Icon(MiuixSymbols.pause, "暂停下载", Modifier.size(Control.iconLg), tint = MiuixTheme.colorScheme.primary)
                    }
                } else {
                    TransferControl(if (task.failed) "重试" else "继续") { onRetry(task.id) }
                }
            }
            val finished = task.successful || task.failed || task.legacyFinished
            RemoveControl(if (finished) "移除记录" else "取消下载") { onCancel(task.id) }
        },
    )
}

@Composable
internal fun TransferContent(
    tab: TransferTab,
    showAddMenu: Boolean,
    onTab: (TransferTab) -> Unit,
    onShowAddMenu: (Boolean) -> Unit,
    onAddOffline: () -> Unit,
    onUpload: (Array<String>) -> Unit,
    content: @Composable () -> Unit,
) {
    PageScaffold(
        title = "传输",
        actions = {
            Box {
                val addTask: () -> Unit = {
                    if (tab == TransferTab.OFFLINE) onAddOffline() else onShowAddMenu(true)
                }
                val addDescription = if (tab == TransferTab.OFFLINE) "新建任务" else "继续添加"
                PageIconButton(onClick = addTask) {
                    Icon(MiuixSymbols.add, addDescription, Modifier.size(24.dp))
                }
                if (showAddMenu) {
                    OverlayListPopup(
                        show = true,
                        onDismissRequest = { onShowAddMenu(false) },
                    ) {
                        ListPopupColumn {
                            UploadMenuContent(onShowAddMenu, onUpload)
                        }
                    }
                }
            }
        },
    ) {

        TransferSegments(current = tab, onSelect = onTab)
        Spacer(Modifier.height(Space.xs))
        content()
    }
}

@Composable
internal fun UploadTasks(
    bottomClearance: Dp,
    tasks: List<UploadTask>,
    canRetry: (Long) -> Boolean,
    onRetry: (Long) -> Unit,
    onConflict: (Long, UploadConflictPolicy) -> Unit,
    onPause: (Long) -> Unit,
    onRemove: (Long) -> Unit,
    onClear: () -> Unit,
) {
    val (active, attention, done) = remember(tasks) {
        val groups = tasks.groupBy { it.section }
        Triple(
            groups[TransferSection.ACTIVE].orEmpty(),
            groups[TransferSection.ATTENTION].orEmpty(),
            groups[TransferSection.DONE].orEmpty(),
        )
    }
    val hasFailures = attention.any { it.phase == UploadPhase.ERROR }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = Space.md, end = Space.md, bottom = bottomClearance),
    ) {
        if (active.isNotEmpty()) {
            item(key = "up_header_active", contentType = "header") { TransferGroupHeader("进行中 ${active.size}") }
            items(active, key = { it.id }, contentType = { "upload" }) { task ->
                UploadRow(task, retryAvailable = canRetry(task.id), onRetry = { onRetry(task.id) }, onConflict = { onConflict(task.id, it) }) { onPause(task.id) }
            }
        }
        if (attention.isNotEmpty()) {
            item(key = "up_header_attention", contentType = "header") { TransferGroupHeader("待处理 ${attention.size}") }
            items(attention, key = { it.id }, contentType = { "upload" }) { task ->
                UploadRow(task, retryAvailable = canRetry(task.id), onRetry = { onRetry(task.id) }, onConflict = { onConflict(task.id, it) }) { onRemove(task.id) }
            }
        }
        if (done.isNotEmpty() || hasFailures) {
            item(key = "up_header_done", contentType = "header") {
                TransferGroupHeader(if (done.isEmpty()) "" else "已完成 ${done.size}") {
                    TextButton(
                        text = when {
                            done.isEmpty() -> "清除失败记录"
                            hasFailures -> "清除完成和失败记录"
                            else -> "清除完成记录"
                        },
                        onClick = onClear,
                        colors = ButtonDefaults.textButtonColors(
                            color = Color.Transparent,
                            textColor = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            disabledColor = Color.Transparent,
                        ),
                        insideMargin = PaddingValues(horizontal = Space.xs, vertical = 4.dp),
                        minWidth = 0.dp,
                        minHeight = Control.touch,
                    )
                }
            }
            items(done, key = { it.id }, contentType = { "upload" }) { task ->
                UploadRow(task, retryAvailable = canRetry(task.id), onRetry = { onRetry(task.id) }, onConflict = { onConflict(task.id, it) }) { onRemove(task.id) }
            }
        }
    }
}

@Composable
internal fun UploadMenuContent(
    onShowAddMenu: (Boolean) -> Unit,
    onUpload: (Array<String>) -> Unit,
) {
    BasicComponent(
        title = "照片/视频",
        onClick = {
            onShowAddMenu(false)
            onUpload(arrayOf("image/*", "video/*"))
        },
    )
    BasicComponent(
        title = "文件",
        onClick = {
            onShowAddMenu(false)
            onUpload(arrayOf("*/*"))
        },
    )
}


/** 已下载文件用系统选择器打开：content Uri 直接用，file 路径走 FileProvider。 */
private fun openDownloadedFile(context: android.content.Context, task: DownloadSnapshot): Boolean {
    val raw = task.localUri.trim()
    if (raw.isEmpty()) return false
    val parsed = android.net.Uri.parse(raw)
    val uri = when (parsed.scheme) {
        "content" -> parsed
        "file" -> runCatching {
            androidx.core.content.FileProvider.getUriForFile(
                context,
                context.packageName + ".fileprovider",
                java.io.File(parsed.path.orEmpty()),
            )
        }.getOrNull() ?: return false
        else -> runCatching {
            androidx.core.content.FileProvider.getUriForFile(
                context,
                context.packageName + ".fileprovider",
                java.io.File(raw),
            )
        }.getOrNull() ?: return false
    }
    val ext = task.name.substringAfterLast('.', "").lowercase()
    val mime = android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
        ?: runCatching { context.contentResolver.getType(uri) }.getOrNull()
        ?: "*/*"
    val view = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
        setDataAndType(uri, mime)
        addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    return runCatching {
        context.startActivity(android.content.Intent.createChooser(view, "选择用什么应用打开"))
        true
    }.getOrDefault(false)
}
