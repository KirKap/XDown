package com.xdown.app.data

import android.graphics.Bitmap
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import com.bumptech.glide.gifencoder.AnimatedGifEncoder
import java.io.File
import java.io.FileOutputStream
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Локальное перекодирование MP4 в анимированный GIF.
 *
 * Кадры сначала пытаемся получить через MediaMetadataRetriever. Если он не открыл файл
 * или не смог декодировать кадр (встречается на части устройств и файлов animated_gif),
 * включается запасной декодер MediaExtractor + MediaCodec.
 */
object GifTranscoder {

    const val MAX_SIDE = 480
    const val MAX_FRAMES = 300

    /**
     * Адаптивный fps: 12 при длительности ≤10 с, 10 при ≤20 с, 8 при ≤40 с, 6 дальше.
     * Количество кадров не превышает MAX_FRAMES, длительность не обрезается — снижается fps.
     */
    fun chooseFps(durationMs: Long): Int {
        val seconds = durationMs / 1000.0
        val target = when {
            seconds <= 10.0 -> 12
            seconds <= 20.0 -> 10
            seconds <= 40.0 -> 8
            else -> 6
        }
        if (seconds <= 0.0) return target
        val byFrames = floor(MAX_FRAMES / seconds).toInt()
        return min(target, byFrames).coerceAtLeast(1)
    }

    fun frameCount(durationMs: Long, fps: Int): Int {
        if (durationMs <= 0) return 1
        val count = floor(durationMs / 1000.0 * fps).toInt()
        return count.coerceIn(1, MAX_FRAMES)
    }

    /** Моменты времени (мкс), для которых берутся кадры GIF. */
    fun frameTimesUs(durationMs: Long, frames: Int): LongArray {
        val safeFrames = frames.coerceAtLeast(1)
        val durationUs = durationMs.coerceAtLeast(0L) * 1000L
        return LongArray(safeFrames) { i ->
            if (safeFrames <= 1) 0L else (i * durationUs) / safeFrames
        }
    }

    /** Размер кадра GIF: масштаб до MAX_SIDE по большей стороне, без увеличения. */
    fun scaledSize(width: Int, height: Int): Pair<Int, Int> {
        val maxSide = max(width, height)
        if (maxSide <= MAX_SIDE || maxSide <= 0) return width.coerceAtLeast(1) to height.coerceAtLeast(1)
        val ratio = MAX_SIDE.toFloat() / maxSide
        return max(1, (width * ratio).roundToInt()) to max(1, (height * ratio).roundToInt())
    }

    // GIF хранит задержки в сотых долях секунды. Округляем границы, а не каждый интервал.
    fun frameDelayMs(durationMs: Long, frames: Int, index: Int): Int {
        fun boundary(i: Int) = (durationMs * i + frames * 5L) / (frames * 10L)
        return (boundary(index + 1) - boundary(index)).coerceIn(2L, 65535L).toInt() * 10
    }

    /**
     * Длительность для GIF: приоритет у MediaMetadataRetriever, затем MediaExtractor,
     * затем разбор MP4-боксов (mvhd/mdhd/mehd). Возвращает только положительное значение.
     */
    fun resolveDurationMs(retrieverMs: Long?, extractorMs: Long?, file: File): Long? {
        if (retrieverMs != null && retrieverMs > 0L) return retrieverMs
        if (extractorMs != null && extractorMs > 0L) return extractorMs
        return Mp4DurationParser.parseDurationMs(file)
    }

