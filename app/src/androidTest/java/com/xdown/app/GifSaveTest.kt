package com.xdown.app

import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import com.xdown.app.data.GifTranscoder
import com.xdown.app.data.MediaCodecGifTranscoder
import com.xdown.app.data.MediaStoreSaver
import com.xdown.app.data.Mp4DurationParser
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class GifSaveTest {
    @Test fun saveAllSixAnimations() = verify(codecOnly = false)
    @Test fun decodeAllSixWithMediaCodec() = verify(codecOnly = true)

    private fun verify(codecOnly: Boolean) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val resolver = context.contentResolver
        for (i in 1..6) {
            val mp4 = File(context.cacheDir, "probe-$i.mp4")
            val gif = File(context.cacheDir, "probe-$i.gif")
            try {
                instrumentation.context.assets.open("$i.mp4").use { input ->
                    mp4.outputStream().use { input.copyTo(it) }
                }
                if (codecOnly) {
                    Mp4DurationParser.normalizeGifInput(mp4)
                    val duration = requireNotNull(Mp4DurationParser.parseDurationMs(mp4))
                    MediaCodecGifTranscoder.encode(mp4, gif, duration) {}
                } else {
                    GifTranscoder.encode(mp4, gif) {}
                }
                val saved = MediaStoreSaver.save(context, gif, gif.name, "image/gif", false)
                try {
                    val drawable = ImageDecoder.decodeDrawable(ImageDecoder.createSource(resolver, saved.uri))
                    assertTrue("probe $i", drawable is AnimatedImageDrawable)
                    Log.i("GifSaveTest", "probe=$i codecOnly=$codecOnly bytes=${saved.sizeBytes}")
                } finally {
                    resolver.delete(saved.uri, null, null)
                }
            } finally {
                gif.delete()
                mp4.delete()
            }
        }
    }
}
