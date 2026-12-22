package com.cloud123.app.ui.organize

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.unit.dp
import com.cloud123.app.ui.theme.Control
import com.cloud123.app.ui.theme.Radius
import com.cloud123.app.ui.theme.Space
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 整理规则页统一的底部保存栏：悬浮圆角卡片 + 导航栏 Insets。
 * [framed] 为 false 时用于只有单个主按钮的页面（如清理规则），保持原有平铺样式。
 */
@Composable
internal fun BoxScope.OrganizeRuleBottomBar(
    onSave: () -> Unit,
    saveLabel: String = "保存",
    saveEnabled: Boolean = true,
    primarySave: Boolean = false,
    framed: Boolean = true,
    leading: (@Composable () -> Unit)? = null,
) {
    Box(
        modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = Space.sm),
    ) {
        if (framed) {
            Row(
                modifier = Modifier.fillMaxWidth()
                    .shadow(10.dp, RoundedCornerShape(Radius.lg))
                    .clip(RoundedCornerShape(Radius.lg))
                    .background(MiuixTheme.colorScheme.surface.copy(alpha = 0.94f))
                    .border(Control.hairline, MiuixTheme.colorScheme.dividerLine, RoundedCornerShape(Radius.lg))
                    .padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                leading?.invoke()
                SaveButton(onSave, saveLabel, saveEnabled, primarySave)
            }
        } else {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                SaveButton(onSave, saveLabel, saveEnabled, primarySave)
            }
        }
    }
}

@Composable
private fun RowScope.SaveButton(
    onSave: () -> Unit,
    saveLabel: String,
    saveEnabled: Boolean,
    primarySave: Boolean,
) {
    if (primarySave) {
        Button(
            onClick = onSave,
            modifier = Modifier.weight(1f).height(Control.buttonHeight),
            enabled = saveEnabled,
            colors = ButtonDefaults.buttonColorsPrimary(),
            insideMargin = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        ) { Text(saveLabel, color = MiuixTheme.colorScheme.onPrimary) }
    } else {
        TextButton(
            text = saveLabel,
            onClick = onSave,
            modifier = Modifier.weight(1f).height(Control.buttonHeight),
            enabled = saveEnabled,
            colors = ButtonDefaults.textButtonColorsPrimary(),
            insideMargin = PaddingValues(horizontal = 8.dp),
            minWidth = 0.dp,
        )
    }
}