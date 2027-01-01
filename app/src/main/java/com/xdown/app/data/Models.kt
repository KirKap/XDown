package com.xdown.app.data

import kotlinx.serialization.Serializable

@Serializable
enum class MediaType { VIDEO, GIF, IMAGE }

@Serializable
enum class Quality { BEST, P720, P480 }

@Serializable
enum class OutputFormat { ORIGINAL, GIF }

@Serializable
data class VideoVariant(
    val url: String,
    val bitrate: Int = 0,
    val width: Int? = null,
    val height: Int? = null,
) {
    /** Разрешение варианта в виде "1280×720", если его удалось определить. */
    val resolutionLabel: String?
        get() = if (width != null && height != null) "${width}×${height}" else null

}

@Serializable
data class MediaItem(
    val id: String,
    val type: MediaType,
    val previewUrl: String = "",
    /** У animated_gif X обычно не отдаёт длительность — тогда null. */
    val durationMs: Long? = null,
    val width: Int = 0,
    val height: Int = 0,
    val variants: List<VideoVariant> = emptyList(),
) {
    val resolutionLabel: String?
        get() = if (width > 0 && height > 0) "${width}×${height}" else null

    fun durationLabel(): String? {
        val ms = durationMs ?: return null
        if (ms <= 0) return null
        val totalSeconds = ms / 1000
        val minutes = totalSeconds / 60
        val seconds = totalSeconds % 60
        return "%d:%02d".format(java.util.Locale.ROOT, minutes, seconds)
    }
}

@Serializable
data class ParsedPost(
    val tweetId: String,
    val authorName: String,
    val authorHandle: String,
    val authorAvatarUrl: String? = null,
    val text: String = "",
    val media: List<MediaItem> = emptyList(),
    val canonicalUrl: String = "",
)

enum class TaskStatus { QUEUED, DOWNLOADING, ENCODING, DONE, FAILED }

@Serializable
data class DownloadTask(
    val id: String,
    val tweetId: String,
    val mediaId: String,
    val authorHandle: String,
    val authorName: String = "",
    val previewUrl: String = "",
    val media: MediaItem,
    val index: Int = 1,
    val quality: Quality = Quality.BEST,
    val format: OutputFormat = OutputFormat.ORIGINAL,
    val status: TaskStatus = TaskStatus.QUEUED,
    val progress: Int = 0,
    val errorCode: String? = null,
    val errorArg: String? = null,
    val contentUri: String? = null,
    val displayName: String? = null,
    val sizeBytes: Long = 0L,
    val savedAt: Long = 0L,
) {
    /** Фото всегда сохраняется в исходном формате и не перекодируется в GIF. */
    val outputIsImage: Boolean get() = media.type == MediaType.IMAGE
    /** Итоговый формат файла: GIF, если так выбран пользователем или вложение — animated_gif. */
    val outputIsGif: Boolean get() = !outputIsImage && (format == OutputFormat.GIF || media.type == MediaType.GIF)
    val extension: String
        get() = when {
            outputIsImage -> imageExtensionFromUrl(media.variants.firstOrNull()?.url ?: media.previewUrl)
            outputIsGif -> "gif"
            else -> "mp4"
        }
    val mimeType: String
        get() = when {
            outputIsImage -> imageMimeTypeFromUrl(media.variants.firstOrNull()?.url ?: media.previewUrl)
            outputIsGif -> "image/gif"
            else -> "video/mp4"
        }
    val isActive: Boolean
        get() = status == TaskStatus.QUEUED || status == TaskStatus.DOWNLOADING || status == TaskStatus.ENCODING
    val plannedFileName: String get() = buildFileName(authorHandle, tweetId, mediaId, index, extension)

    companion object {
        fun createId(tweetId: String, mediaId: String, quality: Quality, format: OutputFormat): String =
            "${tweetId}_${mediaId}_${quality.name}_${format.name}"
    }
}

/** Расширение изображения из параметра format или пути URL; по умолчанию jpg. */
fun imageExtensionFromUrl(url: String): String {
    val format = Regex("[?&](?:format|f)=([A-Za-z0-9]+)").find(url)?.groupValues?.get(1)
    val pathExt = url.substringBefore('?').substringAfterLast('.', "")
    val candidate = (format ?: pathExt).lowercase()
    return when (candidate) {
        "jpeg", "jpg" -> "jpg"
        "png" -> "png"
        "webp" -> "webp"
        "gif" -> "gif"
        else -> "jpg"
    }
}

fun imageMimeTypeFromUrl(url: String): String = when (imageExtensionFromUrl(url)) {
    "png" -> "image/png"
    "webp" -> "image/webp"
    "gif" -> "image/gif"
    else -> "image/jpeg"
}

/**
 * Имя файла: <screen_name>_<tweetId>_<mediaId>[_<n>].<ext>, очищенное от недопустимых символов.
 */
fun buildFileName(
    authorHandle: String,
    tweetId: String,
    mediaId: String,
    index: Int,
    extension: String,
): String {
    val safeHandle = authorHandle.trim()
        .ifEmpty { "x" }
        .replace(Regex("[^A-Za-z0-9_]+"), "_")
        .trim('_')
        .ifEmpty { "x" }
        .take(30)
    val safeTweet = tweetId.filter { it.isDigit() }.ifEmpty { "0" }
    val safeMedia = mediaId.filter { it.isLetterOrDigit() }.ifEmpty { "media" }
    val safeExt = extension.filter { it.isLetterOrDigit() }.lowercase().ifEmpty { "mp4" }
    val n = if (index > 0) index else 1
    return "${safeHandle}_${safeTweet}_${safeMedia}_${n}.$safeExt"
}

fun buildTasks(post: ParsedPost, mediaIds: Set<String>, quality: Quality, format: OutputFormat): List<DownloadTask> {
    val handle = post.authorHandle
    return post.media.mapIndexedNotNull { i, media ->
        if (media.id !in mediaIds) return@mapIndexedNotNull null
        val isImage = media.type == MediaType.IMAGE
        val taskQuality = if (isImage) Quality.BEST else quality
        val taskFormat = if (isImage) OutputFormat.ORIGINAL else format
        DownloadTask(
            id = DownloadTask.createId(post.tweetId, media.id, taskQuality, taskFormat),
            tweetId = post.tweetId,
            mediaId = media.id,
            authorHandle = handle,
            authorName = post.authorName,
            previewUrl = media.previewUrl,
            media = media,
            index = i + 1,
            quality = taskQuality,
            format = taskFormat,
        )
    }
}

open class XDownException(
    val code: ErrorCode,
    val arg: String? = null,
    cause: Throwable? = null,
) : Exception(code.name, cause)

class TweetUnavailableException(arg: String? = null) :
    XDownException(ErrorCode.TWEET_UNAVAILABLE, arg)

/** Преобразует код ошибки из истории в enum, неизвестные значения — в UNKNOWN. */
fun errorCodeOf(name: String?): ErrorCode =
    runCatching { ErrorCode.valueOf(name ?: "") }.getOrDefault(ErrorCode.UNKNOWN)
