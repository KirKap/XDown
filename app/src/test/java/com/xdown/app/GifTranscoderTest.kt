package com.xdown.app

import com.xdown.app.data.GifTranscoder
import com.xdown.app.data.SyndicationToken
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GifTranscoderTest {
    @Test fun delaysPreserveTotalDurationEvenAtFrameLimit() {
        for (duration in listOf(1030L, 10000L, 620000L)) {
            val frames = GifTranscoder.frameCount(duration, GifTranscoder.chooseFps(duration))
            assertEquals(duration, (0 until frames).sumOf {
                GifTranscoder.frameDelayMs(duration, frames, it).toLong()
            })
        }
    }

    @Test
    fun fpsAdaptsToDuration() {
        assertEquals(12, GifTranscoder.chooseFps(4_266))
        assertEquals(12, GifTranscoder.chooseFps(10_000))
        assertEquals(10, GifTranscoder.chooseFps(10_001))
        assertEquals(10, GifTranscoder.chooseFps(20_000))
        assertEquals(8, GifTranscoder.chooseFps(20_001))
        // при ровно 40 с 8 fps дали бы 320 кадров > 300, поэтому fps снижается до 7
        assertEquals(7, GifTranscoder.chooseFps(40_000))
        assertEquals(6, GifTranscoder.chooseFps(40_001))
        assertEquals(12, GifTranscoder.chooseFps(0))
    }

    @Test
    fun longVideosReduceFpsToKeepAtMost300FramesWithoutCuttingDuration() {
        assertEquals(5, GifTranscoder.chooseFps(60_000))
        assertEquals(300, GifTranscoder.frameCount(60_000, 5))
        assertEquals(3, GifTranscoder.chooseFps(100_000))
        assertTrue(GifTranscoder.frameCount(100_000, 3) <= 300)
        // длительность сохраняется: кадров/fps ≈ длительности
        assertEquals(300, GifTranscoder.frameCount(100_000, 3))
        assertEquals(1, GifTranscoder.chooseFps(600_000))
        assertEquals(300, GifTranscoder.frameCount(600_000, 1))
    }

    @Test
    fun frameCountFollowsFps() {
        assertEquals(51, GifTranscoder.frameCount(4_266, 12))
        assertEquals(120, GifTranscoder.frameCount(10_000, 12))
        assertEquals(1, GifTranscoder.frameCount(0, 12))
        assertTrue(GifTranscoder.frameCount(20_000, 10) <= 300)
        assertTrue(GifTranscoder.frameCount(40_000, 8) <= 300)
    }

    @Test
    fun frameTimesStayInsideDurationAndMatchRetrieverSchedule() {
        assertEquals(listOf(0L, 117_500L, 235_000L, 352_500L), GifTranscoder.frameTimesUs(470, 4).toList())
        assertEquals(listOf(0L), GifTranscoder.frameTimesUs(0, 1).toList())
        val times = GifTranscoder.frameTimesUs(3_920, GifTranscoder.frameCount(3_920, GifTranscoder.chooseFps(3_920)))
        assertEquals(47, times.size)
        assertEquals(0L, times.first())
        assertTrue(times.last() < 3_920_000L)
        assertEquals(3_920_000L / 47L, times[1])
    }

    @Test
    fun scaleDownToMaxSide480WithoutUpscaling() {        assertEquals(480 to 270, GifTranscoder.scaledSize(1280, 720))
        assertEquals(480 to 270, GifTranscoder.scaledSize(640, 360))
        assertEquals(480 to 480, GifTranscoder.scaledSize(864, 864))
        assertEquals(270 to 480, GifTranscoder.scaledSize(720, 1280))
        assertEquals(480 to 100, GifTranscoder.scaledSize(481, 100))
        // меньшая сторона ≤ 480 — не увеличиваем
        assertEquals(400 to 225, GifTranscoder.scaledSize(400, 225))
        assertEquals(100 to 50, GifTranscoder.scaledSize(100, 50))
        assertEquals(480 to 480, GifTranscoder.scaledSize(480, 480))
    }
}

class SyndicationTokenTest {

    @Test
    fun tokenMatchesJavaScriptFormula() {
        // Значения получены из Node.js: ((Number(id) / 1e15) * Math.PI).toString(36).replace(/0+|\./g, '')
        assertEquals("3tojuiek1l", SyndicationToken.generate("1577719286659006464"))
        assertEquals("2w8tsjq72ob", SyndicationToken.generate("1194562120916045825"))
        assertEquals("6dq1a2xwd93", SyndicationToken.generate("20"))
        assertEquals("3mwe49oefy", SyndicationToken.generate("1500000000000000000"))
        assertEquals("ng9m4sqe3h", SyndicationToken.generate("123456789"))
        assertEquals("2zqic77uqyk", SyndicationToken.generate("1234567890123456789"))
        assertEquals("nxw2pyxqee6", SyndicationToken.generate("9876543210987654321"))
        assertEquals("def2orrzkm", SyndicationToken.generate("42"))
        assertEquals("55xtdvjnvb3", SyndicationToken.generate("2130707892672020823"))
    }

    @Test
    fun tokenForGarbageIsEmpty() {
        assertEquals("", SyndicationToken.generate("abc"))
        assertEquals("", SyndicationToken.generate("0"))
    }
}
