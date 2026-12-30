package com.cloud123.app.ui.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.Alignment
import top.yukonga.miuix.kmp.basic.Surface
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.cloud123.app.model.FileTypeFilter
import com.cloud123.app.ui.theme.Control
import com.cloud123.app.ui.theme.FontSize
import com.cloud123.app.ui.theme.Space
import com.cloud123.app.ui.theme.MiuixSymbols
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.InputField
import top.yukonga.miuix.kmp.basic.SearchBar
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun CloudSearch(
    query: String,
    onQueryChange: (String) -> Unit,
    label: String,
    onSearch: (String) -> Unit = {},
    onOpen: (() -> Unit)? = null,
    onCancel: (() -> Unit)? = null,
    onSearchAction: (() -> Unit)? = null,
    horizontalInset: Dp = Space.md,
) {
    // 结果和返回操作属于页面。保持 SearchBar 的结果层关闭，InputField 独立处理焦点。
    var editing by remember { mutableStateOf(onCancel != null) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        SearchBar(
            modifier = Modifier.weight(1f),
            insideMargin = DpSize(if (onOpen == null) horizontalInset else 0.dp, Space.xs),
            expanded = false,
            onExpandedChange = {},
            inputField = {
                if (onOpen != null) {
                    Surface(onClick = onOpen, color = Color.Transparent) {
                        InputField(
                            query = query,
                            onQueryChange = onQueryChange,
                            label = label,
                            onSearch = onSearch,
                            expanded = false,
                            onExpandedChange = {},
                            enabled = false,
                        )
                    }
                } else {
                    InputField(
                        query = query,
                        onQueryChange = onQueryChange,
                        label = label,
                        onSearch = onSearch,
                        expanded = editing,
                        onExpandedChange = { editing = it },
                    )
                }
            },
        ) {}
        if (onSearchAction != null) {
            ActionButton(
                text = "搜索",
                onClick = onSearchAction,
                enabled = query.isNotBlank(),
                modifier = Modifier.padding(end = horizontalInset),
                style = ActionStyle.Text,
            )
        }
        if (onCancel != null) {
            ActionButton("取消", onCancel, Modifier.padding(end = horizontalInset), style = ActionStyle.Text)
        }
    }
}

@Composable
internal fun ActiveFileType(filter: FileTypeFilter, modifier: Modifier = Modifier, onClear: () -> Unit) {
    val colors = MiuixTheme.colorScheme
    Button(
        onClick = onClear,
        modifier = modifier,
        colors = ButtonDefaults.buttonColors(color = colors.tertiaryContainer),
        insideMargin = PaddingValues(horizontal = Space.sm, vertical = Space.xs),
        minWidth = 0.dp,
        minHeight = Control.touch,
    ) {
        Text("类型 · ${filter.label}", fontSize = FontSize.sub, color = colors.primary)
        Spacer(Modifier.width(Space.xs))
        Icon(MiuixSymbols.close1, "清除类型筛选", Modifier.size(Control.iconSm), tint = colors.primary)
    }
}
