package com.xdown.app

import com.xdown.app.data.ErrorCode
import com.xdown.app.i18n.AppStrings
import com.xdown.app.i18n.UiMessage
import java.util.Locale
import org.junit.Assert.*
import org.junit.Test

class AppStringsTest {
    @Test fun interfaceAndNotificationsIgnoreSystemLocale() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.US)
            assertEquals("Скачать", AppStrings.tabHome)
            assertEquals("Загрузки", AppStrings.tabDownloads)
            assertEquals("Загрузки XDown", AppStrings.channelName)
            assertEquals("Файл 2 из 4", AppStrings.notifBatchTitle(2, 4))
            assertEquals("Загрузка завершена. Нажмите, чтобы открыть", AppStrings.notifDoneTitle)
            assertEquals("Скачивание 34%", AppStrings.statusDownloadingPct(34))
            assertEquals("Кодирование GIF 90%", AppStrings.statusEncodingPct(90))
            assertEquals("1,5 КБ", AppStrings.formatSize(1536))
            assertEquals("2,2 Мбит/с", AppStrings.bitrateLabel(2176000))
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test fun everyErrorAndMessageHasRussianText() {
        val russian = Regex("[А-Яа-яЁё]")
        ErrorCode.entries.forEach { assertTrue(it.name, russian.containsMatchIn(AppStrings.error(it, "403"))) }
        UiMessage.entries.forEach { assertTrue(it.name, russian.containsMatchIn(AppStrings.message(it))) }
        assertFalse(AppStrings.error(ErrorCode.DOWNLOAD_NETWORK, "Connection reset").contains("Connection"))
    }

    @Test fun fileCountUsesRussianDeclension() {
        for ((n, word) in mapOf(0 to "файлов", 1 to "файл", 2 to "файла", 5 to "файлов",
            11 to "файлов", 14 to "файлов", 21 to "файл", 24 to "файла")) {
            assertEquals("Скачать $n $word", AppStrings.downloadButton(n))
        }
    }

    @Test fun unitsAndRounding() {
        assertEquals("0 Б", AppStrings.formatSize(0))
        assertEquals("512 Б", AppStrings.formatSize(512))
        assertEquals("1 КБ", AppStrings.formatSize(1024))
        assertEquals("12,3 МБ", AppStrings.formatSize(12897485))
        assertEquals("832 кбит/с", AppStrings.bitrateLabel(832000))
        assertNull(AppStrings.bitrateLabel(0))
    }
}
