package com.xdown.app.ui

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.LocalIndication
import androidx.compose.material.icons.outlined.Search
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.VideocamOff
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.xdown.app.data.GifTranscoder
import com.xdown.app.data.MediaItem
import com.xdown.app.data.MediaType
import com.xdown.app.data.OutputFormat
import com.xdown.app.data.ParsedPost
import com.xdown.app.data.Quality
import com.xdown.app.data.TweetParser
import com.xdown.app.data.imageExtensionFromUrl
import com.xdown.app.i18n.AppStrings
import com.xdown.app.ui.theme.CondensedDisplay
import com.xdown.app.ui.theme.EditorialMono
import com.xdown.app.ui.theme.EditorialSans
import com.xdown.app.ui.theme.MediaOverlay
import com.xdown.app.ui.theme.OnMediaOverlay
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

@Composable
fun HomeScreen(
    state: HomeUiState,
    onInputChange: (String) -> Unit,
    onPaste: (String?) -> Unit,
    onClear: () -> Unit,
    onParse: () -> Unit,
    onQuality: (Quality) -> Unit,
    onFormat: (OutputFormat) -> Unit,
    onToggleMedia: (String) -> Unit,
    onDownload: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val clipboard = LocalClipboardManager.current
    val focusManager = LocalFocusManager.current
    val post = state.post

    Column(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "input") {
                LinkInputCard(
                    linkInput = state.linkInput,
                    hasMedia = !post?.media.isNullOrEmpty(),
                    isLoading = state.isLoading,
                    onInputChange = onInputChange,
                    onPaste = { onPaste(clipboard.getText()?.text) },
                    onClear = onClear,
                    onParse = {
                        focusManager.clearFocus()
                        onParse()
                    },
                )
            }

            val error = state.error
            if (state.isLoading) {
                item(key = "loading") { ListEntry { LoadingSkeleton() } }
            } else if (error != null) {
                item(key = "error") {
                    ListEntry {
                        ErrorCard(error) {
                            focusManager.clearFocus()
                            onParse()
                        }
                    }
                }
            } else if (post != null) {
                item(key = "author") { ListEntry { AuthorCard(post) } }
                if (post.text.isNotBlank()) {
                    item(key = "text") {
                        SelectionContainer {
                            Text(
                                text = post.text,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
                item(key = "counter") { ListEntry { CounterRow(post.media.size) } }
                if (post.media.isEmpty()) {
                    item(key = "nomedia") { ListEntry { NoMediaCard() } }
                } else {
                    if (post.media.any { it.type != MediaType.IMAGE }) {
                        item(key = "controls") {
                            ListEntry { ControlsCard(state, onQuality, onFormat) }
                        }
                    }
                    itemsIndexed(post.media, key = { _, media -> media.id }) { index, media ->
                        ListEntry {
                            MediaCard(
                                media = media,
                                index = index,
                                selected = media.id in state.selectedIds,
                                quality = state.quality,
                                format = state.format,
                                onToggle = { onToggleMedia(media.id) },
                            )
                        }
                    }
                }
            } else {
                item(key = "how") { ListEntry { HowItWorksCard() } }
                item(key = "shareTip") { ListEntry { ShareTipCard() } }
            }
        }

        if (!state.isLoading && state.error == null && post != null && post.media.isNotEmpty()) {
            DownloadBar(
                selected = state.selectedIds.size,
                total = post.media.size,
                quality = state.quality,
                format = state.format,
                showOptions = post.media.any { it.type != MediaType.IMAGE },
                onDownload = onDownload,
            )
        }
    }
}

@Composable
private fun LinkInputCard(
    linkInput: String,
    hasMedia: Boolean,
    isLoading: Boolean,
    onInputChange: (String) -> Unit,
    onPaste: () -> Unit,
    onClear: () -> Unit,
    onParse: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    var focused by remember { mutableStateOf(false) }
    OutlineCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(
                text = AppStrings.linkLabel,
                style = MaterialTheme.typography.titleSmall,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(start = 2.dp, bottom = 8.dp),
            )
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = colors.surfaceContainerLow,
                border = BorderStroke(if (focused) 2.dp else 1.dp, if (focused) colors.primary else colors.outline),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .padding(start = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Link,
                        contentDescription = null,
                        tint = if (focused) colors.primary else colors.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (linkInput.isEmpty()) {
                            Text(
                                text = AppStrings.linkPlaceholder,
                                style = MaterialTheme.typography.bodyMedium,
                                fontFamily = EditorialMono,
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        BasicTextField(
                            value = linkInput,
                            onValueChange = onInputChange,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .semantics { contentDescription = AppStrings.linkLabel }
                                .onFocusChanged { focused = it.isFocused },
                            decorationBox = { field -> Box(contentAlignment = Alignment.CenterStart) { field() } },
                            singleLine = !hasMedia,
                            maxLines = if (hasMedia) 4 else 1,
                            textStyle = TextStyle(
                                fontFamily = MaterialTheme.typography.bodyMedium.fontFamily,
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                                color = colors.onSurface,
                            ),
                            cursorBrush = SolidColor(colors.primary),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Uri,
                                imeAction = ImeAction.Go,
                            ),
                            keyboardActions = KeyboardActions(onGo = { onParse() }),
                        )
                    }
                    if (linkInput.isNotEmpty()) {
                        IconButton(onClick = onClear) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = AppStrings.clearDescription,
                                tint = colors.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    IconButton(onClick = onPaste) {
                        Icon(
                            imageVector = Icons.Outlined.ContentPaste,
                            contentDescription = AppStrings.pasteDescription,
                            tint = colors.onSurface,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            val press = remember { MutableInteractionSource() }
            Button(
                interactionSource = press,
                onClick = onParse,
                enabled = !isLoading,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp).pressScale(press),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (hasMedia) colors.secondaryContainer else colors.primary,
                    contentColor = if (hasMedia) colors.onSecondaryContainer else colors.onPrimary,
                ),
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = colors.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(AppStrings.parsingButton, style = MaterialTheme.typography.labelLarge)
                } else {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null,
                        modifier = Modifier.size(19.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(AppStrings.parseButton, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun AuthorCard(post: ParsedPost) {
    val colors = MaterialTheme.colorScheme
    OutlineCard(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(colors.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = post.authorName.take(1).uppercase(),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onSurfaceVariant,
                )
                if (!post.authorAvatarUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = post.authorAvatarUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape),
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = post.authorName.ifBlank { AppStrings.unknownAuthor },
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(1.dp))
                if (post.authorHandle.isNotBlank()) Text(
                    text = "@${post.authorHandle}",
                    fontFamily = EditorialMono,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .border(1.dp, colors.outlineVariant, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "X",
                    fontFamily = CondensedDisplay,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = colors.onSurface,
                )
            }
        }
    }
}

@Composable
private fun CounterRow(count: Int) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = AppStrings.attachmentsTitle,
            style = MaterialTheme.typography.titleLarge,
            color = colors.onBackground,
        )
        Spacer(Modifier.width(8.dp))
        Surface(
            color = if (count > 0) colors.primary else colors.surfaceVariant,
            shape = RoundedCornerShape(8.dp),
        ) {
            Text(
                text = count.toString(),
                fontFamily = CondensedDisplay,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                lineHeight = 17.sp,
                color = if (count > 0) colors.onPrimary else colors.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
        Spacer(Modifier.width(6.dp))
        Text(
            text = AppStrings.attachmentsUnit,
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
        )
    }
}

@Composable
private fun ControlsCard(
    state: HomeUiState,
    onQuality: (Quality) -> Unit,
    onFormat: (OutputFormat) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    OutlineCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            SegmentedChips(
                label = AppStrings.qualityLabel,
                options = listOf(
                    Quality.BEST to AppStrings.qualityBest,
                    Quality.P720 to AppStrings.quality720,
                    Quality.P480 to AppStrings.quality480,
                ),
                selected = state.quality,
                onSelect = onQuality,
            )
            Spacer(Modifier.height(12.dp))
            SegmentedChips(
                label = AppStrings.formatLabel,
                options = listOf(
                    OutputFormat.ORIGINAL to AppStrings.formatOriginal,
                    OutputFormat.GIF to AppStrings.formatGif,
                ),
                selected = state.format,
                onSelect = onFormat,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (state.format == OutputFormat.GIF) AppStrings.formatHintGif else AppStrings.formatHintOriginal,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 2.dp),
            )
        }
    }
}

@Composable
private fun MediaCard(
    media: MediaItem,
    index: Int,
    selected: Boolean,
    quality: Quality,
    format: OutputFormat,
    onToggle: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val isImage = media.type == MediaType.IMAGE
    val variant = remember(media, quality) {
        if (isImage) media.variants.firstOrNull() else TweetParser.selectVariant(media, quality)
    }
    val press = remember { MutableInteractionSource() }
    val isGifOutput = !isImage && (format == OutputFormat.GIF || media.type == MediaType.GIF)
    val meta = when {
        isImage -> listOfNotNull(
            imageExtensionFromUrl(variant?.url ?: media.previewUrl).uppercase(),
            variant?.resolutionLabel ?: media.resolutionLabel,
        ).joinToString(" · ")
        isGifOutput -> AppStrings.metaToGif(media.durationMs?.let { GifTranscoder.chooseFps(it) })
        else -> listOfNotNull("MP4", variant?.bitrate?.let(AppStrings::bitrateLabel), variant?.resolutionLabel ?: media.resolutionLabel)
            .joinToString(" · ")
    }
    val previewRatio = if (isImage && media.width > 0 && media.height > 0) {
        (media.width.toFloat() / media.height).coerceIn(0.75f, 1.91f)
    } else {
        16f / 9f
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(press)
            .clip(MaterialTheme.shapes.large)
            .toggleable(value = selected, interactionSource = press, indication = LocalIndication.current,
                role = Role.Checkbox, onValueChange = { onToggle() }),
        shape = RoundedCornerShape(20.dp),
        color = colors.surface,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) colors.primary else colors.outlineVariant,
        ),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(previewRatio),
            ) {
                MediaThumbnail(
                    url = media.previewUrl,
                    modifier = Modifier.fillMaxSize(),
                    iconSize = 34.dp,
                    isImage = isImage,
                )
                OverlayBadge(
                    text = when (media.type) {
                        MediaType.GIF -> "GIF"
                        MediaType.IMAGE -> AppStrings.photoLabel
                        MediaType.VIDEO -> AppStrings.videoLabel
                    },
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp),
                    fontFamily = EditorialSans,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12,
                )
                // Индикатор выбора
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(if (selected) colors.primary else MediaOverlay)
                        .border(
                            width = if (selected) 0.dp else 1.5.dp,
                            color = if (selected) Color.Transparent else OnMediaOverlay,
                            shape = CircleShape,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (selected) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = colors.onPrimary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                media.durationLabel()?.let { duration ->
                    OverlayBadge(
                        text = duration,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(10.dp),
                    )
                }
                (variant?.resolutionLabel ?: media.resolutionLabel)?.let { resolution ->
                    OverlayBadge(
                        text = resolution,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(10.dp),
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = AppStrings.attachmentN(index + 1),
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.onSurface,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(8.dp))
            if (LocalDensity.current.fontScale <= 1.3f) Text(
                text = if (selected) AppStrings.selectedLabel else AppStrings.notSelectedLabel,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (selected) colors.primary else colors.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun NoMediaCard() {
    val colors = MaterialTheme.colorScheme
    OutlineCard(Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .border(1.dp, colors.outlineVariant, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.VideocamOff,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(26.dp),
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = AppStrings.noMediaTitle,
                style = MaterialTheme.typography.titleMedium,
                color = colors.onSurface,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = AppStrings.noMediaDesc,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun ErrorCard(error: UiError, onRetry: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = colors.surface,
        border = BorderStroke(1.5.dp, colors.error),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Icon(
                    imageVector = Icons.Outlined.ErrorOutline,
                    contentDescription = null,
                    tint = colors.error,
                    modifier = Modifier.size(24.dp),
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = AppStrings.errorCardTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.onSurface,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = AppStrings.error(error.code, error.arg),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            OutlinedButton(
                onClick = onRetry,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, colors.error),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.error),
                contentPadding = PaddingValues(horizontal = 16.dp),
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(AppStrings.retry, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun LoadingSkeleton() {
    val colors = MaterialTheme.colorScheme
    val alpha = 0.85f
    val base = colors.surfaceVariant
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlineCard(Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(base.copy(alpha = alpha)),
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.55f)
                            .height(14.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(base.copy(alpha = alpha)),
                    )
                    Spacer(Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.35f)
                            .height(11.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(base.copy(alpha = alpha)),
                    )
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = AppStrings.parsingStatus,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun StepRow(number: String, title: String, description: String) {
    val colors = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.Top) {
        Text(
            text = number,
            fontFamily = CondensedDisplay,
            fontWeight = FontWeight.Bold,
            fontSize = 26.sp,
            lineHeight = 28.sp,
            color = colors.primary,
            modifier = Modifier.width(42.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = colors.onSurface,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun HowItWorksCard() {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(AppStrings.howTitle, style = MaterialTheme.typography.titleLarge, color = colors.onSurface)
        StepRow("01", AppStrings.step1Title, AppStrings.step1Desc)
        StepRow("02", AppStrings.step2Title, AppStrings.step2Desc)
        StepRow("03", AppStrings.step3Title, AppStrings.step3Desc)
    }
}

@Composable
private fun ShareTipCard() {
    val colors = MaterialTheme.colorScheme
    OutlineCard(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.secondaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Share,
                    contentDescription = null,
                    tint = colors.onSecondaryContainer,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = AppStrings.shareTipTitle,
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.onSurface,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = AppStrings.shareTipDesc,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun DownloadBar(
    selected: Int,
    total: Int,
    quality: Quality,
    format: OutputFormat,
    showOptions: Boolean,
    onDownload: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.background),
    ) {
        HorizontalDivider(color = colors.outlineVariant)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = AppStrings.selectedOf(selected, total),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
                val qualityLabel = when (quality) {
                    Quality.BEST -> AppStrings.qualityBest
                    Quality.P720 -> AppStrings.quality720
                    Quality.P480 -> AppStrings.quality480
                }
                val formatLabel = if (format == OutputFormat.ORIGINAL) AppStrings.formatOriginal else AppStrings.formatGif
                if (showOptions && LocalDensity.current.fontScale <= 1.25f) Text(
                    text = "$formatLabel / $qualityLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(8.dp))
            val press = remember { MutableInteractionSource() }
            Button(
                interactionSource = press,
                onClick = onDownload,
                enabled = selected > 0,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp).pressScale(press),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.primary,
                    contentColor = colors.onPrimary,
                    disabledContainerColor = colors.surfaceVariant,
                    disabledContentColor = colors.onSurfaceVariant,
                ),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = AppStrings.downloadButton(selected),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}
