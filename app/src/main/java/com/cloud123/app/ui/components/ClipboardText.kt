package com.cloud123.app.ui.components

import android.content.ClipData
import android.content.Context
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard

/** 新剪贴板 API 的纯文本读写封装，替代已废弃的 LocalClipboardManager.setText/getText。 */
internal suspend fun Clipboard.copyPlainText(text: String) {
    setClipEntry(ClipEntry(ClipData.newPlainText("Cloud123", text)))
}

internal suspend fun Clipboard.readPlainText(context: Context): String {
    val entry = getClipEntry() ?: return ""
    val data = entry.clipData
    if (data.itemCount <= 0) return ""
    return data.getItemAt(0).coerceToText(context)?.toString().orEmpty()
}