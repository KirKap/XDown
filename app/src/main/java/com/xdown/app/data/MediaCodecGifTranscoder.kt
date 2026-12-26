package com.xdown.app.data

import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.Rect
import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import com.bumptech.glide.gifencoder.AnimatedGifEncoder
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Запасное локальное кодирование GIF через MediaExtractor + MediaCodec.
 *
 * Используется, когда MediaMetadataRetriever не смог отдать кадры (например, на части
 * устройств для MP4 из animated_gif). Кадры декодируются в YUV_420_888, переводятся
 * в Bitmap, масштабируются и подаются в Glide AnimatedGifEncoder.
 */
internal object MediaCodecGifTranscoder {
    private const val DEQUEUE_TIMEOUT_US = 10_000L

    fun encode(source: File, dest: File, durationMs: Long, onProgress: (Int) -> Unit) {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        var encoder: AnimatedGifEncoder? = null
        var outputStream: FileOutputStream? = null
        var sink: FrameSink? = null
        var encoderStarted = false
        var encoderFinished = false

        try {
            extractor.setDataSource(source.absolutePath)
            val trackIndex = findVideoTrack(extractor)
                ?: throw XDownException(ErrorCode.GIF_NO_FRAME)
            extractor.selectTrack(trackIndex)
            val format = extractor.getTrackFormat(trackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME)
                ?: throw XDownException(ErrorCode.GIF_NO_FRAME)
            val rotation = normalizeRotation(
                if (format.containsKey(MediaFormat.KEY_ROTATION)) format.getInteger(MediaFormat.KEY_ROTATION) else 0
            )
            val rawWidth = format.getInteger(MediaFormat.KEY_WIDTH)
            val rawHeight = format.getInteger(MediaFormat.KEY_HEIGHT)
            val swap = rotation == 90 || rotation == 270
            val displayWidth = if (swap) rawHeight else rawWidth
            val displayHeight = if (swap) rawWidth else rawHeight
            val (targetW, targetH) = GifTranscoder.scaledSize(displayWidth, displayHeight)

            val fps = GifTranscoder.chooseFps(durationMs)
            val totalFrames = GifTranscoder.frameCount(durationMs, fps)

            dest.parentFile?.mkdirs()
            if (dest.exists()) dest.delete()

            val gif = AnimatedGifEncoder()
            gif.setRepeat(0)
            gif.setQuality(10)
            gif.setDispose(2)

            val out = FileOutputStream(dest)
            outputStream = out
            if (!gif.start(out)) throw XDownException(ErrorCode.GIF_START_FAILED)
            encoder = gif
            encoderStarted = true

            val frameSink = FrameSink(durationMs, totalFrames, onProgress) { frame, index ->
                gif.setDelay(GifTranscoder.frameDelayMs(durationMs, totalFrames, index))
                if (!gif.addFrame(frame)) throw XDownException(ErrorCode.GIF_FRAME_FAILED)
            }
            sink = frameSink

            val decoder = MediaCodec.createDecoderByType(mime)
            codec = decoder
            format.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
            decoder.configure(format, null, null, 0)
            decoder.start()

            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false

            while (!outputDone && !frameSink.isComplete) {
                if (!inputDone) {
                    val inIndex = decoder.dequeueInputBuffer(DEQUEUE_TIMEOUT_US)
                    if (inIndex >= 0) {
                        val input = decoder.getInputBuffer(inIndex)
                            ?: throw XDownException(ErrorCode.GIF_FAILED)
                        val sampleSize = extractor.readSampleData(input, 0)
                        if (sampleSize < 0) {
                            decoder.queueInputBuffer(
                                inIndex,
                                0,
                                0,
                                0L,
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                            )
                            inputDone = true
                        } else {
                            val ptsUs = extractor.sampleTime
                            decoder.queueInputBuffer(
                                inIndex,
                                0,
                                sampleSize,
                                ptsUs,
                                extractor.sampleFlags,
                            )
                            extractor.advance()
                        }
                    }
                }

                val outIndex = decoder.dequeueOutputBuffer(bufferInfo, DEQUEUE_TIMEOUT_US)
                when {
                    outIndex >= 0 -> {
                        val eos = bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                        if (bufferInfo.size > 0 && !frameSink.isComplete) {
                            val image = decoder.getOutputImage(outIndex)
                            var scaled: Bitmap? = null
                            if (image != null) {
                                try {
                                    val converted = imageToBitmap(image, rotation)
                                    if (converted != null) {
                                        scaled = if (converted.width == targetW && converted.height == targetH) {
                                            converted
                                        } else {
                                            val resized = Bitmap.createScaledBitmap(converted, targetW, targetH, true)
                                            if (resized !== converted) converted.recycle()
                                            resized
                                        }
                                    }
                                } finally {
                                    runCatching { image.close() }
                                }
                            }
                            decoder.releaseOutputBuffer(outIndex, false)
                            if (scaled != null) {
                                frameSink.offer(bufferInfo.presentationTimeUs, scaled)
                            }
                        } else {
                            decoder.releaseOutputBuffer(outIndex, false)
                        }
                        if (eos) outputDone = true
                    }
                    outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> Unit
                    else -> Unit
                }
            }

            frameSink.finish()
            if (frameSink.emittedCount <= 0) throw XDownException(ErrorCode.GIF_NO_FRAME)
            if (!gif.finish()) throw XDownException(ErrorCode.GIF_FINISH_FAILED)
            encoderFinished = true
            if (dest.length() <= 0L) throw XDownException(ErrorCode.GIF_EMPTY_FILE)
        } catch (e: Exception) {
            if (encoderStarted && !encoderFinished) {
                runCatching { encoder?.finish() }
            }
            sink?.abort()
            dest.delete()
            if (e is XDownException) throw e
            throw XDownException(ErrorCode.GIF_FAILED, e.message, e)
        } finally {
            codec?.let {
                runCatching { it.stop() }
                runCatching { it.release() }
            }
            runCatching { extractor.release() }
            runCatching { outputStream?.close() }
        }
    }

