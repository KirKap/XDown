package com.xdown.app

import com.xdown.app.data.*
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LiveXTest {
    @get:Rule val folder = TemporaryFolder(java.io.File("build"))

    private fun verifyGifCopy(original: java.io.File) {
        val before = original.readBytes()
        val duration = requireNotNull(Mp4DurationParser.parseDurationMs(original))
        val copy = original.copyTo(folder.newFile(), overwrite = true)
        val expected = before.clone()
        val ctts = before.toString(Charsets.ISO_8859_1).indexOf("ctts")
        val header = if (ctts >= 0) java.nio.ByteBuffer.wrap(before).getInt(ctts + 4) else null
        if (header == 1) expected[ctts + 7] = 0
        repeat(2) {
            Mp4DurationParser.normalizeGifInput(copy)
            assertArrayEquals(expected, copy.readBytes())
            assertEquals(duration, Mp4DurationParser.parseDurationMs(copy))
        }
        assertArrayEquals(before, original.readBytes())
        println("${original.name}: ctts=$header durationMs=$duration changedBytes=${before.indices.count { before[it] != expected[it] }}")
    }

    @Test fun gifTiming() {
        val id = "2135726431741112459"
        val api = XApiClient(XApiClient.defaultHttpClient().newBuilder().addInterceptor { chain ->
            val response = chain.proceed(chain.request())
            println("${chain.request().url.host}: ${response.code}")
            response
        }.build())
        val post = api.fetchTweet(id, "https://x.com/buguoruci12138/status/$id")
        println("${post.authorHandle}: ${post.media.size} media")
        require(post.media.isNotEmpty())
        val downloader = MediaDownloader()
        val dir = java.io.File("build/gif-probe").apply { mkdirs() }
        val expectedMs = listOf(470L, 950L, 3920L, 3100L, 930L, 520L)
        assertEquals("Число GIF в посте", expectedMs.size, post.media.size)
        post.media.forEachIndexed { i, media ->
            println("${i+1} ${media.type} ${media.id} ${media.width}x${media.height} ms=${media.durationMs} " +
                media.variants.joinToString { "${it.url.substringBefore('?')} (${it.bitrate})" })
            assertEquals(MediaType.GIF, media.type)
            // В JSON X duration_millis у animated_gif отсутствует; длительность должна читаться из MP4.
            assertNull(media.durationMs)
            val variant = requireNotNull(TweetParser.selectVariant(media, Quality.BEST))
            val file = java.io.File(dir, "${i+1}.mp4")
            downloader.download(variant.url, file) { _, _ -> }
            val parsedMs = Mp4DurationParser.parseDurationMs(file)
            println("bytes=${file.length()} parsedDurationMs=$parsedMs expectedMs=${expectedMs[i]}")
            assertEquals("Длительность ${i+1}.mp4", expectedMs[i], parsedMs)
            verifyGifCopy(file)
            assertTrue("MP4 должен иметь сигнатуру ftyp", file.readBytes().copyOfRange(4, 8).toString(Charsets.ISO_8859_1) == "ftyp")
        }
    }

    @Test fun publicPosts() {
        val api = XApiClient()
        val downloader = MediaDownloader()
        fun verify(id: String, count: Int, type: MediaType, bytes: Long) {
            val post = api.fetchTweet(id, "https://x.com/i/status/$id")
            assertEquals(count, post.media.size)
            assertEquals(setOf(type), post.media.map { it.type }.toSet())
            val variant = requireNotNull(TweetParser.selectVariant(post.media.first(), Quality.BEST))
            if (type == MediaType.VIDEO) {
                assertEquals(1280, variant.width)
                assertEquals(720, variant.height)
                assertEquals(2176000, variant.bitrate)
            } else {
                val gif = post.media.single()
                assertEquals("2130707866998784000", gif.id)
                assertEquals(864 to 864, gif.width to gif.height)
                assertEquals(null, gif.durationMs)
            }
            val file = folder.newFile("$id.mp4")
            downloader.download(variant.url, file) { _, _ -> }
            assertEquals(bytes, file.length())
            if (type == MediaType.GIF) verifyGifCopy(file)
            assertEquals("ftyp", file.inputStream().use { it.readNBytes(8) }.decodeToString(4, 8))
            println("$id ${post.authorHandle}: $count $type, $bytes bytes, ftyp")
        }
        verify("1577719286659006464", 4, MediaType.VIDEO, 364454)
        verify("2130707892672020823", 1, MediaType.GIF, 204120)
    }
}
