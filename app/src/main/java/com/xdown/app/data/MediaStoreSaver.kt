package com.xdown.app.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import java.io.File
import java.io.FileInputStream

/** Сохранение готового файла в галерею через MediaStore (без разрешений на хранилище). */
object MediaStoreSaver {

    data class SavedFile(
        val uri: Uri,
        val displayName: String,
        val sizeBytes: Long,
        val relativePath: String,
    )

    private const val ALBUM_DIR = "XDown"
    private const val VIDEO_DIR = "Movies/$ALBUM_DIR"
    private const val IMAGE_DIR = "Pictures/$ALBUM_DIR"

    fun save(
        context: Context,
        source: File,
        displayName: String,
        mimeType: String,
        isVideo: Boolean,
    ): SavedFile {
        val resolver = context.contentResolver
        val collection: Uri
        val relativePath: String
        if (isVideo) {
            collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            relativePath = VIDEO_DIR
        } else {
            collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            relativePath = IMAGE_DIR
        }

        val now = System.currentTimeMillis()
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
            if (isVideo) {
                put(MediaStore.Video.Media.DATE_ADDED, now / 1000)
                put(MediaStore.Video.Media.DATE_TAKEN, now)
            } else {
                put(MediaStore.Images.Media.DATE_ADDED, now / 1000)
                put(MediaStore.Images.Media.DATE_TAKEN, now)
            }
        }

        val uri = try {
            resolver.insert(collection, values)
        } catch (e: Exception) {
            throw XDownException(ErrorCode.SAVE_CREATE_FAILED, null, e)
        } ?: throw XDownException(ErrorCode.SAVE_CREATE_FAILED)
        try {
            var copied = 0L
            resolver.openOutputStream(uri, "w")?.use { output ->
                FileInputStream(source).use { input ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        copied += read
                    }
                    output.flush()
                }
            } ?: throw XDownException(ErrorCode.SAVE_OPEN_FAILED)
            if (copied <= 0L) throw XDownException(ErrorCode.SAVE_WRITE_EMPTY)

            val done = ContentValues().apply {
                put(MediaStore.MediaColumns.IS_PENDING, 0)
            }
            if (resolver.update(uri, done, null, null) != 1) throw XDownException(ErrorCode.SAVE_FAILED)

            // Уточняем итоговое отображаемое имя (MediaStore мог изменить его при совпадении).
            var finalName = displayName
            runCatching {
                resolver.query(uri, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        cursor.getString(0)?.let { if (it.isNotBlank()) finalName = it }
                    }
                }
            }
            return SavedFile(uri, finalName, copied, "$relativePath/$finalName")
        } catch (e: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            if (e is XDownException) throw e
            throw XDownException(ErrorCode.SAVE_FAILED, e.message, e)
        }
    }

    fun collectionLabel(isVideo: Boolean): String = if (isVideo) VIDEO_DIR else IMAGE_DIR
}
