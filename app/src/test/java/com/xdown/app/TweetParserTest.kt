package com.xdown.app

import com.xdown.app.data.ErrorCode
import com.xdown.app.data.MediaItem
import com.xdown.app.data.MediaType
import com.xdown.app.data.OutputFormat
import com.xdown.app.data.ParsedPost
import com.xdown.app.data.Quality
import com.xdown.app.data.TweetParser
import com.xdown.app.data.TweetUnavailableException
import com.xdown.app.data.VideoVariant
import com.xdown.app.data.XDownException
import com.xdown.app.data.buildFileName
import com.xdown.app.data.buildTasks
import com.xdown.app.data.errorCodeOf
import com.xdown.app.data.imageExtensionFromUrl
import com.xdown.app.data.imageMimeTypeFromUrl
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class TweetParserTest {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private fun fixture(name: String): String =
        javaClass.classLoader!!.getResource(name)!!.readText()

    private fun parseFixture(name: String, id: String = "1577719286659006464"): ParsedPost =
        TweetParser.parseGraphql(json.parseToJsonElement(fixture(name)), id, "https://x.com/i/status/$id")

    // ----------------------------------------------------- Реальные фикстуры X

    @Test
    fun sampleMultiHasFourVideosAndAuthor() {
        val post = parseFixture("sample_multi.json")
        assertEquals("1577719286659006464", post.tweetId)
        assertEquals("Ultima", post.authorName)
        assertEquals("UltimaShadowX", post.authorHandle)
        assertTrue(post.authorAvatarUrl!!.contains("_400x400"))
        assertTrue(post.text.startsWith("Test"))
        assertEquals(4, post.media.size)
        assertTrue(post.media.all { it.type == MediaType.VIDEO })
        assertEquals(
            listOf("1577719236209922048", "1577719236201414657", "1577719236209872897", "1577719236214022144"),
            post.media.map { it.id },
        )

        val first = post.media.first()
        assertEquals(4266L, first.durationMs)
        assertEquals(1280, first.width)
        assertEquals(720, first.height)
        assertEquals(3, first.variants.size) // HLS отфильтрован
        assertTrue(first.variants.all { it.url.endsWith(".mp4?tag=12") })
        assertEquals("https://pbs.twimg.com/ext_tw_video_thumb/1577719236209922048/pu/img/_3it9Ld7aLBKLEOF.jpg", first.previewUrl)
        assertEquals("0:04", first.durationLabel())

        val best = TweetParser.selectVariant(first, Quality.BEST)!!
        assertEquals(2176000, best.bitrate)
        assertEquals("https://video.twimg.com/ext_tw_video/1577719236209922048/pu/vid/1280x720/-vn5a15qiFtZbg9q.mp4?tag=12", best.url)
        assertEquals(1280, best.width)
        assertEquals(720, best.height)

        // 720p: лучший из вариантов с высотой ≤ 720 — это 1280x720 (2 176 000)
        assertEquals(2176000, TweetParser.selectVariant(first, Quality.P720)!!.bitrate)
        assertEquals(1280, TweetParser.selectVariant(first, Quality.P720)!!.width)
        // 480p: подходят 480x270 (256k) и 640x360 (832k), лучший — 640x360
        assertEquals(832000, TweetParser.selectVariant(first, Quality.P480)!!.bitrate)
        assertEquals(640, TweetParser.selectVariant(first, Quality.P480)!!.width)
    }

    @Test
    fun gqlOkHasTwoPhotos() {
        val post = parseFixture("gql_ok.json", "1194562120916045825")
        assertEquals("WYATT 6", post.authorName)
        assertEquals("Windham6", post.authorHandle)
        assertTrue(post.text.startsWith("I saw you"))
        assertEquals(listOf("1194562114410762241", "1194562114410754048"), post.media.map { it.id })
        assertTrue(post.media.all { it.type == MediaType.IMAGE })
        val first = post.media[0]
        assertEquals(600, first.width)
        assertEquals(338, first.height)
        assertNull(first.durationMs)
        assertEquals("https://pbs.twimg.com/media/EJPv6fuX0AEIlhe.jpg?name=large", first.previewUrl)
        val variant = first.variants.single()
        assertEquals("https://pbs.twimg.com/media/EJPv6fuX0AEIlhe.jpg?name=orig", variant.url)
        assertEquals(600, variant.width)
        assertEquals(338, variant.height)
        assertEquals(300, post.media[1].height)
        assertEquals("https://pbs.twimg.com/media/EJPv6fuXsAASigP.jpg?name=orig", post.media[1].variants.single().url)
    }

    @Test
    fun sampleGifIsSingleAnimatedGifWithoutDuration() {
        val post = parseFixture("sample_gif.json", "2130707892672020823")
        assertEquals("NASA Earth", post.authorName)
        assertEquals("NASAEarth", post.authorHandle)
        assertEquals(1, post.media.size)
        val media = post.media.single()
        assertEquals("2130707866998784000", media.id)
        assertEquals(MediaType.GIF, media.type)
        assertNull(media.durationMs)
        assertEquals(864, media.width)
        assertEquals(864, media.height)
        assertEquals("https://pbs.twimg.com/tweet_video_thumb/HZHLhByXwAA5ufz.jpg", media.previewUrl)
        assertEquals(1, media.variants.size)
        val variant = media.variants.single()
        assertEquals(0, variant.bitrate)
        assertEquals("https://video.twimg.com/tweet_video/HZHLhByXwAA5ufz.mp4", variant.url)
        assertNull(variant.width)
        assertNull(media.durationLabel())
        // Единственный вариант с bitrate=0 выбирается для любого качества
        assertEquals(variant, TweetParser.selectVariant(media, Quality.BEST))
        assertEquals(variant, TweetParser.selectVariant(media, Quality.P720))
        assertEquals(variant, TweetParser.selectVariant(media, Quality.P480))
    }

    // ------------------------------------------------------ Синтетические JSON

    @Test
    fun visibilityResultsUnwrappedAndVariantsParsed() {
        val raw = """
            {"data":{"tweetResult":{"result":{"__typename":"TweetWithVisibilityResults","tweet":{
              "__typename":"Tweet",
              "core":{"user_results":{"result":{"legacy":{"name":"Hidden","screen_name":"hidden","profile_image_url_https":"https://pbs.twimg.com/p_normal.jpg"}}}},
              "legacy":{"full_text":"Sensitive but visible","extended_entities":{"media":[
                {"id_str":"7","type":"video","media_url_https":"https://pbs.twimg.com/t.jpg",
                 "video_info":{"duration_millis":1200,"variants":[{"content_type":"video/mp4","bitrate":500000,"url":"https://video.twimg.com/vid/640x360/z.mp4"}]}}
              ]}}
            }}}}}
        """.trimIndent()
        val post = TweetParser.parseGraphql(json.parseToJsonElement(raw), "777", "https://x.com/i/status/777")
        assertEquals("Hidden", post.authorName)
        assertEquals("hidden", post.authorHandle)
        assertEquals("https://pbs.twimg.com/p_400x400.jpg", post.authorAvatarUrl)
        assertEquals("Sensitive but visible", post.text)
        assertEquals(1, post.media.size)
        assertEquals(640, post.media[0].width)
        assertEquals(360, post.media[0].height)
        assertEquals(1200L, post.media[0].durationMs)
    }

    @Test
    fun unavailableTombstoneAndBrokenResponsesGiveClearCodes() {
        val unavailable = """{"data":{"tweetResult":{"result":{"__typename":"TweetUnavailable"}}}}"""
        val e1 = assertThrows(XDownException::class.java) {
            TweetParser.parseGraphql(json.parseToJsonElement(unavailable), "1", "")
        }
        assertTrue(e1 is TweetUnavailableException)
        assertEquals(ErrorCode.TWEET_UNAVAILABLE, e1.code)

        val tombstone = """{"data":{"tweetResult":{"result":{"__typename":"TweetTombstone","tombstone":{"text":{"text":"Age-restricted"}}}}}}"""
        val e2 = assertThrows(XDownException::class.java) {
            TweetParser.parseGraphql(json.parseToJsonElement(tombstone), "1", "")
        }
        assertEquals(ErrorCode.TWEET_UNAVAILABLE, e2.code)

        val noLegacy = """{"data":{"tweetResult":{"result":{"__typename":"Tweet","rest_id":"1"}}}}"""
        val e3 = assertThrows(XDownException::class.java) {
            TweetParser.parseGraphql(json.parseToJsonElement(noLegacy), "1", "")
        }
        assertEquals(ErrorCode.TWEET_UNAVAILABLE, e3.code)

        val noTweet = """{"data":{}}"""
        val e4 = assertThrows(XDownException::class.java) {
            TweetParser.parseGraphql(json.parseToJsonElement(noTweet), "1", "")
        }
        assertEquals(ErrorCode.TWEET_LOOKUP_FAILED, e4.code)

        val nullResult = """{"data":{"tweetResult":{"result":null}}}"""
        val e5 = assertThrows(XDownException::class.java) {
            TweetParser.parseGraphql(json.parseToJsonElement(nullResult), "1", "")
        }
        assertEquals(ErrorCode.TWEET_UNAVAILABLE, e5.code)
    }

    @Test
    fun retweetIsUnwrappedToOriginalTweet() {
        val raw = """
            {"data":{"tweetResult":{"result":{
              "__typename":"Tweet",
              "core":{"user_results":{"result":{"legacy":{"name":"Repeater","screen_name":"repeater"}}}},
              "legacy":{
                "full_text":"RT @orig: hello",
                "retweeted_status_result":{"result":{
                  "__typename":"Tweet",
                  "core":{"user_results":{"result":{"legacy":{"name":"Original","screen_name":"orig","profile_image_url_https":"https://pbs.twimg.com/o.jpg"}}}},
                  "legacy":{"full_text":"Original text","extended_entities":{"media":[
                    {"id_str":"9","type":"video","video_info":{"duration_millis":2000,"variants":[{"content_type":"video/mp4","bitrate":1000,"url":"https://video.twimg.com/vid/320x180/o.mp4"}]}}
                  ]}}
                }}
              }
            }}}}
        """.trimIndent()
        val post = TweetParser.parseGraphql(json.parseToJsonElement(raw), "99", "")
        assertEquals("Original", post.authorName)
        assertEquals("orig", post.authorHandle)
        assertEquals("Original text", post.text)
        assertEquals(1, post.media.size)
        assertEquals("9", post.media[0].id)
    }

    @Test
    fun noteTweetTextAndNewAuthorCoreAreUsed() {
        val raw = """
            {"data":{"tweetResult":{"result":{"__typename":"Tweet",
              "core":{"user_results":{"result":{"core":{"name":"New Shape","screen_name":"newshape","avatar_url":"https://pbs.twimg.com/a_normal.jpg"}}}},
              "note_tweet":{"note_tweet_results":{"result":{"text":"Long note text"}}},
              "legacy":{"full_text":"Short truncated…","entities":{"media":[]}}
            }}}}
        """.trimIndent()
        val post = TweetParser.parseGraphql(json.parseToJsonElement(raw), "5", "")
        assertEquals("New Shape", post.authorName)
        assertEquals("newshape", post.authorHandle)
        assertEquals("https://pbs.twimg.com/a_400x400.jpg", post.authorAvatarUrl)
        assertEquals("Long note text", post.text)
        assertTrue(post.media.isEmpty())
    }

    @Test
    fun syntheticPostWithSeveralMediaKeepsOnlyVideosAndGifsWithMp4() {
        val raw = """
            {"data":{"tweetResult":{"result":{"__typename":"Tweet",
              "core":{"user_results":{"result":{"legacy":{"name":"Mixed","screen_name":"mixed"}}}},
              "legacy":{"full_text":"Mixed media","extended_entities":{"media":[
                {"id_str":"100","type":"video","media_url_https":"https://pbs.twimg.com/v.jpg",
                 "original_info":{"width":1280,"height":720},
                 "video_info":{"duration_millis":5000,"variants":[
                   {"content_type":"application/x-mpegURL","url":"https://video.twimg.com/x.m3u8"},
                   {"content_type":"video/mp4","bitrate":256000,"url":"https://video.twimg.com/vid/480x270/a.mp4"},
                   {"content_type":"video/mp4","bitrate":2176000,"url":"https://video.twimg.com/vid/1280x720/b.mp4"}]}},
                {"id_str":"101","type":"animated_gif","media_url_https":"https://pbs.twimg.com/g.jpg",
                 "original_info":{"width":864,"height":864},
                 "video_info":{"variants":[{"content_type":"video/mp4","bitrate":0,"url":"https://video.twimg.com/tweet_video/g.mp4"}]}},
                {"id_str":"102","type":"photo","media_url_https":"https://pbs.twimg.com/p.jpg"},
                {"id_str":"103","type":"video","media_url_https":"https://pbs.twimg.com/n.jpg",
                 "video_info":{"duration_millis":1000,"variants":[{"content_type":"application/x-mpegURL","url":"https://video.twimg.com/only.m3u8"}]}},
                {"id_str":"104","type":"video","media_url_https":"https://pbs.twimg.com/v2.jpg",
                 "video_info":{"duration_millis":3000,"variants":[{"content_type":"video/mp4","bitrate":832000,"url":"https://video.twimg.com/ext_tw_video/1/pu/vid/640x360/c.mp4"}]}}
              ]}}
            }}}}
        """.trimIndent()
        val post = TweetParser.parseGraphql(json.parseToJsonElement(raw), "10", "")
        assertEquals(listOf("100", "101", "102", "104"), post.media.map { it.id })
        assertEquals(listOf(MediaType.VIDEO, MediaType.GIF, MediaType.IMAGE, MediaType.VIDEO), post.media.map { it.type })
        assertEquals(2, post.media[0].variants.size)
        assertEquals(listOf(256000, 2176000), post.media[0].variants.map { it.bitrate })
        assertEquals(864, post.media[1].width)
        assertNull(post.media[1].durationMs)
        assertEquals("https://pbs.twimg.com/p.jpg?name=orig", post.media[2].variants.single().url)
        assertEquals("https://pbs.twimg.com/p.jpg?name=large", post.media[2].previewUrl)
        assertEquals(640, post.media[3].width)
        assertEquals(360, post.media[3].height)
        assertEquals(3000L, post.media[3].durationMs)
    }
    @Test
    fun postWithSeveralPhotosKeepsOrderAndResolutions() {
        val raw = """
            {"data":{"tweetResult":{"result":{"__typename":"Tweet",
              "core":{"user_results":{"result":{"legacy":{"name":"Photos","screen_name":"photos"}}}},
              "legacy":{"full_text":"Two photos","extended_entities":{"media":[
                {"id_str":"201","type":"photo","media_url_https":"https://pbs.twimg.com/media/a.jpg",
                 "original_info":{"width":1200,"height":800}},
                {"id_str":"202","type":"photo","media_url_https":"https://pbs.twimg.com/media/b.png?format=png",
                 "original_info":{"width":640,"height":960}},
                {"id_str":"203","type":"photo","media_url_https":"http://pbs.twimg.com/media/c.jpg",
                 "sizes":{"large":{"w":1080,"h":1080}}}
              ]}}
            }}}}
        """.trimIndent()
        val post = TweetParser.parseGraphql(json.parseToJsonElement(raw), "20", "")
        assertEquals(listOf("201", "202", "203"), post.media.map { it.id })
        assertTrue(post.media.all { it.type == MediaType.IMAGE })
        assertEquals(listOf(1200, 640, 1080), post.media.map { it.width })
        assertEquals(listOf(800, 960, 1080), post.media.map { it.height })
        assertEquals(
            "https://pbs.twimg.com/media/b.png?format=png&name=orig",
            post.media[1].variants.single().url,
        )
        assertEquals("https://pbs.twimg.com/media/c.jpg?name=orig", post.media[2].variants.single().url)
        assertEquals("png", imageExtensionFromUrl(post.media[1].variants.single().url))
        assertEquals("image/png", imageMimeTypeFromUrl(post.media[1].variants.single().url))
        assertEquals("jpg", imageExtensionFromUrl(post.media[2].variants.single().url))
        assertEquals("image/jpeg", imageMimeTypeFromUrl(post.media[2].variants.single().url))
        assertEquals("webp", imageExtensionFromUrl("https://pbs.twimg.com/media/x.jpg?format=webp&name=orig"))
    }

    @Test
    fun entitiesMediaUsedWhenNoExtendedEntities() {
        val raw = """
            {"data":{"tweetResult":{"result":{"__typename":"Tweet",
              "core":{"user_results":{"result":{"legacy":{"name":"A","screen_name":"a"}}}},
              "legacy":{"full_text":"Only entities","entities":{"media":[
                {"id_str":"1","type":"video","video_info":{"duration_millis":1500,"variants":[{"content_type":"video/mp4","bitrate":100,"url":"https://video.twimg.com/vid/320x180/e.mp4"}]}}
              ]}}
            }}}}
        """.trimIndent()
        val post = TweetParser.parseGraphql(json.parseToJsonElement(raw), "11", "")
        assertEquals(1, post.media.size)
        assertEquals(320, post.media[0].width)
        assertEquals("https://x.com/i/status/11", post.canonicalUrl)
    }

    @Test
    fun syndicationResponseParsedWithFallbackIds() {
        val raw = """
            {"__typename":"Tweet","id_str":"555","text":"Syndicated text",
             "user":{"name":"Synd User","screen_name":"synd","profile_image_url_https":"https://pbs.twimg.com/s_normal.jpg"},
             "mediaDetails":[
               {"type":"video","media_url_https":"https://pbs.twimg.com/p.jpg",
                "video_info":{"duration_millis":4000,"variants":[
                  {"content_type":"video/mp4","bitrate":832000,"url":"https://video.twimg.com/vid/640x360/s.mp4"},
                  {"content_type":"application/x-mpegURL","url":"https://video.twimg.com/s.m3u8"}]}},
               {"type":"animated_gif","media_url_https":"https://pbs.twimg.com/g.jpg",
                "video_info":{"variants":[{"content_type":"video/mp4","bitrate":0,"url":"https://video.twimg.com/tweet_video/sg.mp4"}]}},
               {"type":"photo","media_url_https":"https://pbs.twimg.com/ph.jpg"}
             ]}
        """.trimIndent()
        val post = TweetParser.parseSyndication(json.parseToJsonElement(raw), "555", "https://x.com/i/status/555")
        assertEquals("Synd User", post.authorName)
        assertEquals("synd", post.authorHandle)
        assertEquals("https://pbs.twimg.com/s_400x400.jpg", post.authorAvatarUrl)
        assertEquals("Syndicated text", post.text)
        assertEquals(listOf("m1", "m2", "m3"), post.media.map { it.id })
        assertEquals(4000L, post.media[0].durationMs)
        assertEquals(640, post.media[0].width)
        assertEquals(360, post.media[0].height)
        assertEquals(MediaType.GIF, post.media[1].type)
        assertNull(post.media[1].durationMs)
        assertEquals(MediaType.IMAGE, post.media[2].type)
        assertEquals("https://pbs.twimg.com/ph.jpg?name=orig", post.media[2].variants.single().url)

        val tombstone = """{"__typename":"TweetTombstone"}"""
        val e = assertThrows(XDownException::class.java) {
            TweetParser.parseSyndication(json.parseToJsonElement(tombstone), "1", "")
        }
        assertEquals(ErrorCode.TWEET_UNAVAILABLE, e.code)

        val empty = assertThrows(XDownException::class.java) {
            TweetParser.parseSyndication(json.parseToJsonElement("{}"), "1", "")
        }
        assertNotNull(empty)
        assertTrue(empty is XDownException)
    }

    // ---------------------------------------------------------- Выбор качества

    private fun mediaWith(vararg variants: VideoVariant) = MediaItem(
        id = "m",
        type = MediaType.VIDEO,
        variants = variants.toList(),
    )

    @Test
    fun qualityBestPicksHighestBitrate() {
        val media = mediaWith(
            VideoVariant("https://v/480x270/a.mp4", 256_000, 480, 270),
            VideoVariant("https://v/640x360/b.mp4", 832_000, 640, 360),
            VideoVariant("https://v/1280x720/c.mp4", 2_176_000, 1280, 720),
            VideoVariant("https://v/1920x1080/d.mp4", 5_000_000, 1920, 1080),
        )
        assertEquals(5_000_000, TweetParser.selectVariant(media, Quality.BEST)!!.bitrate)
    }

    @Test
    fun quality720And480PickBestFittingHeight() {
        val media = mediaWith(
            VideoVariant("https://v/320x180/a.mp4", 200_000, 320, 180),
            VideoVariant("https://v/480x270/b.mp4", 256_000, 480, 270),
            VideoVariant("https://v/640x360/c.mp4", 832_000, 640, 360),
            VideoVariant("https://v/1280x720/d.mp4", 2_176_000, 1280, 720),
            VideoVariant("https://v/1920x1080/e.mp4", 5_000_000, 1920, 1080),
        )
        assertEquals(2_176_000, TweetParser.selectVariant(media, Quality.P720)!!.bitrate)
        assertEquals(832_000, TweetParser.selectVariant(media, Quality.P480)!!.bitrate)
        assertEquals(360, TweetParser.selectVariant(media, Quality.P480)!!.height)
    }

    @Test
    fun qualityFallsBackToSmallestHeightWhenNothingFits() {
        val media = mediaWith(
            VideoVariant("https://v/1280x720/a.mp4", 2_176_000, 1280, 720),
            VideoVariant("https://v/1920x1080/b.mp4", 5_000_000, 1920, 1080),
        )
        val p480 = TweetParser.selectVariant(media, Quality.P480)!!
        assertEquals(720, p480.height)
        val p720 = TweetParser.selectVariant(media, Quality.P720)!!
        assertEquals(720, p720.height)
    }

    @Test
    fun qualityUsesBitrateRuleWhenDimensionsUnknown() {
        val variants = arrayOf(
            VideoVariant("https://v/1.mp4", 800_000),
            VideoVariant("https://v/2.mp4", 1_500_000),
            VideoVariant("https://v/3.mp4", 3_000_000),
            VideoVariant("https://v/4.mp4", 5_000_000),
        )
        val media = mediaWith(*variants)
        assertEquals(5_000_000, TweetParser.selectVariant(media, Quality.BEST)!!.bitrate)
        assertEquals(5_000_000, TweetParser.selectVariant(media, Quality.P720)!!.bitrate)
        assertEquals(800_000, TweetParser.selectVariant(media, Quality.P480)!!.bitrate)

        val onlyHigh = mediaWith(
            VideoVariant("https://v/a.mp4", 2_000_000),
            VideoVariant("https://v/b.mp4", 4_000_000),
        )
        assertEquals(2_000_000, TweetParser.selectVariant(onlyHigh, Quality.P480)!!.bitrate)
        assertEquals(4_000_000, TweetParser.selectVariant(onlyHigh, Quality.P720)!!.bitrate)

        val onlyLow = mediaWith(VideoVariant("https://v/low.mp4", 700_000))
        assertEquals(700_000, TweetParser.selectVariant(onlyLow, Quality.P720)!!.bitrate)
        assertEquals(700_000, TweetParser.selectVariant(onlyLow, Quality.P480)!!.bitrate)
    }

    @Test
    fun emptyVariantsGiveNullAndGifZeroBitrateStillSelected() {
        assertNull(TweetParser.selectVariant(MediaItem(id = "x", type = MediaType.VIDEO), Quality.BEST))
        val gif = MediaItem(
            id = "g",
            type = MediaType.GIF,
            variants = listOf(VideoVariant("https://video.twimg.com/tweet_video/g.mp4", 0)),
        )
        assertEquals("https://video.twimg.com/tweet_video/g.mp4", TweetParser.selectVariant(gif, Quality.BEST)!!.url)
    }

    @Test
    fun dimensionsParsedFromVariantUrl() {
        assertEquals(1280 to 720, TweetParser.parseDimensions("https://video.twimg.com/ext_tw_video/1/pu/vid/1280x720/abc.mp4?tag=12"))
        assertNull(TweetParser.parseDimensions("https://video.twimg.com/tweet_video/HZH.mp4"))
        assertNull(TweetParser.parseDimensions(null))
    }

    // ------------------------------------------------------- Имена файлов и задачи

    @Test
    fun fileNameGeneratedAndSanitized() {
        assertEquals(
            "UltimaShadowX_1577719286659006464_1577719236209922048_1.mp4",
            buildFileName("UltimaShadowX", "1577719286659006464", "1577719236209922048", 1, "mp4"),
        )
        assertEquals(
            "NASAEarth_2130707892672020823_2130707866998784000_2.gif",
            buildFileName("NASAEarth", "2130707892672020823", "2130707866998784000", 2, "gif"),
        )
        // Недопустимые символы заменяются, регистр/подчёркивания сохраняются
        assertEquals(
            "bad_handle_123_456_3.gif",
            buildFileName("bad handle/!?", "12a3", "45-6", 3, "GIF"),
        )
        assertEquals(
            "x_0_media_1.mp4",
            buildFileName("", "", "", 0, "mp4"),
        )
        val long = buildFileName("a".repeat(80), "1", "2", 1, "mp4")
        assertEquals("a".repeat(30) + "_1_2_1.mp4", long)
    }

    @Test
    fun buildTasksCreatesOneTaskPerSelectedMediaWithPredictableIds() {
        val post = parseFixture("sample_multi.json")
        val gifPost = parseFixture("sample_gif.json", "2130707892672020823")
        val selected = post.media.take(2).map { it.id }.toSet()
        val tasks = buildTasks(post, selected, Quality.P720, OutputFormat.GIF)
        assertEquals(2, tasks.size)
        assertEquals(listOf(1, 2), tasks.map { it.index })
        assertEquals(listOf("1577719236209922048", "1577719236201414657"), tasks.map { it.mediaId })
        assertTrue(tasks.all { it.quality == Quality.P720 && it.format == OutputFormat.GIF && it.outputIsGif })
        assertTrue(tasks.all { it.extension == "gif" && it.mimeType == "image/gif" })
        assertEquals("1577719286659006464_1577719236209922048_P720_GIF", tasks[0].id)
        assertEquals(
            "UltimaShadowX_1577719286659006464_1577719236209922048_1.gif",
            tasks[0].plannedFileName,
        )
        assertTrue(tasks.all { it.status == com.xdown.app.data.TaskStatus.QUEUED && it.progress == 0 })

        val originalTask = buildTasks(gifPost, setOf(gifPost.media[0].id), Quality.BEST, OutputFormat.ORIGINAL).single()
        assertTrue(originalTask.outputIsGif)
        assertEquals("gif", originalTask.extension)
        assertEquals("image/gif", originalTask.mimeType)
        assertEquals("NASAEarth_2130707892672020823_2130707866998784000_1.gif", originalTask.plannedFileName)

        val videoOriginal = buildTasks(post, setOf(post.media[0].id), Quality.BEST, OutputFormat.ORIGINAL).single()
        assertFalse(videoOriginal.outputIsGif)
        assertEquals("mp4", videoOriginal.extension)
        assertEquals("video/mp4", videoOriginal.mimeType)
        assertEquals(1, videoOriginal.index)
        assertTrue(buildTasks(post, emptySet(), Quality.BEST, OutputFormat.ORIGINAL).isEmpty())
        val photoPost = parseFixture("gql_ok.json", "1194562120916045825")
        val photoTask = buildTasks(
            photoPost,
            setOf(photoPost.media.first().id),
            Quality.P480,
            OutputFormat.GIF,
        ).single()
        assertTrue(photoTask.outputIsImage)
        assertFalse(photoTask.outputIsGif)
        assertEquals(Quality.BEST, photoTask.quality)
        assertEquals(OutputFormat.ORIGINAL, photoTask.format)
        assertEquals("jpg", photoTask.extension)
        assertEquals("image/jpeg", photoTask.mimeType)
        assertEquals(
            "Windham6_1194562120916045825_1194562114410762241_1.jpg",
            photoTask.plannedFileName,
        )
        assertEquals("1194562120916045825_1194562114410762241_BEST_ORIGINAL", photoTask.id)
    }

    @Test
    fun errorCodeOfHandlesUnknownValues() {
        assertEquals(ErrorCode.TWEET_UNAVAILABLE, errorCodeOf("TWEET_UNAVAILABLE"))
        assertEquals(ErrorCode.UNKNOWN, errorCodeOf("SOMETHING_OLD"))
        assertEquals(ErrorCode.UNKNOWN, errorCodeOf(null))
    }
}
