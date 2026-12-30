package com.cloud123.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.sp
import com.cloud123.app.ui.theme.Control
import com.cloud123.app.ui.theme.FontSize
import com.cloud123.app.ui.theme.MiuixSymbols
import com.cloud123.app.ui.theme.Radius
import com.cloud123.app.ui.theme.Space
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Snackbar
import top.yukonga.miuix.kmp.basic.SnackbarData
import top.yukonga.miuix.kmp.basic.SnackbarDuration
import top.yukonga.miuix.kmp.basic.SnackbarVisuals
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** The screen owns the message lifetime. No second timer or queue is needed. */
@Composable
internal fun PageMessage(
    message: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val currentAction = rememberUpdatedState(onAction)
    val data = remember(message, actionLabel) {
        object : SnackbarData {
            override val visuals = SnackbarVisuals(
                message = message,
                actionLabel = actionLabel,
                withDismissAction = false,
                duration = SnackbarDuration.Indefinite,
            )
            override suspend fun dismiss() = Unit
            override suspend fun performAction() { currentAction.value?.invoke() }
        }
    }
    Snackbar(data = data, modifier = modifier)
}

@Composable
internal fun FormError(message: String) {
    val color = MiuixTheme.colorScheme.error
    Row(
        modifier = Modifier.fillMaxWidth()
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
            .background(color.copy(alpha = 0.12f), RoundedCornerShape(Radius.sm))
            .padding(horizontal = Space.sm, vertical = Space.xs),
        horizontalArrangement = Arrangement.spacedBy(Space.xs),
    ) {
        Icon(MiuixSymbols.error1, null, Modifier.padding(top = Space.xxxs).size(Control.iconSm), tint = color)
        Text(message, fontSize = FontSize.sub, lineHeight = 20.sp, color = color)
    }
}
