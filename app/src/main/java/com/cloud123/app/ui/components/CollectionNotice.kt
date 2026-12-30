package com.cloud123.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cloud123.app.ui.theme.FontSize
import com.cloud123.app.ui.theme.MiuixSymbols
import com.cloud123.app.ui.theme.Radius
import com.cloud123.app.ui.theme.Space
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** Full pages can scroll past a long message or the keyboard. Lazy items use their parent's scroll. */
@Composable
internal fun Modifier.noticeViewport(): Modifier = fillMaxSize().verticalScroll(rememberScrollState())

@Composable
internal fun CollectionNotice(
    icon: ImageVector,
    title: String,
    modifier: Modifier,
    description: String = "",
    action: (@Composable () -> Unit)? = null,
) {
    val colors = MiuixTheme.colorScheme
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = Space.xl, vertical = Space.md),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.primary,
            modifier = Modifier.background(colors.tertiaryContainer, RoundedCornerShape(Radius.md))
                .padding(Space.md).size(Space.xxl),
        )
        Spacer(Modifier.height(Space.md))
        Text(
            title, modifier = Modifier.semantics { heading() },
            fontSize = FontSize.body, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold,
            color = colors.onSurface, textAlign = TextAlign.Center,
        )
        if (description.isNotBlank()) {
            Spacer(Modifier.height(Space.xs))
            Text(
                description, modifier = Modifier.widthIn(max = 360.dp),
                fontSize = FontSize.sub, lineHeight = 20.sp,
                color = colors.onSurfaceVariantSummary, textAlign = TextAlign.Center,
            )
        }
        if (action != null) {
            Spacer(Modifier.height(Space.md))
            action()
        }
    }
}

@Composable
internal fun NoticeAction(text: String, onClick: () -> Unit) {
    ActionButton(text, onClick, Modifier.widthIn(min = 112.dp))
}

@Composable
internal fun CollectionError(title: String, message: String, modifier: Modifier, onRetry: () -> Unit) {
    CollectionNotice(
        icon = MiuixSymbols.error1,
        title = title,
        modifier = modifier,
        description = message.takeUnless { it.trim() == title }.orEmpty(),
    ) {
        NoticeAction("重试", onRetry)
    }
}
