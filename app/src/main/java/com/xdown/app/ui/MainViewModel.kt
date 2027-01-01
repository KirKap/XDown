package com.xdown.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.xdown.app.data.DownloadRepository
import com.xdown.app.data.DownloadTask
import com.xdown.app.data.ErrorCode
import com.xdown.app.data.OutputFormat
import com.xdown.app.data.ParsedPost
import com.xdown.app.data.Quality
import com.xdown.app.data.XApiClient
import com.xdown.app.data.XDownException
import com.xdown.app.data.buildTasks
import com.xdown.app.i18n.UiMessage
import com.xdown.app.service.DownloadService
import com.xdown.app.util.TweetLink
import com.xdown.app.util.UrlParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class AppTab { HOME, DOWNLOADS }

/** Состояние экрана хранит код ошибки и её параметр. */
data class UiError(val code: ErrorCode, val arg: String? = null)

data class HomeUiState(
    val linkInput: String = "",
    val isLoading: Boolean = false,
    val post: ParsedPost? = null,
    val error: UiError? = null,
    val quality: Quality = Quality.BEST,
    val format: OutputFormat = OutputFormat.ORIGINAL,
    val selectedIds: Set<String> = emptySet(),
)

data class UiState(
    val tab: AppTab = AppTab.HOME,
    val home: HomeUiState = HomeUiState(),
    val tasks: List<DownloadTask> = emptyList(),
    val message: UiMessage? = null,
    val messageNonce: Int = 0,
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val api = XApiClient()
    private val repository = DownloadRepository.get(application)

    private val _ui = MutableStateFlow(UiState())
    val ui: StateFlow<UiState> = _ui.asStateFlow()

    private var parseJob: Job? = null

    init {
        viewModelScope.launch {
            repository.tasks.collect { tasks ->
                _ui.update { it.copy(tasks = tasks) }
            }
        }
    }

    // ------------------------------------------------------------------ Ввод

    fun onLinkInputChange(value: String) {
        if (value == _ui.value.home.linkInput) return
        parseJob?.cancel()
        _ui.update { state ->
            state.copy(home = HomeUiState(linkInput = value, quality = state.home.quality, format = state.home.format))
        }
    }

    fun pasteFromClipboard(clipText: String?) {
        val raw = clipText?.trim().orEmpty()
        if (raw.isEmpty()) {
            showMessage(UiMessage.CLIPBOARD_EMPTY)
            return
        }
        val pasted = UrlParser.parseTweetLink(raw)?.canonicalUrl
            ?: UrlParser.extractUrl(raw)
            ?: raw
        onLinkInputChange(pasted)
    }

    fun clearInput() {
        onLinkInputChange("")
    }

    fun selectTab(tab: AppTab) {
        _ui.update { it.copy(tab = tab) }
    }

    fun messageShown(nonce: Int) {
        _ui.update { if (it.messageNonce == nonce) it.copy(message = null) else it }
    }

    private fun showMessage(message: UiMessage) {
        _ui.update { it.copy(message = message, messageNonce = it.messageNonce + 1) }
    }

    // ------------------------------------------------------------------ Разбор

    fun parse() {
        val link = UrlParser.parseTweetLink(_ui.value.home.linkInput)
        if (link == null) {
            parseJob?.cancel()
            _ui.update { state ->
                state.copy(
                    home = state.home.copy(
                        isLoading = false,
                        post = null,
                        selectedIds = emptySet(),
                        error = UiError(ErrorCode.INVALID_LINK),
                    ),
                )
            }
            return
        }
        startParse(link, autoDownload = false)
    }

    /** Обработка текста из системного «Поделиться»: разбор и авто-загрузка всех фото, видео и GIF. */
    fun onShareText(text: String) {
        val link = UrlParser.parseTweetLink(text)
        if (link == null) {
            _ui.update { it.copy(tab = AppTab.HOME) }
            showMessage(UiMessage.SHARE_NO_LINK)
            return
        }
        startParse(link, autoDownload = true)
    }

    private fun startParse(link: TweetLink, autoDownload: Boolean) {
        parseJob?.cancel()
        _ui.update { state ->
            state.copy(
                tab = AppTab.HOME,
                home = state.home.copy(
                    linkInput = link.canonicalUrl,
                    isLoading = true,
                    post = null,
                    error = null,
                    selectedIds = emptySet(),
                ),
            )
        }
        parseJob = viewModelScope.launch {
            try {
                val post = withContext(Dispatchers.IO) { api.fetchTweet(link.tweetId, link.canonicalUrl) }
                _ui.update { state ->
                    state.copy(
                        home = state.home.copy(
                            isLoading = false,
                            post = post,
                            error = null,
                            selectedIds = post.media.map { it.id }.toSet(),
                        ),
                    )
                }
                if (autoDownload) {
                    if (post.media.isEmpty()) {
                        showMessage(UiMessage.NO_MEDIA_IN_POST)
                    } else {
                        launchDownloads(
                            post = post,
                            mediaIds = post.media.map { it.id }.toSet(),
                            quality = Quality.BEST,
                            format = OutputFormat.ORIGINAL,
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val error = if (e is XDownException) {
                    UiError(e.code, e.arg)
                } else {
                    UiError(if (e is java.io.IOException) ErrorCode.POST_NETWORK else ErrorCode.UNKNOWN)
                }
                _ui.update { state ->
                    state.copy(
                        home = state.home.copy(
                            isLoading = false,
                            post = null,
                            selectedIds = emptySet(),
                            error = error,
                        ),
                    )
                }
            }
        }
    }

    // ------------------------------------------------------------- Выбор медиа

    fun setQuality(quality: Quality) {
        _ui.update { it.copy(home = it.home.copy(quality = quality)) }
    }

    fun setFormat(format: OutputFormat) {
        _ui.update { it.copy(home = it.home.copy(format = format)) }
    }

    fun toggleMedia(mediaId: String) {
        _ui.update { state ->
            val current = state.home.selectedIds
            val updated = if (mediaId in current) current - mediaId else current + mediaId
            state.copy(home = state.home.copy(selectedIds = updated))
        }
    }

    /** Ручная загрузка выбранных вложений с текущими настройками качества и формата. */
    fun startDownload() {
        val home = _ui.value.home
        val post = home.post ?: return
        if (home.selectedIds.isEmpty()) {
            showMessage(UiMessage.SELECT_AT_LEAST_ONE)
            return
        }
        launchDownloads(post, home.selectedIds, home.quality, home.format)
    }

    private fun launchDownloads(post: ParsedPost, mediaIds: Set<String>, quality: Quality, format: OutputFormat) {
        val tasks = buildTasks(post, mediaIds, quality, format)
        if (tasks.isEmpty()) {
            showMessage(UiMessage.NO_SELECTION)
            return
        }
        if (startService(tasks)) _ui.update { it.copy(tab = AppTab.DOWNLOADS) }
    }

    private fun startService(tasks: List<DownloadTask>?): Boolean = try {
        DownloadService.launch(getApplication(), tasks)
        true
    } catch (_: IllegalStateException) {
        showMessage(UiMessage.START_FAILED)
        false
    } catch (_: SecurityException) {
        showMessage(UiMessage.START_FAILED)
        false
    }

    // ----------------------------------------------------------------- История

    fun retryTask(taskId: String) {
        if (repository.retry(taskId) && !startService(null)) {
            repository.fail(taskId, ErrorCode.INTERRUPTED)
        }
    }

    fun removeTask(taskId: String) {
        repository.remove(taskId)
    }
}
