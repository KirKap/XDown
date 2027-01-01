package com.xdown.app

import com.xdown.app.data.*
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class HttpTest {
    @get:Rule val folder = TemporaryFolder(File("build"))

    private fun client(reply: (Request) -> Pair<Int, String>) =
        OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            val (code, body) = reply(request)
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                .code(code).message("test").body(body.toResponseBody()).build()
        }.build()

    @Test fun refreshOnceAndReuseNewGuestToken() {
        var activations = 0
        val tokens = mutableListOf<String?>()
        val api = XApiClient(client { request ->
            when {
                request.method == "POST" -> 200 to """{"guest_token":"${++activations}"}"""
                request.url.host == "x.com" -> {
                    tokens += request.header("x-guest-token")
                    if (tokens.size == 1) 403 to "" else 200 to javaClass.getResource("/sample_multi.json")!!.readText()
                }
                else -> error("Unexpected fallback")
            }
        })
        repeat(2) { assertEquals(4, api.fetchTweet("1577719286659006464", "").media.size) }
        assertEquals(2, activations)
        assertEquals(listOf("1", "2", "2"), tokens)
    }

    @Test fun secondForbiddenUsesSyndication() {
        var attempts = 0
        val api = XApiClient(client { request ->
            when {
                request.method == "POST" -> 200 to """{"guest_token":"test"}"""
                request.url.host == "x.com" -> {
                    assertTrue(++attempts <= 2)
                    403 to ""
                }
                else -> 200 to """{"text":"fallback"}"""
            }
        })
        assertEquals("fallback", api.fetchTweet("1577719286659006464", "").text)
        assertEquals(2, attempts)
    }

    @Test fun invalidBinaryIsDeleted() {
        val file = folder.newFile()
        val downloader = MediaDownloader(client { 200 to "not an MP4 stream" })
        val failure = assertThrows(XDownException::class.java) {
            downloader.download("https://video.twimg.com/test.mp4", file) { _, _ -> }
        }
        assertEquals(ErrorCode.DOWNLOAD_NOT_VIDEO, failure.code)
        assertFalse(file.exists())
    }
    @Test fun invalidImageIsDeleted() {
        val file = folder.newFile()
        val downloader = MediaDownloader(client { 200 to "not an image stream" })
        val failure = assertThrows(XDownException::class.java) {
            downloader.downloadImage("https://pbs.twimg.com/media/test.jpg?name=orig", file) { _, _ -> }
        }
        assertEquals(ErrorCode.DOWNLOAD_NOT_IMAGE, failure.code)
        assertFalse(file.exists())
    }
}
