package com.xdown.app

import com.xdown.app.util.UrlParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class UrlParserTest {

    @Test
    fun parsesStandardXLink() {
        val link = UrlParser.parseTweetLink("https://x.com/UltimaShadowX/status/1577719286659006464")
        assertNotNull(link)
        assertEquals("1577719286659006464", link!!.tweetId)
        assertEquals("https://x.com/UltimaShadowX/status/1577719286659006464", link.canonicalUrl)
        assertEquals("UltimaShadowX", link.author)
    }

    @Test
    fun parsesSupportedHostsAndPaths() {
        val cases = listOf(
            "https://twitter.com/NASAEarth/status/2130707892672020823" to "https://x.com/NASAEarth/status/2130707892672020823",
            "https://mobile.twitter.com/jack/status/20" to "https://x.com/jack/status/20",
            "https://www.x.com/jack/status/20" to "https://x.com/jack/status/20",
            "https://www.twitter.com/jack/status/20/" to "https://x.com/jack/status/20",
            "x.com/jack/status/20" to "https://x.com/jack/status/20",
            "https://x.com/i/status/20" to "https://x.com/i/status/20",
            "https://x.com/i/web/status/20" to "https://x.com/i/status/20",
            "https://twitter.com/i/web/status/20?s=20&t=abc" to "https://x.com/i/status/20",
            "https://x.com/jack/status/20/photo/1" to "https://x.com/jack/status/20",
            "https://x.com/jack/status/20/video/1" to "https://x.com/jack/status/20",
            "HTTPS://X.COM/Jack/status/20?ref=abc#frag" to "https://x.com/Jack/status/20",
            "https://x.com/jack/statuses/20" to "https://x.com/jack/status/20",
        )
        for ((input, expected) in cases) {
            val link = UrlParser.parseTweetLink(input)
            assertNotNull("Не разобрана ссылка: $input", link)
            assertEquals("Неверный canonical для: $input", expected, link!!.canonicalUrl)
        }
    }

    @Test
    fun parsesLinkInsideSurroundingText() {
        val link = UrlParser.parseTweetLink("Смотри, что нашёл: https://x.com/NASAEarth/status/2130707892672020823?s=20 — стоит скачать!")
        assertNotNull(link)
        assertEquals("2130707892672020823", link!!.tweetId)
        assertEquals("https://x.com/NASAEarth/status/2130707892672020823", link.canonicalUrl)
    }

    @Test
    fun parsesLinkWithTrailingPunctuationAndNewlines() {
        val link = UrlParser.parseTweetLink("(https://twitter.com/user_1/status/12345).\nСсылка")
        assertEquals("12345", link!!.tweetId)
        assertEquals("https://x.com/user_1/status/12345", link.canonicalUrl)
        val extracted = UrlParser.extractUrl("Пост: https://x.com/user_1/status/12345, поделись!")
        assertEquals("https://x.com/user_1/status/12345", extracted)
    }

    @Test
    fun rejectsGarbageAndNonStatusLinks() {
        val garbage = listOf(
            null,
            "",
            "   ",
            "просто текст без ссылки",
            "https://example.com/user/status/123",
            "https://x.com/user",
            "https://x.com/user/status/",
            "https://x.com/user/status/abc",
            "https://x.com/user/status/00000",
            "https://notx.com/user/status/123",
            "https://example.org/x.com/user/status/123",
            "https://example.org@x.com/user/status/123",
            "https://x.com/user/status/123abc",
            "https://x.com/too_long_handle_12345/status/123",
        )
        for (input in garbage) {
            assertNull("Должно быть отклонено: $input", UrlParser.parseTweetLink(input))
        }
        assertNull(UrlParser.extractUrl("нет ссылки"))
    }
}
