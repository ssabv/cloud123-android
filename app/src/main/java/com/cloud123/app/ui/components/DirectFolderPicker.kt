package com.cloud123.app.ui.components

import android.os.Environment
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cloud123.app.ui.files.AppSheet
import com.cloud123.app.ui.theme.Control
import com.cloud123.app.ui.theme.FontSize
import com.cloud123.app.ui.theme.MiuixSymbols
import com.cloud123.app.ui.theme.Space
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.BreadcrumbBar
import top.yukonga.miuix.kmp.basic.BreadcrumbItem
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.ProgressIndicatorDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun DirectFolderPicker(
    title: String,
    onDismiss: () -> Unit,
    onSelect: (File) -> Unit,
) {
    val root = remember { Environment.getExternalStorageDirectory().canonicalFile }
    var directory by remember { mutableStateOf(root) }
    var children by remember { mutableStateOf<List<File>>(emptyList()) }
    var loadError by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    var reloadToken by remember { mutableStateOf(0) }

    val pathDirectories = remember(root, directory) {
        val reversed = mutableListOf(directory)
        var current = directory
        while (current.path != root.path) {
            val parent = current.parentFile ?: break
            if (!parent.isWithin(root)) break
            reversed += parent
            current = parent
        }
        reversed.asReversed()
    }
    val currentName = if (directory.path == root.path) "根目录" else directory.name

    LaunchedEffect(directory, reloadToken) {
        loading = true
        loadError = ""
        runCatching {
            withContext(Dispatchers.IO) {
                require(directory.isDirectory && directory.canRead()) { "无法读取此目录" }
                directory.listFiles()?.mapNotNull { child ->
                    if (!child.isDirectory) return@mapNotNull null
                    runCatching {
                        child.canonicalFile.takeIf {
                            it.isDirectory && it.canRead() && it.isWithin(root)
                        }
                    }.getOrNull()
                }?.sortedBy { it.name.lowercase() } ?: error("无法读取此目录")
            }
        }.onSuccess {
            children = it
            loading = false
        }.onFailure {
            if (it is kotlinx.coroutines.CancellationException) throw it
            loadError = it.message?.takeIf { message -> message.isNotBlank() } ?: "无法读取此目录"
            loading = false
        }
    }

    AppSheet(onDismiss = onDismiss) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (pathDirectories.size > 1) {
                IconButton(
                    onClick = {
                        loading = true
                        directory = pathDirectories[pathDirectories.lastIndex - 1]
                    },
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        MiuixSymbols.chevronBackward,
                        contentDescription = "上一级",
                        modifier = Modifier.size(22.dp),
                        tint = MiuixTheme.colorScheme.onSurface,
                    )
                }
                Spacer(Modifier.width(Space.xxs))
            }
            Text(
                text = title,
                fontSize = FontSize.title,
                fontWeight = FontWeight.Bold,
                color = MiuixTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = "「$currentName」",
                fontSize = FontSize.caption,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(Space.xs))
        BreadcrumbBar(
            items = pathDirectories.mapIndexed { index, folder ->
                BreadcrumbItem(path = folder.path, text = if (index == 0) "根目录" else folder.name)
            },
            onItemClick = { index ->
                if (index in 0 until pathDirectories.lastIndex) {
                    loading = true
                    directory = pathDirectories[index]
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(Space.xs))
        HorizontalDivider(thickness = Control.hairline, color = MiuixTheme.colorScheme.dividerLine)

        Box(Modifier.fillMaxWidth().heightIn(min = 200.dp, max = 320.dp)) {
            when {
                loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 2.dp,
                        colors = ProgressIndicatorDefaults.progressIndicatorColors(
                            foregroundColor = MiuixTheme.colorScheme.primary,
                        ),
                        size = 24.dp,
                    )
                }
                loadError.isNotEmpty() -> Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(loadError, fontSize = FontSize.caption, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                    TextButton(
                        text = "重试",
                        onClick = {
                            loading = true
                            reloadToken++
                        },
                        colors = ButtonDefaults.textButtonColors(
                            color = androidx.compose.ui.graphics.Color.Transparent,
                            textColor = MiuixTheme.colorScheme.primary,
                        ),
                        insideMargin = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        minWidth = 0.dp,
                    )
                }
                children.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        "此文件夹内没有子文件夹",
                        fontSize = FontSize.caption,
                        color = MiuixTheme.colorScheme.onSurfaceVariantActions,
                    )
                }
                else -> LazyColumn {
                    items(children, key = { it.path }) { child ->
                        ArrowPreference(
                            title = child.name,
                            startAction = {
                                FolderIcon(width = 26.dp)
                                Spacer(Modifier.width(Space.sm))
                            },
                            onClick = {
                                loading = true
                                directory = child
                            },
                        )
                    }
                }
            }
        }

        HorizontalDivider(thickness = Control.hairline, color = MiuixTheme.colorScheme.dividerLine)
        Spacer(Modifier.height(Space.sm))
        Button(
            onClick = { onSelect(directory) },
            modifier = Modifier.fillMaxWidth().height(Control.buttonHeight),
            colors = ButtonDefaults.buttonColorsPrimary(),
            insideMargin = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Text(
                "选择此文件夹",
                fontSize = FontSize.body,
                fontWeight = FontWeight.Medium,
                color = MiuixTheme.colorScheme.onPrimary,
            )
        }
    }
}

private fun File.isWithin(root: File): Boolean =
    path == root.path || path.startsWith(root.path.trimEnd(File.separatorChar) + File.separator)