    private fun retrieverDurationMs(source: File): Long? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(source.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.trim()?.toLongOrNull()
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun extractorDurationMs(file: File): Long? {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(file.absolutePath)
            var bestUs = 0L
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                if (format.containsKey(MediaFormat.KEY_DURATION)) {
                    val us = format.getLong(MediaFormat.KEY_DURATION)
                    if (us > bestUs) bestUs = us
                }
            }
            (bestUs / 1000L).takeIf { it > 0L }
        } catch (_: Exception) {
            null
        } finally {
            runCatching { extractor.release() }
        }
    }

    /** source — временная копия MP4: перед чтением исправляем флаги ctts на месте. */
    fun encode(source: File, dest: File, onProgress: (Int) -> Unit) {
        Mp4DurationParser.normalizeGifInput(source)
        val durationMs = resolveDurationMs(
            retrieverMs = retrieverDurationMs(source),
            extractorMs = extractorDurationMs(source),
            file = source,
        ) ?: throw XDownException(ErrorCode.GIF_NO_DURATION)

        dest.parentFile?.mkdirs()
        if (dest.exists()) dest.delete()

        try {
            encodeWithRetriever(source, dest, durationMs, onProgress)
            return
        } catch (e: XDownException) {
            val canFallback = e.code == ErrorCode.GIF_OPEN_FAILED ||
                e.code == ErrorCode.GIF_NO_FRAME ||
                e.code == ErrorCode.GIF_FRAME_FAILED ||
                e.code == ErrorCode.GIF_FAILED ||
                e.code == ErrorCode.GIF_EMPTY_FILE
            if (!canFallback) throw e
        }

        dest.delete()
        MediaCodecGifTranscoder.encode(source, dest, durationMs, onProgress)
    }

    private fun encodeWithRetriever(
        source: File,
        dest: File,
        durationMs: Long,
        onProgress: (Int) -> Unit,
    ) {
        val retriever = MediaMetadataRetriever()
        var firstFrame: Bitmap? = null
        try {
            try {
                retriever.setDataSource(source.absolutePath)
            } catch (e: Exception) {
                throw XDownException(ErrorCode.GIF_OPEN_FAILED)
            }

            val first = retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST)
                ?: retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: throw XDownException(ErrorCode.GIF_NO_FRAME)
            firstFrame = first

            val (targetW, targetH) = scaledSize(first.width, first.height)
            val fps = chooseFps(durationMs)
            val totalFrames = frameCount(durationMs, fps)
            val timesUs = frameTimesUs(durationMs, totalFrames)

            dest.parentFile?.mkdirs()
            if (dest.exists()) dest.delete()

            val encoder = AnimatedGifEncoder()
            encoder.setRepeat(0)
            encoder.setQuality(10)
            encoder.setDispose(2)

            var started = false
            var finishedOk = false
            try {
                FileOutputStream(dest).use { output ->
                    if (!encoder.start(output)) throw XDownException(ErrorCode.GIF_START_FAILED)
                    started = true
                    for (i in 0 until totalFrames) {
                        val timeUs = timesUs[i]
                        var frame = if (i == 0) first else null
                        if (i > 0) {
                            frame = retriever.getScaledFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST, targetW, targetH)
                                ?: retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
                        }
                        val raw = frame ?: throw XDownException(ErrorCode.GIF_NO_FRAME)
                        if (raw === firstFrame) firstFrame = null
                        var scaled: Bitmap? = null
                        try {
                            scaled = Bitmap.createScaledBitmap(raw, targetW, targetH, true)
                            encoder.setDelay(frameDelayMs(durationMs, totalFrames, i))
                            if (!encoder.addFrame(scaled)) throw XDownException(ErrorCode.GIF_FRAME_FAILED)
                        } finally {
                            if (scaled !== raw) scaled?.recycle()
                            raw.recycle()
                        }
                        onProgress(((i + 1) * 100) / totalFrames)
                    }
                    if (!encoder.finish()) throw XDownException(ErrorCode.GIF_FINISH_FAILED)
                    finishedOk = true
                }
            } finally {
                if (started && !finishedOk) {
                    runCatching { encoder.finish() }
                }
            }
            if (dest.length() <= 0L) throw XDownException(ErrorCode.GIF_EMPTY_FILE)
        } catch (e: Exception) {
            dest.delete()
            if (e is XDownException) throw e
            throw XDownException(ErrorCode.GIF_FAILED, e.message, e)
        } finally {
            runCatching { firstFrame?.recycle() }
            runCatching { retriever.release() }
        }
    }
}
