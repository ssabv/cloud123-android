package com.cloud123.app.ui.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import com.cloud123.app.ui.theme.Control
import com.cloud123.app.ui.theme.FontSize
import com.cloud123.app.ui.theme.Space
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal enum class ActionStyle { Primary, Secondary, Text }

/** 同排主次按钮共享高度。工具栏文字操作更紧凑，大字号时允许随文字增高。 */
@Composable
internal fun ActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    style: ActionStyle = ActionStyle.Primary,
) {
    val colors = MiuixTheme.colorScheme
    val compact = style == ActionStyle.Text
    TextButton(
        text = text,
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        minHeight = if (compact) Control.touch else Control.inputHeight,
        minWidth = Control.touch,
        insideMargin = PaddingValues(horizontal = if (compact) Space.xs else Space.md, vertical = Space.xs),
        textStyle = MiuixTheme.textStyles.body2.copy(
            fontSize = if (compact) FontSize.sub else FontSize.body,
            lineHeight = if (compact) 20.sp else 22.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
        ),
        colors = when (style) {
            ActionStyle.Primary -> ButtonDefaults.textButtonColors(
                color = colors.primary,
                textColor = colors.onPrimary,
                disabledColor = lerp(colors.background, colors.primary, 0.14f),
                disabledTextColor = colors.onSurfaceVariantSummary,
            )
            ActionStyle.Secondary -> ButtonDefaults.textButtonColors()
            ActionStyle.Text -> ButtonDefaults.textButtonColors(
                color = Color.Transparent,
                textColor = colors.primary,
                disabledColor = Color.Transparent,
                disabledTextColor = colors.onSurfaceVariantActions,
            )
        },
    )
}
