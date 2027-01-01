package com.xdown.app.data

import okio.BufferedSource
import okio.ByteString.Companion.decodeHex
import okio.ByteString.Companion.encodeUtf8
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Потоковое скачивание MP4 и изображений во временный файл с прогрессом. */
class MediaDownloader(
    private val http: OkHttpClient = defaultHttpClient(),
) {
    data class Result(val file: File, val sizeBytes: Long, val contentType: String?)

    /**
     * Блокирующая загрузка MP4. onProgress вызывается по мере чтения: (прочитано байт, всего байт или null).
     * При любой ошибке временный файл удаляется.
     */
    fun download(url: String, dest: File, onProgress: (Long, Long?) -> Unit): Result =
        downloadInternal(url, dest, onProgress, image = false)

    /** Блокирующая загрузка изображения с проверкой сигнатуры JPEG/PNG/WebP/GIF. */
    fun downloadImage(url: String, dest: File, onProgress: (Long, Long?) -> Unit): Result =
        downloadInternal(url, dest, onProgress, image = true)

    private fun downloadInternal(
        url: String,
        dest: File,
        onProgress: (Long, Long?) -> Unit,
        image: Boolean,
    ): Result {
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
                    val code = if (image) ErrorCode.DOWNLOAD_NOT_IMAGE_MIME else ErrorCode.DOWNLOAD_NOT_VIDEO_MIME
                    throw XDownException(code, mime)
                }
                val total = body.contentLength().takeIf { it > 0 }
                val source = body.source()
                if (!source.request(1)) throw XDownException(ErrorCode.DOWNLOAD_EMPTY_FILE)
                if (image) {
                    if (mime.isNotEmpty() && !mime.startsWith("image/") && mime != "application/octet-stream") {
                        throw XDownException(ErrorCode.DOWNLOAD_NOT_IMAGE_MIME, mime)
                    }
                    if (!source.request(12) || !hasImageSignature(source)) {
                        throw XDownException(ErrorCode.DOWNLOAD_NOT_IMAGE)
                    }
                } else if (!source.request(8) || !source.rangeEquals(4, "ftyp".encodeUtf8())) {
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

    private fun hasImageSignature(source: BufferedSource): Boolean {
        if (source.rangeEquals(0, JPEG_SIGNATURE)) return true
        if (source.rangeEquals(0, PNG_SIGNATURE)) return true
        if (source.rangeEquals(0, GIF_SIGNATURE)) return true
        return source.rangeEquals(0, RIFF_SIGNATURE) && source.rangeEquals(8, WEBP_SIGNATURE)
    }

    companion object {
        private val JPEG_SIGNATURE = "FFD8FF".decodeHex()
        private val PNG_SIGNATURE = "89504E470D0A1A0A".decodeHex()
        private val GIF_SIGNATURE = "GIF8".encodeUtf8()
        private val RIFF_SIGNATURE = "RIFF".encodeUtf8()
        private val WEBP_SIGNATURE = "WEBP".encodeUtf8()

        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .callTimeout(10, TimeUnit.MINUTES)
            .retryOnConnectionFailure(true)
            .build()
    }
}