    private fun findVideoTrack(extractor: MediaExtractor): Int? {
        for (i in 0 until extractor.trackCount) {
            val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME)
            if (mime != null && mime.startsWith("video/")) return i
        }
        return null
    }

    private fun normalizeRotation(rotation: Int): Int {
        val value = ((rotation % 360) + 360) % 360
        return if (value == 90 || value == 180 || value == 270) value else 0
    }

    /**
     * YUV_420_888 -> ARGB_8888 с учётом cropRect, rowStride и pixelStride.
     * Возвращает повёрнутый Bitmap согласно метаданным трека.
     */
    private fun imageToBitmap(image: Image, rotation: Int): Bitmap? {
        if (image.planes.size < 3) return null
        val crop = image.cropRect ?: Rect(0, 0, image.width, image.height)
        val width = crop.width()
        val height = crop.height()
        if (width <= 0 || height <= 0) return null

        val yPlane = image.planes[0]
        val uPlane = image.planes[1]
        val vPlane = image.planes[2]
        val yBuffer = yPlane.buffer
        val uBuffer = uPlane.buffer
        val vBuffer = vPlane.buffer

        val pixels = IntArray(width * height)
        for (row in 0 until height) {
            val srcY = row + crop.top
            val yRowOffset = srcY * yPlane.rowStride
            val uvRow = srcY / 2
            val uRowOffset = uvRow * uPlane.rowStride
            val vRowOffset = uvRow * vPlane.rowStride
            val dstRow = row * width
            for (col in 0 until width) {
                val srcX = col + crop.left
                val yValue = yBuffer.get(yRowOffset + srcX * yPlane.pixelStride).toInt() and 0xFF
                val uvCol = srcX / 2
                val uValue = uBuffer.get(uRowOffset + uvCol * uPlane.pixelStride).toInt() and 0xFF
                val vValue = vBuffer.get(vRowOffset + uvCol * vPlane.pixelStride).toInt() and 0xFF

                val y = (yValue - 16).coerceAtLeast(0) * 1.164f
                val u = uValue - 128
                val v = vValue - 128
                val r = (y + 1.596f * v).roundToInt().coerceIn(0, 255)
                val g = (y - 0.392f * u - 0.813f * v).roundToInt().coerceIn(0, 255)
                val b = (y + 2.017f * u).roundToInt().coerceIn(0, 255)
                pixels[dstRow + col] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        }

        var bitmap = Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
        if (rotation != 0) {
            val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
            val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            if (rotated !== bitmap) {
                bitmap.recycle()
                bitmap = rotated
            }
        }
        return bitmap
    }

    /**
     * Выбирает для каждого целевого момента GIF ближайший по времени декодированный кадр.
     * Кадры приходят по порядку; храним только один предыдущий кадр и освобождаем bitmap.
     */
    private class FrameSink(
        durationMs: Long,
        private val totalFrames: Int,
        private val onProgress: (Int) -> Unit,
        private val addFrame: (Bitmap, Int) -> Unit,
    ) {
        private val targetsUs = GifTranscoder.frameTimesUs(durationMs, totalFrames)
        private var nextTarget = 0
        private var pending: Bitmap? = null
        private var pendingPtsUs = 0L
        var emittedCount = 0
            private set

        val isComplete: Boolean get() = nextTarget >= totalFrames

        fun offer(ptsUs: Long, frame: Bitmap) {
            if (isComplete) {
                frame.recycle()
                return
            }
            val previous = pending
            if (previous == null) {
                pending = frame
                pendingPtsUs = ptsUs
                return
            }

            try {
                while (nextTarget < totalFrames) {
                    val target = targetsUs[nextTarget]
                    if (abs(pendingPtsUs - target) <= abs(ptsUs - target)) {
                        emit(previous, nextTarget)
                        nextTarget++
                    } else {
                        break
                    }
                }
            } catch (t: Throwable) {
                runCatching { previous.recycle() }
                runCatching { frame.recycle() }
                pending = null
                throw t
            }

            if (isComplete) {
                previous.recycle()
                frame.recycle()
                pending = null
            } else {
                previous.recycle()
                pending = frame
                pendingPtsUs = ptsUs
            }
        }

        fun finish() {
            val frame = pending ?: return
            try {
                while (nextTarget < totalFrames) {
                    emit(frame, nextTarget)
                    nextTarget++
                }
            } finally {
                frame.recycle()
                pending = null
            }
        }

        fun abort() {
            pending?.let { runCatching { it.recycle() } }
            pending = null
        }

        private fun emit(frame: Bitmap, index: Int) {
            addFrame(frame, index)
            emittedCount++
            onProgress(((index + 1) * 100) / totalFrames)
        }
    }
}
