package com.cloud123.app.ui.transfer

import com.cloud123.app.data.OfflineBatchRunner
import com.cloud123.app.ui.theme.MiuixSymbols
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Button
import androidx.compose.ui.unit.Dp
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import com.cloud123.app.ui.displayMessage
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cloud123.app.AppGraph
import com.cloud123.app.data.OfflineTask
import com.cloud123.app.ui.components.CollectionError
import com.cloud123.app.ui.components.CollectionNotice
import com.cloud123.app.ui.components.FileListPlaceholder
import com.cloud123.app.ui.components.noticeViewport
import com.cloud123.app.ui.files.AppSheet
import com.cloud123.app.ui.theme.Control
import com.cloud123.app.ui.theme.FontSize
import com.cloud123.app.ui.theme.Space
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun OfflineList(
    bottomClearance: Dp,
    tasks: List<OfflineTask>,
    loading: Boolean,
    error: String,
    onReload: () -> Unit,
    onAdd: () -> Unit,
    onCancel: (OfflineTask) -> Unit,
    onRetry: (OfflineTask) -> Unit,
    onRemove: (OfflineTask) -> Unit,
    onClearFinished: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        val showInlineError = error.isNotBlank() && tasks.isNotEmpty()
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = Space.md, vertical = Space.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (showInlineError) error.displayMessage("加载失败，请稍后重试") else "支持磁力链接和直链",
                fontSize = FontSize.caption,
                color = if (showInlineError) MiuixTheme.colorScheme.error else MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.weight(1f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Button(
                onClick = onAdd,
                colors = ButtonDefaults.buttonColors(color = MiuixTheme.colorScheme.tertiaryContainer),
                insideMargin = PaddingValues(horizontal = Space.sm, vertical = 6.dp),
                minWidth = 0.dp,
                minHeight = Control.touch,
            ) {
                Icon(MiuixSymbols.add, contentDescription = null, tint = MiuixTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("新建任务", fontSize = FontSize.caption, color = MiuixTheme.colorScheme.primary, fontWeight = FontWeight.Medium)
            }
        }
        if (tasks.isEmpty()) {
            val viewport = Modifier.padding(bottom = bottomClearance)
            when {
                error.isNotBlank() -> CollectionError(
                    title = "离线任务加载失败",
                    message = error.displayMessage("请稍后重试"),
                    modifier = viewport.noticeViewport(),
                    onRetry = onReload,
                )
                loading -> FileListPlaceholder(viewport, "正在加载离线任务")
                else -> CollectionNotice(
                    icon = MiuixSymbols.download,
                    title = "暂无离线任务",
                    description = "点「新建任务」，粘贴磁力链接或直链开始下载",
                    modifier = viewport.noticeViewport(),
                )
            }
            return@Column
        }
        val (active, failed, done) = remember(tasks) {
            val (act, inact) = tasks.partition { it.active }
            val (dn, fl) = inact.partition { it.success }
            Triple(act, fl, dn)
        }
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = Space.md, end = Space.md, bottom = bottomClearance),
        ) {
            if (active.isNotEmpty()) {
                item(key = "off_header_active", contentType = "header") { TransferGroupHeader("进行中 ${active.size}") }
                items(active, key = { it.id }, contentType = { "offline" }) { task ->
                    OfflineRow(task, onCancel, onRetry, onRemove)
                }
            }
            if (failed.isNotEmpty()) {
                item(key = "off_header_failed", contentType = "header") {
                    val label = if (failed.all { it.status == 1 }) "下载失败" else "未完成"
                    TransferGroupHeader("$label ${failed.size}")
                }
                items(failed, key = { it.id }, contentType = { "offline" }) { task ->
                    OfflineRow(task, onCancel, onRetry, onRemove)
                }
            }
            if (done.isNotEmpty()) {
                item(key = "off_header_done", contentType = "header") {
                    TransferGroupHeader("已完成 ${done.size}") {
                        TextButton(
                            text = "清空记录",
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
                items(done, key = { it.id }, contentType = { "offline" }) { task ->
                    OfflineRow(task, onCancel, onRetry, onRemove)
                }
            }
        }
    }
}

@Composable
private fun OfflineRow(
    task: OfflineTask,
    onCancel: (OfflineTask) -> Unit,
    onRetry: (OfflineTask) -> Unit,
    onRemove: (OfflineTask) -> Unit,
) {
    val failed = task.status == 1
    TransferCard(
        name = task.name,
        status = when {
            failed -> task.failReason.displayMessage("下载失败，请重试")
            task.success -> "已完成"
            task.active -> statusLabel(task)
            else -> "${statusLabel(task)} · ${transferSizeLabel(task.downloaded, task.size)}"
        },
        bytes = task.downloaded,
        total = task.size,
        speed = if (task.status == 0) task.speed else 0,
        progress = if (task.active) task.progress.coerceIn(0, 100) / 100f else null,
        completed = task.success,
        failed = failed,
        timestamp = when {
            task.active -> 0
            task.success -> task.finishedAt
            else -> task.createdAt
        },
        actions = {
            when {
                failed -> TransferControl("重试") { onRetry(task) }
                task.active -> IconButton(onClick = { onCancel(task) }, modifier = Modifier.size(48.dp)) {
                    Icon(MiuixSymbols.close1, "取消任务", Modifier.size(18.dp), tint = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                }
                else -> TransferControl("删除") { onRemove(task) }
            }
        },
    )
}

private fun statusLabel(task: OfflineTask): String = when (task.status) {
    0 -> if (task.progress > 0) "下载中" else "寻找资源中"
    3 -> "重试中"
    else -> "等待中"
}

@Composable
fun OfflineAddSheet(onDismiss: () -> Unit, onFinished: () -> Unit) {
    val runner = AppGraph.offlineBatch
    val state by runner.state.collectAsState()
    val links = remember(state.text) { com.cloud123.app.data.OfflineBatchRules.links(state.text) }
    AppSheet(onDismiss = onDismiss) {
        OfflineAddContent(
            state = state,
            links = links,
            onFinished = onFinished,
            onText = runner::setText,
            retry = { runner.start(retryFailed = true) },
            clearUnknown = { runner.clearUnknown(it) },
            stop = runner::stop,
            start = { runner.start() },
        )
    }
}

@Composable
internal fun OfflineAddContent(
    state: OfflineBatchRunner.State,
    links: List<String>,
    onFinished: () -> Unit,
    onText: (String) -> Unit,
    retry: () -> Unit,
    clearUnknown: (String) -> Unit,
    stop: () -> Unit,
    start: () -> Unit,
) {
    Text("离线下载", fontSize = FontSize.title, fontWeight = FontWeight.Medium, color = MiuixTheme.colorScheme.onSurface)
    Spacer(Modifier.height(Space.xs))
    Text("每行一条 magnet: 或 http(s) 链接，最多100条。关闭面板后当前批次仍会继续；进程退出不自动重发提交。", fontSize = FontSize.caption, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
    Spacer(Modifier.height(Space.sm))
    TextField(
        value = state.text,
        onValueChange = onText,
        enabled = !state.running,
        modifier = Modifier.fillMaxWidth().heightIn(min = 100.dp, max = 180.dp),
        label = "magnet:?xt=urn:btih:…",
        useLabelAsPlaceholder = true,
    )
    Text("已识别 ${links.size} 条" + if (links.size > 100) "，本批仅处理前100条" else "", fontSize = FontSize.caption, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
    if (state.message.isNotEmpty()) Text(state.message, fontSize = FontSize.caption, color = MiuixTheme.colorScheme.primary)
    if (state.items.isNotEmpty()) {
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 260.dp), contentPadding = PaddingValues(vertical = Space.xs)) {
            items(state.items, key = { it.url }) { item ->
                Column(Modifier.fillMaxWidth().padding(vertical = Space.xs)) {
                    Text(item.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = FontSize.sub, color = MiuixTheme.colorScheme.onSurface)
                    Text(item.message, fontSize = FontSize.caption, color = when (item.phase) {
                        com.cloud123.app.data.OfflineBatchRunner.Phase.OK, com.cloud123.app.data.OfflineBatchRunner.Phase.EXISTS -> MiuixTheme.colorScheme.primary
                        com.cloud123.app.data.OfflineBatchRunner.Phase.FAILED, com.cloud123.app.data.OfflineBatchRunner.Phase.UNKNOWN -> MiuixTheme.colorScheme.error
                        else -> MiuixTheme.colorScheme.onSurfaceVariantSummary
                    })
                    if (item.phase == OfflineBatchRunner.Phase.UNKNOWN && item.resourceId.isNotBlank()) {
                        TextButton(
                            text = "已核对任务列表，解除保护",
                            enabled = !state.running,
                            onClick = { clearUnknown(item.url) },
                            colors = ButtonDefaults.textButtonColors(color = Color.Transparent, textColor = MiuixTheme.colorScheme.error),
                            insideMargin = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            minWidth = 0.dp,
                        )
                    }
                }
            }
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
        TextButton(
            text = if (state.running) "后台继续" else "关闭",
            onClick = onFinished,
            colors = ButtonDefaults.textButtonColors(color = Color.Transparent, textColor = MiuixTheme.colorScheme.primary),
            insideMargin = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            minWidth = 0.dp,
        )
        TextButton(
            text = "重试失败",
            enabled = !state.running && state.items.any { it.phase == com.cloud123.app.data.OfflineBatchRunner.Phase.FAILED },
            onClick = retry,
            colors = ButtonDefaults.textButtonColors(color = Color.Transparent, textColor = MiuixTheme.colorScheme.primary),
            insideMargin = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            minWidth = 0.dp,
        )
        Spacer(Modifier.weight(1f))
        if (state.running) TextButton(
            text = if (state.stopping) "停止中…" else "停止",
            onClick = stop,
            enabled = !state.stopping,
            colors = ButtonDefaults.textButtonColors(color = Color.Transparent, textColor = MiuixTheme.colorScheme.primary),
            insideMargin = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            minWidth = 0.dp,
        )
        else TextButton(
            text = "开始 / 继续",
            onClick = start,
            enabled = links.isNotEmpty(),
            colors = ButtonDefaults.textButtonColors(color = Color.Transparent, textColor = MiuixTheme.colorScheme.primary),
            insideMargin = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            minWidth = 0.dp,
        )
    }
    Spacer(Modifier.height(Space.xs))
}
