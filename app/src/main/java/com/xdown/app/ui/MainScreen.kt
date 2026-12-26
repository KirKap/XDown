package com.xdown.app.ui

import android.Manifest
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import com.xdown.app.ui.theme.AppTheme
import com.xdown.app.ui.theme.LocalAppTheme
import com.xdown.app.ui.theme.ThemeManager
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xdown.app.data.DownloadTask
import com.xdown.app.i18n.AppStrings

@Composable
fun MainScreen(viewModel: MainViewModel) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    // Запрос POST_NOTIFICATIONS на Android 13+ при первом запуске (один раз).
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { /* отказ не мешает загрузкам */ }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val prefs = context.getSharedPreferences("xdown_prefs", Context.MODE_PRIVATE)
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted && !prefs.getBoolean("notif_asked", false)) {
                prefs.edit().putBoolean("notif_asked", true).apply()
                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    LaunchedEffect(ui.messageNonce) {
        val message = ui.message
        if (message != null) {
            snackbarHostState.showSnackbar(AppStrings.message(message))
            viewModel.messageShown(ui.messageNonce)
        }
    }

    fun openTask(task: DownloadTask) {
        val uri = task.contentUri?.let(Uri::parse) ?: return
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, task.mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching { context.startActivity(intent) }
            .onFailure { Toast.makeText(context, AppStrings.fileOpenError, Toast.LENGTH_SHORT).show() }
    }

    fun shareTask(task: DownloadTask) {
        val uri = task.contentUri?.let(Uri::parse) ?: return
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = task.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newUri(context.contentResolver, task.displayName ?: task.plannedFileName, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching { context.startActivity(Intent.createChooser(intent, AppStrings.shareChooserTitle)) }
            .onFailure { Toast.makeText(context, AppStrings.fileShareError, Toast.LENGTH_SHORT).show() }
    }

    val activeCount = ui.tasks.count { it.isActive }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    shape = RoundedCornerShape(14.dp),
                    containerColor = MaterialTheme.colorScheme.inverseSurface,
                    contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                )
            }
        },
        bottomBar = {
            AppBottomBar(
                selected = ui.tab,
                activeCount = activeCount,
                onSelect = viewModel::selectTab,
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .wrapContentWidth(Alignment.CenterHorizontally)
                .widthIn(max = 720.dp)
                .fillMaxSize(),
        ) {
            AppHeader(tab = ui.tab)

            val pages = rememberSaveableStateHolder()
            AnimatedContent(
                targetState = ui.tab,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                transitionSpec = {
                    fadeIn(tween(150)) togetherWith fadeOut(tween(90))
                },
                label = "page",
            ) { tab ->
                pages.SaveableStateProvider(tab.name) {
                    when (tab) {
                        AppTab.HOME -> HomeScreen(
                            state = ui.home,
                            onInputChange = viewModel::onLinkInputChange,
                            onPaste = viewModel::pasteFromClipboard,
                            onClear = viewModel::clearInput,
                            onParse = viewModel::parse,
                            onQuality = viewModel::setQuality,
                            onFormat = viewModel::setFormat,
                            onToggleMedia = viewModel::toggleMedia,
                            onDownload = viewModel::startDownload,
                            modifier = Modifier.fillMaxSize(),
                        )
                        AppTab.DOWNLOADS -> DownloadsScreen(
                            tasks = ui.tasks,
                            onRetry = viewModel::retryTask,
                            onRemove = viewModel::removeTask,
                            onOpen = ::openTask,
                            onShare = ::shareTask,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun AppHeader(tab: AppTab) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 12.dp, top = 10.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val compact = LocalDensity.current.fontScale > 1.3f
        Column(Modifier.weight(1f)) {
            Text(
                text = if (tab == AppTab.HOME) "XDown" else AppStrings.tabDownloads,
                style = if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineLarge,
                color = colors.onBackground,
                modifier = Modifier.semantics { heading() },
            )
            if (!compact) {
                Text(
                    text = if (tab == AppTab.HOME) AppStrings.homeSubtitle else AppStrings.downloadsSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }
        ThemeButton()
    }
}

@Composable
private fun ThemeButton() {
    val dark = LocalAppTheme.current == AppTheme.DARK
    val description = if (dark) AppStrings.switchToLight else AppStrings.switchToDark
    val target = if (dark) 1f else 0f
    val progress = if (android.animation.ValueAnimator.areAnimatorsEnabled()) {
        animateFloatAsState(target, spring(dampingRatio = 1f, stiffness = 850f), label = "themeIcon")
    } else null
    IconButton(
        onClick = ThemeManager::toggle,
        modifier = Modifier.size(48.dp).semantics { contentDescription = description },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.LightMode, null, Modifier.size(24.dp).graphicsLayer {
                alpha = progress?.value ?: target
                rotationZ = (alpha - 1f) * 35f
                scaleX = .8f + .2f * alpha
                scaleY = scaleX
            }, tint = MaterialTheme.colorScheme.onSurface)
            Icon(Icons.Outlined.DarkMode, null, Modifier.size(24.dp).graphicsLayer {
                alpha = 1f - (progress?.value ?: target)
                rotationZ = (1f - alpha) * 35f
                scaleX = .8f + .2f * alpha
                scaleY = scaleX
            }, tint = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
internal fun AppBottomBar(
    selected: AppTab,
    activeCount: Int,
    onSelect: (AppTab) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val itemColors = NavigationBarItemDefaults.colors(
        selectedIconColor = colors.onPrimaryContainer,
        selectedTextColor = colors.onSurface,
        indicatorColor = colors.primaryContainer,
        unselectedIconColor = colors.onSurfaceVariant,
        unselectedTextColor = colors.onSurfaceVariant,
    )
    Column {
        HorizontalDivider(color = colors.outlineVariant)
        NavigationBar(
            containerColor = colors.surface,
            tonalElevation = 0.dp,
        ) {
            NavigationBarItem(
                selected = selected == AppTab.HOME,
                onClick = { onSelect(AppTab.HOME) },
                icon = {
                    Icon(
                        imageVector = if (selected == AppTab.HOME) Icons.Filled.Download else Icons.Outlined.Download,
                        contentDescription = null,
                    )
                },
                label = { Text(AppStrings.tabHome) },
                colors = itemColors,
            )
            NavigationBarItem(
                selected = selected == AppTab.DOWNLOADS,
                onClick = { onSelect(AppTab.DOWNLOADS) },
                icon = {
                    BadgedBox(
                        badge = {
                            if (activeCount > 0) {
                                Badge(
                                    containerColor = colors.secondary,
                                    contentColor = colors.onSecondary,
                                ) {
                                    Text(if (activeCount > 99) "99+" else activeCount.toString())
                                }
                            }
                        },
                    ) {
                        Icon(
                            imageVector = if (selected == AppTab.DOWNLOADS) Icons.Filled.VideoLibrary else Icons.Outlined.VideoLibrary,
                            contentDescription = null,
                        )
                    }
                },
                label = { Text(AppStrings.tabDownloads) },
                colors = itemColors,
            )
        }
    }
}
