package com.cloud123.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cloud123.app.ui.preview.markdownInline
import com.cloud123.app.ui.theme.Control
import com.cloud123.app.ui.theme.FontSize
import com.cloud123.app.ui.theme.Space
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal enum class PublicDisclosureDocument(val title: String, val assetName: String) {
    PRIVACY("隐私说明", "privacy_policy_zh.txt"),
    LICENSES("第三方许可", "third_party_notices_zh.txt"),
}

/** Keep legal and privacy information available without requiring network access. */
@Composable
internal fun PublicDisclosureDialog(
    document: PublicDisclosureDocument,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val body = remember(document) {
        runCatching {
            context.assets.open(document.assetName).bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrElse { "说明文件暂不可用。请查看 GitHub Release 附带的隐私及第三方许可说明。" }
    }
    OverlayDialog(
        show = true,
        title = document.title,
        onDismissRequest = onDismiss,
    ) {
        Column(
            Modifier.fillMaxWidth().heightIn(max = 560.dp),
            verticalArrangement = Arrangement.spacedBy(Space.sm),
        ) {
            SelectionContainer(
                modifier = Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()),
            ) {
                if (document == PublicDisclosureDocument.PRIVACY) {
                    PrivacyBody(body)
                } else {
                    Text(
                        text = body,
                        fontSize = FontSize.footnote,
                        lineHeight = 20.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
            HorizontalDivider(thickness = Control.hairline, color = MiuixTheme.colorScheme.dividerLine)
            TextButton(
                text = "知道了",
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.textButtonColorsPrimary(),
                insideMargin = PaddingValues(horizontal = Space.sm, vertical = Space.xs),
                minHeight = Control.touch,
            )
        }
    }
}

/** Preserve the bundled document's line order, including separate version and date lines. */
@Composable
private fun PrivacyBody(body: String) {
    val lines = remember(body) { body.lines().filter { it.isNotBlank() } }
    val colors = MiuixTheme.colorScheme
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        lines.forEach { line ->
            when {
                line.startsWith("# ") || line.startsWith("## ") -> Text(
                    text = line.substringAfter(' '),
                    modifier = Modifier.padding(top = if (line.startsWith("## ")) Space.xs else 0.dp)
                        .semantics { heading() },
                    fontSize = FontSize.body,
                    lineHeight = 24.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface,
                )
                line.startsWith("- ") -> Row(Modifier.fillMaxWidth()) {
                    Text("•", modifier = Modifier.width(Space.md), color = colors.primary, lineHeight = 20.sp)
                    Text(
                        text = markdownInline(line.removePrefix("- ")),
                        fontSize = FontSize.sub,
                        lineHeight = 20.sp,
                        color = colors.onSurface,
                    )
                }
                else -> Text(
                    text = markdownInline(line),
                    fontSize = FontSize.sub,
                    lineHeight = 20.sp,
                    color = if (line.startsWith("**")) colors.onSurfaceVariantSummary else colors.onSurface,
                )
            }
        }
    }
}
