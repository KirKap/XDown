package com.xdown.app

import com.xdown.app.data.GifTranscoder
import com.xdown.app.data.Mp4DurationParser
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class Mp4DurationParserTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun normalizeOnlyReservedCttsFlagInAllSixRealFiles() {
        for (i in 1..6) {
            val file = fixture("$i.mp4")
            val expected = file.readBytes()
            val offset = expected.toString(Charsets.ISO_8859_1).indexOf("ctts") + 4
            require(offset >= 4)
            assertEquals(1, ByteBuffer.wrap(expected).getInt(offset))
            expected[offset + 3] = 0
            val duration = Mp4DurationParser.parseDurationMs(file)
            Mp4DurationParser.normalizeGifInput(file)
            assertArrayEquals(expected, file.readBytes())
            assertEquals(duration, Mp4DurationParser.parseDurationMs(file))
            Mp4DurationParser.normalizeGifInput(file)
            assertArrayEquals(expected, file.readBytes())
        }
    }

    private fun table(header: Int, count: Int = 1) = box("ctts", ByteBuffer.allocate(16)
        .putInt(header).putInt(count).putInt(1).putInt(0).array())

    private fun track(data: ByteArray) = box("trak", box("mdia", box("minf", box("stbl", data))))

    private fun checkUnchanged(data: ByteArray) {
        val file = mp4(data)
        repeat(2) {
            Mp4DurationParser.normalizeGifInput(file)
            assertArrayEquals(data, file.readBytes())
        }
    }

    @Test
    fun ignoreOtherVersionsFlagsInvalidCountsAndEmbeddedBoxes() {
        val tables = table(0, 1) + table(0x01000000, 1) + table(2, 1) + table(1, 2)
        checkUnchanged(box("mdat", table(1)) + box("moov", track(tables)))
    }

    @Test
    fun emptyNonMp4AndMissingCttsAreUntouched() {
        checkUnchanged(byteArrayOf())
        checkUnchanged("not an MP4: ctts".toByteArray() + table(1))
        checkUnchanged(box("ftyp", "isom".toByteArray()) + box("moov", track(box("stts", ByteArray(8)))))
    }

    @Test
    fun truncatedAndMalformedCttsAreUntouched() {
        val valid = table(1)
        for (length in 0 until valid.size) {
            checkUnchanged(box("moov", track(valid.copyOf(length))))
        }
        for (bad in listOf(box("ctts", byteArrayOf(0, 0, 0, 1)), table(1, -1),
            table(1, Int.MAX_VALUE), table(1, 0), table(1).apply { this[3] = 7 })) {
            checkUnchanged(box("moov", track(bad)))
        }
    }

    @Test
    fun normalizeEveryMatchingTableAcrossTracksAndPreserveVersionOne() {
        fun movie(header: Int) = box("moov", track(table(0) + table(header)) +
            track(table(0x01000001) + table(header) + table(header))) + box("mdat", table(1))
        val file = mp4(movie(1))
        repeat(2) {
            Mp4DurationParser.normalizeGifInput(file)
            assertArrayEquals(movie(0), file.readBytes())
        }
    }

    private fun fixture(name: String): File {
        val bytes = requireNotNull(javaClass.classLoader?.getResourceAsStream("gif_probe/$name")) {
            "Нет тестовой фикстуры gif_probe/$name"
        }.use { it.readBytes() }
        return temp.newFile(name).apply { writeBytes(bytes) }
    }

    @Test
    fun realAnimatedGifFilesFromTweetHaveExpectedDuration() {
        // Пост X 2135726431741112459: MediaMetadataRetriever на устройстве вернул 0,
        // но длительность лежит в moov/mvhd и moov/trak/mdia/mdhd (timescale = 100).
        val expected = mapOf(
            "1.mp4" to 470L,
            "2.mp4" to 950L,
            "3.mp4" to 3920L,
            "4.mp4" to 3100L,
            "5.mp4" to 930L,
            "6.mp4" to 520L,
        )
        for ((name, ms) in expected) {
            assertEquals("Длительность $name", ms, Mp4DurationParser.parseDurationMs(fixture(name)))
        }
    }

    @Test
    fun resolveDurationPrefersRetrieverThenExtractorThenBoxes() {
        val file = fixture("3.mp4")

        assertEquals(1234L, GifTranscoder.resolveDurationMs(1234L, 777L, file))
        assertEquals(777L, GifTranscoder.resolveDurationMs(0L, 777L, file))
        assertEquals(777L, GifTranscoder.resolveDurationMs(null, 777L, file))
        assertEquals(3920L, GifTranscoder.resolveDurationMs(0L, 0L, file))
        assertEquals(3920L, GifTranscoder.resolveDurationMs(null, null, file))
        assertEquals(3920L, GifTranscoder.resolveDurationMs(-1L, -5L, file))
    }

    @Test
    fun version1MovieHeaderUses64BitFields() {
        val payload = ByteArrayOutputStream().apply {
            write(ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(0x01000000).array())
            write(ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putLong(0L).array())
            write(ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putLong(0L).array())
            write(ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(600).array())
            write(ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putLong(90_000L).array())
        }.toByteArray()
        val file = mp4(box("moov", box("mvhd", payload)))
        assertEquals(150_000L, Mp4DurationParser.parseDurationMs(file))
    }

    @Test
    fun version1TrackHeaderIsUsedWhenMovieHeaderDurationIsZero() {
        val mdhd = ByteArrayOutputStream().apply {
            write(ByteBuffer.allocate(4).putInt(0x01000000).array())
            write(ByteArray(16))
            write(ByteBuffer.allocate(4).putInt(1000).array())
            write(ByteBuffer.allocate(8).putLong(2500L).array())
        }.toByteArray()
        val mvhd = fullBoxHeaderZero() + ByteBuffer.allocate(16).putInt(1000).putInt(0).array()
        val file = mp4(box("moov", box("mvhd", mvhd) + box("trak", box("mdia", box("mdhd", mdhd)))))
        assertEquals(2500L, Mp4DurationParser.parseDurationMs(file))
    }

    @Test
    fun fragmentedMovieUsesMehdAndMovieTimescale() {
        val mvhd = fullBoxHeaderZero() +
            ByteBuffer.allocate(8).array() +
            ByteBuffer.allocate(4).putInt(1000).array() +
            ByteBuffer.allocate(4).putInt(0).array()
        val mehd = fullBoxHeaderZero() + ByteBuffer.allocate(4).putInt(1750).array()
        val file = mp4(box("moov", box("mvhd", mvhd) + box("mvex", box("mehd", mehd))))
        assertEquals(1750L, Mp4DurationParser.parseDurationMs(file))
    }

    @Test
    fun corruptedOrTruncatedFileReturnsNull() {
        assertNull(Mp4DurationParser.parseDurationMs(temp.newFile("empty.mp4")))
        assertNull(Mp4DurationParser.parseDurationMs(temp.newFile("junk.mp4").apply { writeBytes(ByteArray(64) { 0x7F }) }))
        assertNull(Mp4DurationParser.parseDurationMs(temp.newFile("truncated.mp4").apply { writeBytes(byteArrayOf(0, 0, 0, 20, 'm'.code.toByte(), 'o'.code.toByte(), 'o'.code.toByte(), 'v'.code.toByte())) }))
        assertNull(Mp4DurationParser.parseDurationMs(temp.newFile("nomovie.mp4").apply {
            writeBytes(box("ftyp", "isom".toByteArray()) + box("mdat", ByteArray(32)))
        }))
    }

    private fun fullBoxHeaderZero(): ByteArray = ByteArray(4)

    private fun mp4(vararg boxes: ByteArray): File =
        temp.newFile("synthetic-${System.nanoTime()}.mp4").apply { writeBytes(boxes.fold(ByteArray(0)) { acc, b -> acc + b }) }

    private fun box(type: String, payload: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(ByteBuffer.allocate(4).putInt(8 + payload.size).array())
        out.write(type.toByteArray(Charsets.ISO_8859_1))
        out.write(payload)
        return out.toByteArray()
    }
}
