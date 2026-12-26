package com.xdown.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.xdown.app.data.*
import com.xdown.app.ui.theme.XDownTheme
import com.xdown.app.ui.theme.AppTheme

@Composable
private fun PreviewPage(tab: AppTab, dark: Boolean, home: HomeUiState = HomeUiState()) {
    val media = MediaItem("2130707866998784000", MediaType.GIF, width = 864, height = 864)
    val task = DownloadTask("1", "2130707892672020823", media.id, "NASAEarth", media = media,
        status = TaskStatus.ENCODING, progress = 68)
    XDownTheme(if (dark) AppTheme.DARK else AppTheme.LIGHT) {
        Surface(Modifier.fillMaxSize(), color = androidx.compose.material3.MaterialTheme.colorScheme.background) {
            Column {
                AppHeader(tab)
                if (tab == AppTab.HOME) {
                    HomeScreen(home, {}, {}, {}, {}, {}, {}, {}, {}, Modifier.weight(1f))
                } else {
                    DownloadsScreen(listOf(task, task.copy(id = "2", status = TaskStatus.DONE, progress = 100,
                        displayName = "NASAEarth.gif")), {}, {}, {}, {}, Modifier.weight(1f))
                }
                AppBottomBar(tab, if (tab == AppTab.DOWNLOADS) 1 else 0) {}
            }
        }
    }
}

@Preview(name = "Светлая • 360", widthDp = 360, heightDp = 800)
@Composable private fun HomePreview() = PreviewPage(AppTab.HOME, false)

@Preview(name = "Тёмная", widthDp = 360, heightDp = 800)
@Composable private fun DarkHomePreview() = PreviewPage(AppTab.HOME, true)

@Preview(name = "Ошибка • 320", widthDp = 320, heightDp = 700, fontScale = 1.4f)
@Composable private fun ErrorPreview() = PreviewPage(AppTab.HOME, true,
    HomeUiState(linkInput = "https://x.com/", error = UiError(ErrorCode.INVALID_LINK)))

@Preview(name = "GIF • Светлая", widthDp = 412, heightDp = 1080)
@Composable private fun ResultPreview() = ResultPage(false)

@Preview(name = "GIF • Тёмная", widthDp = 412, heightDp = 1080)
@Composable private fun DarkResultPreview() = ResultPage(true)

@Composable private fun ResultPage(dark: Boolean) {
    val media = MediaItem("2130707866998784000", MediaType.GIF, width = 864, height = 864)
    PreviewPage(AppTab.HOME, dark, HomeUiState(
        linkInput = "https://x.com/NASAEarth/status/2130707892672020823",
        post = ParsedPost("2130707892672020823", "NASA Earth", "NASAEarth", media = listOf(media)),
        selectedIds = setOf(media.id)))
}

@Preview(name = "Загрузки", widthDp = 360, heightDp = 800)
@Composable private fun DownloadsPreview() = PreviewPage(AppTab.DOWNLOADS, true)

@Preview(name = "Загрузки • 320", widthDp = 320, heightDp = 800, fontScale = 1.5f)
@Composable private fun NarrowPreview() = PreviewPage(AppTab.DOWNLOADS, false)
