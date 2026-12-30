package com.cloud123.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import com.cloud123.app.ui.theme.Control
import com.cloud123.app.ui.theme.Radius
import com.cloud123.app.ui.theme.Space
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val placeholderFade = tween<Float>(300, easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f))

/** One accessible loading state. Only the layer opacity changes while the list fades in. */
@Composable
internal fun Modifier.loadingCollection(label: String): Modifier {
    val opacity = remember { Animatable(0f) }
    LaunchedEffect(opacity) { opacity.animateTo(1f, placeholderFade) }
    return graphicsLayer { alpha = opacity.value }.clearAndSetSemantics {
        contentDescription = label
        progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
    }
}

@Composable
internal fun FileListPlaceholder(modifier: Modifier = Modifier, label: String = "正在加载文件") {
    LazyColumn(
        modifier = modifier.fillMaxSize().loadingCollection(label),
        userScrollEnabled = false,
    ) {
        items(16) { index ->
            Row(
                Modifier.fillMaxWidth().height(Control.listRowHeight).padding(horizontal = Space.md),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.sm),
            ) {
                Spacer(Modifier.size(Control.listFileIcon).background(
                    MiuixTheme.colorScheme.secondaryContainer, RoundedCornerShape(Radius.sm),
                ))
                PlaceholderLines(if (index % 2 == 0) 2f / 3f else 1f / 2f)
            }
        }
    }
}

@Composable
internal fun CoverPlaceholder(aspectRatio: Float) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        Spacer(Modifier.fillMaxWidth().aspectRatio(aspectRatio).background(
            MiuixTheme.colorScheme.secondaryContainer, RoundedCornerShape(Control.tileCoverRadius),
        ))
        PlaceholderLines(3f / 4f)
    }
}

@Composable
private fun PlaceholderLines(titleWidth: Float) {
    val fill = MiuixTheme.colorScheme.secondaryContainer
    val shape = RoundedCornerShape(Radius.xs)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        Spacer(Modifier.fillMaxWidth(titleWidth).height(Space.sm).background(fill, shape))
        Spacer(Modifier.fillMaxWidth(1f / 3f).height(Space.xs).background(fill, shape))
    }
}
