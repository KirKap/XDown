package com.xdown.app.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Единый в памяти репозиторий очереди и истории загрузок (singleton на процесс).
 * Состояние — StateFlow; история персистится в filesDir/history.json.
 */
class DownloadRepository private constructor(context: Context) {

    private val historyFile = File(context.applicationContext.filesDir, "history.json")
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val lock = Any()

    private val _tasks = MutableStateFlow<List<DownloadTask>>(emptyList())
    val tasks: StateFlow<List<DownloadTask>> = _tasks.asStateFlow()

    init {
        loadHistory()
    }

    private fun loadHistory() {
        synchronized(lock) {
            if (!historyFile.exists()) return
            val loaded = runCatching {
                json.decodeFromString<List<DownloadTask>>(historyFile.readText())
            }.getOrElse { emptyList() }
            var changed = false
            val restored = loaded.map { task ->
                if (task.isActive) {
                    changed = true
                    task.copy(
                        status = TaskStatus.FAILED,
                        errorCode = ErrorCode.INTERRUPTED.name,
                        errorArg = null,
                    )
                } else {
                    task
                }
            }
            _tasks.value = restored
            if (changed) persistLocked()
        }
    }

    private fun persistLocked() {
        runCatching {
            historyFile.parentFile?.mkdirs()
            val tmp = File(historyFile.parentFile, "history.json.tmp")
            tmp.writeText(json.encodeToString(_tasks.value))
            try {
                Files.move(
                    tmp.toPath(),
                    historyFile.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE,
                )
            } catch (e: Exception) {
                Files.move(tmp.toPath(), historyFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        }
    }

    /**
     * Добавляет задачи в очередь. Дубликаты (тот же id) игнорируются, если задача уже активна или готова;
     * упавшая задача с тем же id перезапускается. Возвращает число реально добавленных/перезапущенных задач.
     */
    fun enqueue(newTasks: List<DownloadTask>): Int {
        if (newTasks.isEmpty()) return 0
        var added = 0
        synchronized(lock) {
            val merged = _tasks.value.toMutableList()
            val fresh = mutableListOf<DownloadTask>()
            for (candidate in newTasks) {
                val task = candidate.copy(
                    status = TaskStatus.QUEUED,
                    progress = 0,
                    errorCode = null,
                    errorArg = null,
                    contentUri = null,
                    displayName = null,
                    sizeBytes = 0L,
                    savedAt = 0L,
                )
                val existingIndex = merged.indexOfFirst { it.id == task.id }
                if (existingIndex < 0) {
                    // внутри одного пакета тоже не допускаем дублей
                    if (fresh.none { it.id == task.id }) {
                        fresh.add(task)
                        added++
                    }
                } else {
                    val existing = merged[existingIndex]
                    if (existing.status == TaskStatus.FAILED) {
                        merged.removeAt(existingIndex)
                        if (fresh.none { it.id == task.id }) {
                            fresh.add(task)
                            added++
                        }
                    }
                }
            }
            if (added > 0) {
                _tasks.value = fresh + merged
                persistLocked()
            }
        }
        return added
    }

    /** Забирает следующую задачу из очереди и переводит её в DOWNLOADING. */
    fun nextQueued(): DownloadTask? {
        synchronized(lock) {
            val list = _tasks.value
            val index = list.indexOfFirst { it.status == TaskStatus.QUEUED }
            if (index < 0) return null
            val claimed = list[index].copy(status = TaskStatus.DOWNLOADING, progress = 0, errorCode = null, errorArg = null)
            _tasks.value = list.toMutableList().also { it[index] = claimed }
            persistLocked()
            return claimed
        }
    }

    fun peekNextQueued(): DownloadTask? = synchronized(lock) {
        _tasks.value.firstOrNull { it.status == TaskStatus.QUEUED }
    }

    /** Обновление прогресса (без записи на диск — вызывается часто). */
    fun updateProgress(id: String, status: TaskStatus, progress: Int) {
        synchronized(lock) {
            val list = _tasks.value
            val index = list.indexOfFirst { it.id == id }
            if (index < 0) return
            val updated = list[index].copy(
                status = status,
                progress = progress.coerceIn(0, 100),
                errorCode = null,
                errorArg = null,
            )
            if (updated == list[index]) return
            _tasks.value = list.toMutableList().also { it[index] = updated }
        }
    }

    fun complete(id: String, uri: Uri, displayName: String, sizeBytes: Long) {
        synchronized(lock) {
            val list = _tasks.value
            val index = list.indexOfFirst { it.id == id }
            if (index < 0) return
            val updated = list[index].copy(
                status = TaskStatus.DONE,
                progress = 100,
                errorCode = null,
                errorArg = null,
                contentUri = uri.toString(),
                displayName = displayName,
                sizeBytes = sizeBytes,
                savedAt = System.currentTimeMillis(),
            )
            _tasks.value = list.toMutableList().also { it[index] = updated }
            persistLocked()
        }
    }

    fun fail(id: String, code: ErrorCode, arg: String? = null) {
        synchronized(lock) {
            val list = _tasks.value
            val index = list.indexOfFirst { it.id == id }
            if (index < 0) return
            val updated = list[index].copy(
                status = TaskStatus.FAILED,
                errorCode = code.name,
                errorArg = arg,
            )
            _tasks.value = list.toMutableList().also { it[index] = updated }
            persistLocked()
        }
    }

    /** Возвращает упавшую задачу в очередь. */
    fun retry(id: String): Boolean {
        synchronized(lock) {
            val list = _tasks.value
            val index = list.indexOfFirst { it.id == id }
            if (index < 0) return false
            val task = list[index]
            if (task.status != TaskStatus.FAILED) return false
            val updated = task.copy(
                status = TaskStatus.QUEUED,
                progress = 0,
                errorCode = null,
                errorArg = null,
                contentUri = null,
                displayName = null,
                sizeBytes = 0L,
                savedAt = 0L,
            )
            _tasks.value = list.toMutableList().also { it[index] = updated }
            persistLocked()
            return true
        }
    }

    /** Убирает запись из истории (файл в галерее не трогаем). */
    fun remove(id: String): Boolean {
        synchronized(lock) {
            val list = _tasks.value
            val task = list.firstOrNull { it.id == id } ?: return false
            if (task.isActive) return false
            _tasks.value = list.filterNot { it.id == id }
            persistLocked()
            return true
        }
    }

    companion object {
        @Volatile
        private var instance: DownloadRepository? = null

        fun get(context: Context): DownloadRepository =
            instance ?: synchronized(this) {
                instance ?: DownloadRepository(context.applicationContext).also { instance = it }
            }
    }
}
