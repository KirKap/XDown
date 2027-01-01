package com.xdown.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import android.animation.ValueAnimator
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.xdown.app.ui.theme.EditorialMono
import com.xdown.app.ui.theme.MediaOverlay
import com.xdown.app.ui.theme.OnMediaOverlay

@Composable
fun OutlineCard(
    modifier: Modifier = Modifier,
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant,
    borderWidth: Dp = 1.dp,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(borderWidth, borderColor),
        content = content,
    )
}

/** Сегментные чипы: подпись сверху и ряд вариантов в общей контурной рамке. */
@Composable
fun <T> SegmentedChips(
    label: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            color = colors.onSurfaceVariant,
            modifier = Modifier.padding(start = 2.dp, bottom = 6.dp),
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = Color.Transparent,
            border = BorderStroke(1.dp, colors.outlineVariant),
        ) {
            Row(
                modifier = Modifier.padding(4.dp).selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                options.forEach { (value, text) ->
                    val isSelected = value == selected
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(if (isSelected) colors.primaryContainer else Color.Transparent)
                            .selectable(isSelected, role = Role.RadioButton) { onSelect(value) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = text,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (isSelected) colors.onPrimaryContainer else colors.onSurface,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

/** Тёмная подложка с превью (Coil) и иконкой-заглушкой. */
@Composable
fun MediaThumbnail(
    url: String,
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = RoundedCornerShape(0.dp),
    iconSize: Dp = 28.dp,
    isImage: Boolean = false,
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (isImage) Icons.Outlined.Image else Icons.Outlined.Movie,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.outline,
            modifier = Modifier.size(iconSize),
        )
        if (url.isNotBlank()) {
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** Плашка поверх превью (бейдж формата, длительность, разрешение). */
@Composable
fun OverlayBadge(
    text: String,
    modifier: Modifier = Modifier,
    background: Color = MediaOverlay,
    contentColor: Color = OnMediaOverlay,
    fontFamily: FontFamily = EditorialMono,
    fontWeight: FontWeight = FontWeight.Medium,
    fontSize: Int = 11,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = background,
        contentColor = contentColor,
    ) {
        Text(
            text = text,
            fontFamily = fontFamily,
            fontWeight = fontWeight,
            fontSize = fontSize.sp,
            lineHeight = (fontSize + 3).sp,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
        )
    }
}

@Composable
fun Modifier.pressScale(source: MutableInteractionSource): Modifier {
    if (!ValueAnimator.areAnimatorsEnabled()) return this
    val pressed = source.collectIsPressedAsState()
    val scale = animateFloatAsState(
        if (pressed.value) .97f else 1f,
        spring(dampingRatio = 1f, stiffness = 1250f), label = "press",
    )
    return graphicsLayer { scaleX = scale.value; scaleY = scale.value }
}

@Composable
fun LazyItemScope.ListEntry(content: @Composable () -> Unit) {
    val transition = if (ValueAnimator.areAnimatorsEnabled()) Modifier.animateItem(
        fadeInSpec = tween(160),
        placementSpec = spring(dampingRatio = 1f, stiffness = 850f),
        fadeOutSpec = tween(100),
    ) else Modifier
    Box(transition) { content() }
}
