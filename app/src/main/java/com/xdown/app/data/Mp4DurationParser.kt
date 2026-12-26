package com.xdown.app.data

import java.io.File
import java.io.RandomAccessFile

/**
 * Определяет длительность MP4 по боксам (`moov/mvhd`, `trak/mdia/mdhd`, `mvex/mehd`).
 * Нужен как fallback, когда MediaMetadataRetriever не вернул METADATA_KEY_DURATION
 * (например, у animated_gif в MP4 без duration_millis в JSON).
 *
 * Файл читается через RandomAccessFile без загрузки в память: заголовки боксов
 * читаются, содержимое `mdat` пропускается через seek.
 */
object Mp4DurationParser {
    private const val MAX_DEPTH = 8
    private const val UNKNOWN_32 = 0xFFFFFFFFL
    private const val UNKNOWN_64 = -1L
    private val CONTAINERS = setOf("moov", "trak", "mdia", "mvex")

    private class State {
        var bestMs = 0L
        var movieTimescale = 0L
        var mehdRaw = 0L
        var mehdUnknown = UNKNOWN_64
    }

    /** Длительность в миллисекундах (округление half-up) или null, если не найдена/файл битый. */
    fun parseDurationMs(file: File): Long? {
        if (!file.isFile || file.length() < 8L) return null
        return try {
            RandomAccessFile(file, "r").use { raf ->
                val state = State()
                scan(raf, 0L, raf.length(), 0, state)
                if (state.mehdRaw > 0L && state.movieTimescale > 0L) {
                    val mehdMs = toDurationMs(state.mehdRaw, state.movieTimescale, state.mehdUnknown)
                    if (mehdMs != null && mehdMs > state.bestMs) state.bestMs = mehdMs
                }
                state.bestMs.takeIf { it > 0L }
            }
        } catch (_: Exception) {
            null
        }
    }

    // AOSP SampleTable::setCompositionTimeToSampleParams отклоняет ctts с flags != 0.
    // У X встречается version=0, flags=1. Исправляем только временный MP4 для GIF.
    internal fun normalizeGifInput(file: File) {
        val path = listOf("moov", "trak", "mdia", "minf", "stbl", "ctts")
        RandomAccessFile(file, "rw").use { raf ->
            fun visit(start: Long, end: Long, depth: Int) {
                forEachBox(raf, start, end) { type, payload, limit ->
                    if (type != path[depth]) return@forEachBox
                    if (depth < path.lastIndex) {
                        visit(payload, limit, depth + 1)
                    } else if (limit - payload >= 16L) {
                        raf.seek(payload)
                        if (raf.readInt() == 1 && limit - payload == 8L + 8L * raf.readInt()) {
                            raf.seek(payload + 3)
                            raf.writeByte(0)
                        }
                    }
                }
            }
            visit(0L, raf.length(), 0)
        }
    }

    private fun scan(raf: RandomAccessFile, start: Long, end: Long, depth: Int, state: State) {
        if (depth > MAX_DEPTH) return
        forEachBox(raf, start, end) { type, payload, limit ->
            when {
                type in CONTAINERS -> scan(raf, payload, limit, depth + 1, state)
                type == "mvhd" || type == "mdhd" || type == "mehd" ->
                    readFullBox(raf, type, payload, limit, state)
            }
        }
    }

    private inline fun forEachBox(
        raf: RandomAccessFile, start: Long, end: Long, visit: (String, Long, Long) -> Unit,
    ) {
        var pos = start
        while (end - pos >= 8L) {
            raf.seek(pos)
            val size32 = raf.readInt().toLong() and 0xFFFFFFFFL
            val typeBytes = ByteArray(4)
            if (raf.read(typeBytes) != 4) return
            val type = String(typeBytes, Charsets.ISO_8859_1)

            var headerSize = 8L
            val boxSize: Long = when {
                size32 == 1L -> {
                    if (end - pos < 16L) return
                    val large = raf.readLong()
                    headerSize = 16L
                    if (large < 16L) return
                    large
                }
                size32 == 0L -> end - pos // бокс до конца родителя/файла
                size32 < 8L -> return // битый размер
                else -> size32
            }
            if (boxSize < headerSize || boxSize > end - pos) return

            visit(type, pos + headerSize, pos + boxSize)
            pos += boxSize
        }
    }

    private fun readFullBox(raf: RandomAccessFile, type: String, payloadStart: Long, boxEnd: Long, state: State) {
        val payloadSize = boxEnd - payloadStart
        if (payloadSize < 4L) return
        raf.seek(payloadStart)
        val version = raf.readUnsignedByte()
        raf.skipBytes(3) // flags
        if (type == "mehd") {
            val raw = when (version) {
                0 -> {
                    if (payloadSize - 4L < 4L) return
                    raf.readInt().toLong() and 0xFFFFFFFFL to UNKNOWN_32
                }
                1 -> {
                    if (payloadSize - 4L < 8L) return
                    raf.readLong() to UNKNOWN_64
                }
                else -> return
            }
            if (raw.first > 0L && raw.first != raw.second && raw.first > state.mehdRaw) {
                state.mehdRaw = raw.first
                state.mehdUnknown = raw.second
            }
            return
        }
        // mvhd и mdhd: version/flags, creation, modification, timescale, duration
        val timescale: Long
        val duration: Long
        val unknown: Long
        when (version) {
            0 -> {
                if (payloadSize - 4L < 16L) return
                raf.skipBytes(8)
                timescale = raf.readInt().toLong() and 0xFFFFFFFFL
                duration = raf.readInt().toLong() and 0xFFFFFFFFL
                unknown = UNKNOWN_32
            }
            1 -> {
                if (payloadSize - 4L < 28L) return
                raf.skipBytes(16)
                timescale = raf.readInt().toLong() and 0xFFFFFFFFL
                duration = raf.readLong()
                unknown = UNKNOWN_64
            }
            else -> return
        }
        if (timescale <= 0L) return
        if (type == "mvhd") state.movieTimescale = timescale
        val ms = toDurationMs(duration, timescale, unknown)
        if (ms != null && ms > state.bestMs) state.bestMs = ms
    }

    private fun toDurationMs(duration: Long, timescale: Long, unknown: Long): Long? {
        if (timescale <= 0L || duration <= 0L || duration == unknown) return null
        // (duration * 1000 / timescale) с округлением half-up без переполнения
        val ms = (duration / timescale) * 1000L +
            ((duration % timescale) * 1000L + timescale / 2L) / timescale
        return ms.takeIf { it > 0L }
    }
}
