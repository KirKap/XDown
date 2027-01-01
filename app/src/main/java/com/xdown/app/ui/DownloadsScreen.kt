package com.xdown.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xdown.app.data.DownloadTask
import com.xdown.app.data.MediaStoreSaver
import com.xdown.app.data.TaskStatus
import com.xdown.app.data.errorCodeOf
import com.xdown.app.i18n.AppStrings
import com.xdown.app.ui.theme.EditorialMono
import com.xdown.app.ui.theme.EditorialSans
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll

@Composable
fun DownloadsScreen(
    tasks: List<DownloadTask>,
    onRetry: (String) -> Unit,
    onRemove: (String) -> Unit,
    onOpen: (DownloadTask) -> Unit,
    onShare: (DownloadTask) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (tasks.isEmpty()) {
        EmptyDownloads(modifier)
        return
    }
    val listState = rememberLazyListState()
    val firstId = tasks.first().id
    var previousFirstId by rememberSaveable { mutableStateOf(firstId) }
    LaunchedEffect(firstId) {
        // При удалении первой карточки сохраняем позицию в истории.
        if (firstId != previousFirstId && tasks.any { it.id == previousFirstId }) {
            listState.scrollToItem(0)
        }
        previousFirstId = firstId
    }
    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(tasks, key = { it.id }) { task ->
            ListEntry {
                TaskCard(
                    task = task,
                    onRetry = { onRetry(task.id) },
                    onRemove = { onRemove(task.id) },
                    onOpen = { onOpen(task) },
                    onShare = { onShare(task) },
                )
            }
        }
    }
}

@Composable
private fun EmptyDownloads(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 32.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(76.dp)
                .clip(CircleShape)
                .border(1.dp, colors.outlineVariant, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.Inbox,
                contentDescription = null,
                tint = colors.secondary,
                modifier = Modifier.size(34.dp),
            )
        }
        Spacer(Modifier.height(18.dp))
        Text(
            text = AppStrings.downloadsEmptyTitle,
            style = MaterialTheme.typography.headlineSmall,
            color = colors.onBackground,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = AppStrings.downloadsEmptyDesc,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(14.dp))
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = Color.Transparent,
            border = BorderStroke(1.dp, colors.outlineVariant),
        ) {
            Text(
                text = AppStrings.downloadsEmptyMeta,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = EditorialMono,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TaskCard(
    task: DownloadTask,
    onRetry: () -> Unit,
    onRemove: () -> Unit,
    onOpen: () -> Unit,
    onShare: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    var menuOpen by remember { mutableStateOf(false) }
    val fileName = task.displayName ?: task.plannedFileName
    val isGif = task.outputIsGif

    val statusColor = when (task.status) {
        TaskStatus.QUEUED -> colors.onSurfaceVariant
        TaskStatus.DOWNLOADING -> colors.onSurface
        TaskStatus.ENCODING -> colors.secondary
        TaskStatus.DONE -> colors.secondary
        TaskStatus.FAILED -> colors.error
    }
    val statusText = when (task.status) {
        TaskStatus.QUEUED -> AppStrings.statusQueued
        TaskStatus.DOWNLOADING -> if (task.progress <= 0) AppStrings.statusDownloading else AppStrings.statusDownloadingPct(task.progress)
        TaskStatus.ENCODING -> AppStrings.statusEncodingPct(task.progress)
        TaskStatus.DONE -> AppStrings.statusDone
        TaskStatus.FAILED -> AppStrings.statusFailed
    }
    val barColor = when (task.status) {
        TaskStatus.DONE -> colors.secondary
        TaskStatus.FAILED -> colors.error
        else -> colors.primary
    }
    val showBar = task.isActive

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = colors.surface,
        border = BorderStroke(
            width = if (task.isActive) 1.5.dp else 1.dp,
            color = if (task.isActive) colors.primary.copy(alpha = 0.7f) else colors.outlineVariant,
        ),
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Box(
                    modifier = Modifier
                        .width(80.dp)
                        .height(60.dp),
                ) {
                    MediaThumbnail(
                        url = task.previewUrl,
                        modifier = Modifier.fillMaxSize(),
                        shape = RoundedCornerShape(12.dp),
                        iconSize = 22.dp,
                        isImage = task.outputIsImage,
                    )
                    OverlayBadge(
                        text = when {
                            task.outputIsImage -> task.extension.uppercase()
                            isGif -> "GIF"
                            else -> "MP4"
                        },
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(4.dp),
                        fontFamily = EditorialSans,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = fileName,
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (!task.isActive) {
                            Box {
                                IconButton(
                                    onClick = { menuOpen = true },
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.MoreVert,
                                        contentDescription = AppStrings.removeFromHistory,
                                        tint = colors.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                DropdownMenu(
                                    expanded = menuOpen,
                                    onDismissRequest = { menuOpen = false },
                                ) {
                                    DropdownMenuItem(
                                        text = { Text(AppStrings.removeFromHistory, style = MaterialTheme.typography.bodyMedium) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Outlined.DeleteOutline,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        },
                                        onClick = {
                                            menuOpen = false
                                            onRemove()
                                        },
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(text = statusText, style = MaterialTheme.typography.labelMedium, color = statusColor)
                }
            }
            if (task.status == TaskStatus.FAILED) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = AppStrings.error(errorCodeOf(task.errorCode), task.errorArg),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.error,
                )
            }
            if (task.status == TaskStatus.DONE) {
                Spacer(Modifier.height(8.dp))
                val folder = MediaStoreSaver.collectionLabel(isVideo = !isGif && !task.outputIsImage)
                Text(
                    text = AppStrings.fileMeta(folder, AppStrings.formatSize(task.sizeBytes)),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
            if (showBar) {
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { task.progress.coerceIn(0, 100) / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(CircleShape),
                    color = barColor,
                    trackColor = colors.outlineVariant.copy(alpha = 0.7f),
                )
            }

            if (task.status == TaskStatus.DONE) {
                Spacer(Modifier.height(10.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onOpen,
                        modifier = Modifier.heightIn(min = 48.dp),
                        shape = RoundedCornerShape(11.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.secondaryContainer,
                            contentColor = colors.onSecondaryContainer,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(AppStrings.open, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedButton(
                        onClick = onShare,
                        modifier = Modifier.heightIn(min = 48.dp),
                        shape = RoundedCornerShape(11.dp),
                        border = BorderStroke(1.dp, colors.outline),
                        contentPadding = PaddingValues(horizontal = 14.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Share,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(AppStrings.share, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            if (task.status == TaskStatus.FAILED) {
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onRetry,
                    modifier = Modifier.heightIn(min = 48.dp),
                    shape = RoundedCornerShape(11.dp),
                    border = BorderStroke(1.dp, colors.primary),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.primary),
                    contentPadding = PaddingValues(horizontal = 14.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(AppStrings.retry, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
