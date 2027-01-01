package com.xdown.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.xdown.app.MainActivity
import com.xdown.app.R
import com.xdown.app.data.DownloadRepository
import com.xdown.app.data.DownloadTask
import com.xdown.app.data.ErrorCode
import com.xdown.app.data.GifTranscoder
import com.xdown.app.data.MediaDownloader
import com.xdown.app.data.MediaStoreSaver
import com.xdown.app.data.MediaType
import com.xdown.app.data.TaskStatus
import com.xdown.app.data.TweetParser
import com.xdown.app.data.XDownException
import com.xdown.app.data.buildFileName
import com.xdown.app.i18n.AppStrings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Foreground-сервис (dataSync): последовательно обрабатывает очередь загрузок из DownloadRepository.
 * Один активный batch; повторные старты с новыми задачами добавляют их в очередь того же batch.
 */
class DownloadService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var latestStartId = 0
    private var workerJob: Job? = null

    private lateinit var repository: DownloadRepository
    private lateinit var downloader: MediaDownloader
    private lateinit var notificationManager: NotificationManager

    private var batchDone = 0
    private var batchFailed = 0
    private var lastBatchErrorCode: ErrorCode? = null
    private var lastBatchErrorArg: String? = null
    private var lastNotifPercent = -1
    private var lastNotifAt = 0L

    override fun onCreate() {
        super.onCreate()
        repository = DownloadRepository.get(applicationContext)
        downloader = MediaDownloader()
        notificationManager = getSystemService(NotificationManager::class.java)
        createChannel()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        latestStartId = startId

        // Перейти в foreground до чтения и записи очереди.
        if (workerJob?.isActive != true) runCatching {
            ServiceCompat.startForeground(
                this,
                NOTIF_PROGRESS_ID,
                buildProgressNotification(),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        }.onFailure {
            repository.enqueue(parseTasks(intent))
            while (true) repository.fail(repository.peekNextQueued()?.id ?: break, ErrorCode.INTERRUPTED)
            stopSelf(startId)
            return START_NOT_STICKY
        }
        repository.enqueue(parseTasks(intent))

        if (workerJob?.isActive != true) {
            batchDone = 0
            batchFailed = 0
            lastBatchErrorCode = null
            lastBatchErrorArg = null
            lastNotifPercent = -1
            workerJob = scope.launch { processQueue() }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        scope.cancel()
        stopSelf()
        repository.tasks.value.filter { it.isActive }.forEach { repository.fail(it.id, ErrorCode.INTERRUPTED) }
    }

    private fun parseTasks(intent: Intent?): List<DownloadTask> {
        val raw = intent?.getStringExtra(EXTRA_TASKS) ?: return emptyList()
        return runCatching { json.decodeFromString<List<DownloadTask>>(raw) }.getOrDefault(emptyList())
    }

    private suspend fun processQueue() {
        // Финальная проверка очереди и stopSelf выполняются на том же потоке, что onStartCommand.
        while (true) {
            val next = withContext(Dispatchers.IO) { repository.nextQueued() }
            if (next == null) {
                if (repository.peekNextQueued() == null) break
                continue
            }
            val indexInBatch = batchDone + batchFailed + 1
            lastNotifPercent = -1
            try {
                withContext(Dispatchers.IO) {
                    val context = currentCoroutineContext()
                    processTask(next, indexInBatch) { context.ensureActive() }
                }
                batchDone++
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                batchFailed++
                val code = (e as? XDownException)?.code ?: ErrorCode.UNKNOWN
                val arg = (e as? XDownException)?.arg
                lastBatchErrorCode = code
                lastBatchErrorArg = arg
                withContext(Dispatchers.IO) { repository.fail(next.id, code, arg) }
            }
        }

        runCatching {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            notificationManager.cancel(NOTIF_PROGRESS_ID)
            if (batchFailed > 0) {
                notificationManager.notify(NOTIF_FINAL_ID, buildErrorNotification(batchFailed))
            }
        }
        stopSelf(latestStartId)
    }

    private fun processTask(task: DownloadTask, indexInBatch: Int, checkActive: () -> Unit) {
        val media = task.media
        if (media.type == MediaType.IMAGE) {
            processImageTask(task, indexInBatch, checkActive)
            return
        }
        val variant = TweetParser.selectVariant(media, task.quality)
            ?: throw XDownException(ErrorCode.NO_MP4_VARIANT)
        val wantGif = task.outputIsGif
        val downloadCap = if (wantGif) 60 else 70

        repository.updateProgress(task.id, TaskStatus.DOWNLOADING, 0)
        notifyProgress(task, indexInBatch, force = true, indeterminate = true)

        val tempKey = Integer.toHexString(task.id.hashCode())
        val tempVideo = File(cacheDir, "video_$tempKey.mp4")
        var tempGif: File? = null
        try {
            downloader.download(variant.url, tempVideo) { read, total ->
                checkActive()
                val pct = if (total != null && total > 0) {
                    ((read * downloadCap) / total).toInt().coerceIn(0, downloadCap)
                } else {
                    if (read > 0) 1 else 0
                }
                repository.updateProgress(task.id, TaskStatus.DOWNLOADING, pct)
                notifyProgress(task, indexInBatch, indeterminate = total == null || total <= 0)
            }
            repository.updateProgress(task.id, TaskStatus.DOWNLOADING, downloadCap)

            val fileToSave: File
            val displayName: String
            if (wantGif) {
                repository.updateProgress(task.id, TaskStatus.ENCODING, 60)
                notifyProgress(task, indexInBatch, force = true)
                val gifFile = File(cacheDir, "anim_$tempKey.gif")
                tempGif = gifFile
                GifTranscoder.encode(tempVideo, gifFile) { encodePct ->
                    checkActive()
                    val overall = 60 + (encodePct.coerceIn(0, 100) * 40) / 100
                    repository.updateProgress(task.id, TaskStatus.ENCODING, overall)
                    notifyProgress(task, indexInBatch)
                }
                fileToSave = gifFile
                displayName = buildFileName(task.authorHandle, task.tweetId, task.mediaId, task.index, "gif")
            } else {
                fileToSave = tempVideo
                displayName = buildFileName(task.authorHandle, task.tweetId, task.mediaId, task.index, "mp4")
            }

            checkActive()
            val saved = MediaStoreSaver.save(
                context = applicationContext,
                source = fileToSave,
                displayName = displayName,
                mimeType = task.mimeType,
                isVideo = !wantGif,
            )
            repository.complete(task.id, saved.uri, saved.displayName, saved.sizeBytes)
            runCatching {
                notificationManager.notify(saved.uri.toString(), NOTIF_FINAL_ID, completedNotification(saved, task.mimeType))
            }
        } finally {
            runCatching { tempVideo.delete() }
            runCatching { tempGif?.delete() }
        }
    }

    // ------------------------------------------------------------ Notifications

    private fun processImageTask(task: DownloadTask, indexInBatch: Int, checkActive: () -> Unit) {
        val variant = task.media.variants.firstOrNull { it.url.isNotBlank() }
            ?: throw XDownException(ErrorCode.NO_IMAGE_URL)
        repository.updateProgress(task.id, TaskStatus.DOWNLOADING, 0)
        notifyProgress(task, indexInBatch, force = true, indeterminate = true)
        val tempKey = Integer.toHexString(task.id.hashCode())
        val tempImage = File(cacheDir, "image_$tempKey.${task.extension}")
        try {
            downloader.downloadImage(variant.url, tempImage) { read, total ->
                checkActive()
                val pct = if (total != null && total > 0) {
                    ((read * 100) / total).toInt().coerceIn(0, 100)
                } else {
                    if (read > 0) 1 else 0
                }
                repository.updateProgress(task.id, TaskStatus.DOWNLOADING, pct)
                notifyProgress(task, indexInBatch, indeterminate = total == null || total <= 0)
            }
            repository.updateProgress(task.id, TaskStatus.DOWNLOADING, 100)
            checkActive()
            val displayName = buildFileName(task.authorHandle, task.tweetId, task.mediaId, task.index, task.extension)
            val saved = MediaStoreSaver.save(
                context = applicationContext,
                source = tempImage,
                displayName = displayName,
                mimeType = task.mimeType,
                isVideo = false,
            )
            repository.complete(task.id, saved.uri, saved.displayName, saved.sizeBytes)
            runCatching {
                notificationManager.notify(saved.uri.toString(), NOTIF_FINAL_ID, completedNotification(saved, task.mimeType))
            }
        } finally {
            runCatching { tempImage.delete() }
        }
    }
    private fun createChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            AppStrings.channelName,
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = AppStrings.channelDescription
            setShowBadge(false)
        }
        notificationManager.createNotificationChannel(channel)
    }

    private fun contentIntent(): PendingIntent {
        val intent = Intent(this, MainActivity::class.java).apply {
            action = SHOW_DOWNLOADS
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun statusText(task: DownloadTask): String = when (task.status) {
        TaskStatus.QUEUED -> AppStrings.statusQueued
        TaskStatus.DOWNLOADING -> if (task.progress <= 0) AppStrings.statusDownloading else AppStrings.statusDownloadingPct(task.progress)
        TaskStatus.ENCODING -> AppStrings.statusEncodingPct(task.progress)
        TaskStatus.DONE -> AppStrings.statusDone
        TaskStatus.FAILED -> AppStrings.statusFailed
    }

    private fun buildProgressNotification(
        task: DownloadTask? = null,
        indexInBatch: Int = 1,
        indeterminate: Boolean = true,
    ): Notification {
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(contentIntent())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setPriority(NotificationCompat.PRIORITY_LOW)

        if (task == null) return builder.setContentTitle(AppStrings.notifPreparing)
            .setProgress(0, 0, true).build()

        val total = indexInBatch + repository.tasks.value.count { it.status == TaskStatus.QUEUED }
        if (total > 1) builder.setSubText(AppStrings.notifBatchTitle(indexInBatch, total))
        builder.setContentTitle(task.plannedFileName)
            .setContentText(if (indeterminate) AppStrings.statusDownloading else statusText(task))
            .setProgress(100, task.progress, indeterminate)
        return builder.build()
    }

    @Synchronized
    private fun notifyProgress(
        original: DownloadTask, indexInBatch: Int, force: Boolean = false, indeterminate: Boolean = false,
    ) {
        val task = repository.tasks.value.firstOrNull { it.id == original.id } ?: return
        val now = SystemClock.elapsedRealtime()
        val percent = task.progress
        if (!force && (percent == lastNotifPercent || now - lastNotifAt < 150)) return
        lastNotifPercent = percent
        lastNotifAt = now
        runCatching {
            notificationManager.notify(NOTIF_PROGRESS_ID, buildProgressNotification(task, indexInBatch, indeterminate))
        }
    }

    private fun completedNotification(saved: MediaStoreSaver.SavedFile, mimeType: String): Notification {
        val view = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(saved.uri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(saved.displayName)
            .setContentText(AppStrings.notifDoneTitle)
            .setContentIntent(PendingIntent.getActivity(this, 0, view, PendingIntent.FLAG_IMMUTABLE))
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .build()
    }

    private fun buildErrorNotification(failed: Int): Notification {
        val text = if (failed == 1) {
            AppStrings.error(lastBatchErrorCode ?: ErrorCode.UNKNOWN, lastBatchErrorArg)
        } else AppStrings.notifErrorMany(failed)
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_download)
            .setContentTitle(AppStrings.notifErrorTitle)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(contentIntent())
            .setAutoCancel(true)
            .setOnlyAlertOnce(false)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
    }

    companion object {
        const val SHOW_DOWNLOADS = "com.xdown.app.SHOW_DOWNLOADS"
        const val CHANNEL_ID = "xdown_downloads"
        const val NOTIF_PROGRESS_ID = 1001
        const val NOTIF_FINAL_ID = 1002
        private const val EXTRA_TASKS = "com.xdown.app.extra.TASKS"

        private val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

        /**
         * Запускает сервис через startForegroundService и передаёт новые задачи.
         * Если сервис уже работает, onStartCommand добавит их в общую очередь.
         * При tasks == null сервис просто продолжит обработку уже стоящих в очереди задач.
         */
        fun launch(context: Context, tasks: List<DownloadTask>? = null) {
            val intent = Intent(context, DownloadService::class.java)
            if (!tasks.isNullOrEmpty()) {
                intent.putExtra(EXTRA_TASKS, json.encodeToString(tasks))
            }
            ContextCompat.startForegroundService(context, intent)
        }
    }
}
