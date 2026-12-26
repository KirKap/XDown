package com.xdown.app.data

import okio.ByteString.Companion.encodeUtf8

import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Потоковое скачивание MP4 во временный файл с прогрессом. */
class MediaDownloader(
    private val http: OkHttpClient = defaultHttpClient(),
) {
    data class Result(val file: File, val sizeBytes: Long, val contentType: String?)

    /**
     * Блокирующая загрузка. onProgress вызывается по мере чтения: (прочитано байт, всего байт или null).
     * При любой ошибке временный файл удаляется.
     */
    fun download(url: String, dest: File, onProgress: (Long, Long?) -> Unit): Result {
        dest.parentFile?.mkdirs()
        if (dest.exists()) dest.delete()

        val request = Request.Builder()
            .url(url)
            .header("User-Agent", XApiClient.BROWSER_USER_AGENT)
            .header("Referer", "https://x.com/")
            .header("Accept", "*/*")
            .get()
            .build()

        var downloaded = 0L
        try {
            http.newCall(request).execute().use { response ->
                if (response.code != 200) {
                    throw XDownException(ErrorCode.DOWNLOAD_HTTP, response.code.toString())
                }
                val body = response.body ?: throw XDownException(ErrorCode.DOWNLOAD_EMPTY_RESPONSE)
                val contentType = response.header("Content-Type")
                val mime = contentType?.substringBefore(';')?.trim()?.lowercase().orEmpty()
                if (mime.startsWith("text/") || mime.contains("html") || mime.contains("json") || mime.contains("xml")) {
                    throw XDownException(ErrorCode.DOWNLOAD_NOT_VIDEO_MIME, mime)
                }
                val total = body.contentLength().takeIf { it > 0 }
                val source = body.source()
                if (!source.request(1)) throw XDownException(ErrorCode.DOWNLOAD_EMPTY_FILE)
                if (!source.request(8) || !source.rangeEquals(4, "ftyp".encodeUtf8())) {
                    throw XDownException(ErrorCode.DOWNLOAD_NOT_VIDEO)
                }

                try {
                    body.byteStream().use { input ->
                        FileOutputStream(dest).use { output ->
                            val buffer = ByteArray(64 * 1024)
                            while (true) {
                                val read = input.read(buffer)
                                if (read < 0) break
                                output.write(buffer, 0, read)
                                downloaded += read
                                onProgress(downloaded, total)
                            }
                            output.flush()
                        }
                    }
                } catch (e: IOException) {
                    throw XDownException(ErrorCode.DOWNLOAD_INTERRUPTED, e.message, e)
                }

                if (downloaded <= 0L) throw XDownException(ErrorCode.DOWNLOAD_EMPTY_FILE)
                if (total != null && downloaded != total) {
                    throw XDownException(ErrorCode.DOWNLOAD_INCOMPLETE, "$downloaded/$total")
                }
                return Result(dest, downloaded, contentType)
            }
        } catch (e: Exception) {
            dest.delete()
            if (e is XDownException) throw e
            throw XDownException(ErrorCode.DOWNLOAD_NETWORK, e.message, e)
        }
    }

    companion object {
        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .callTimeout(10, TimeUnit.MINUTES)
            .retryOnConnectionFailure(true)
            .build()
    }
}
