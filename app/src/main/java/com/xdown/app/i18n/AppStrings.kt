package com.xdown.app.i18n

import com.xdown.app.data.ErrorCode
import java.util.Locale

enum class UiMessage {
    START_FAILED,
    CLIPBOARD_EMPTY,
    SHARE_NO_LINK,
    NO_MEDIA_IN_POST,
    SELECT_AT_LEAST_ONE,
    NO_SELECTION,
}

object AppStrings {
    private val locale = Locale.forLanguageTag("ru-RU")
    private val units = listOf("Б", "КБ", "МБ", "ГБ")

    const val homeSubtitle = "локально на устройстве"
    const val downloadsSubtitle = "история и очередь"
    const val tabHome = "Скачать"
    const val tabDownloads = "Загрузки"

    const val switchToLight = "Включить светлую тему"
    const val switchToDark = "Включить тёмную тему"

    // ------------------------------------------------------------ Главный экран

    const val linkLabel = "Ссылка на пост"
    const val linkPlaceholder = "https://x.com/…/status/…"
    const val pasteDescription = "Вставить из буфера"
    const val clearDescription = "Очистить поле"
    const val parseButton = "Разобрать"
    const val parsingButton = "Разбираем…"
    const val parsingStatus = "Получаем пост из X…"
    const val errorCardTitle = "Не удалось получить пост"
    const val retry = "Повторить"

    const val howTitle = "Как это работает"
    const val step1Title = "Вставьте ссылку"
    const val step1Desc = "Скопируйте адрес поста X и вставьте его в поле выше."
    const val step2Title = "Выберите вложения"
    const val step2Desc = "Отметьте нужные фото, видео или GIF; для видео доступны качество и формат."
    const val step3Title = "Заберите из галереи"
    const val step3Desc = "Видео сохраняются в Movies/XDown, фото и GIF — в Pictures/XDown."

    const val shareTipTitle = "Через «Поделиться»"
    const val shareTipDesc = "В X нажмите «Поделиться» и выберите XDown — приложение само найдёт все фото, видео и GIF в посте и запустит загрузку."

    const val attachmentsTitle = "Вложения"
    const val unknownAuthor = "Неизвестный автор"
    const val videoLabel = "Видео"
    const val photoLabel = "Фото"
    fun bitrateLabel(bitrate: Int): String? = when {
        bitrate <= 0 -> null
        bitrate < 1_000_000 -> "${bitrate / 1000} кбит/с"
        else -> String.format(locale, "%.1f Мбит/с", bitrate / 1e6)
    }
    const val attachmentsUnit = "фото / видео / GIF"

    const val qualityLabel = "Качество"
    const val qualityBest = "Лучшее"
    const val quality720 = "720p"
    const val quality480 = "480p"
    const val formatLabel = "Формат"
    const val formatOriginal = "Оригинал"
    const val formatGif = "GIF"
    const val formatHintOriginal = "Видео сохраняются как MP4, анимированные GIF — как GIF, фото — в оригинале."
    const val formatHintGif = "Видео и GIF будут перекодированы в GIF на устройстве (до 480 пикселей). Фото сохранятся в оригинале."

    const val noMediaTitle = "В этом посте нет фото, видео или GIF"
    const val noMediaDesc = "Приложение сохраняет фото, видео и анимированные GIF. Текст остаётся в X."

    const val selectedLabel = "Выбрано"
    const val notSelectedLabel = "Не выбрано"

    fun attachmentN(index: Int): String = "Вложение $index"

    fun metaToGif(fps: Int?): String = when {
        fps != null -> "MP4 → GIF · $fps кадр/с"
        else -> "MP4 → GIF"
    }

    fun selectedOf(selected: Int, total: Int): String =
        "Выбрано $selected из $total"

    fun downloadButton(count: Int): String {
        val word = when {
            count % 10 == 1 && count % 100 != 11 -> "файл"
            count % 10 in 2..4 && count % 100 !in 12..14 -> "файла"
            else -> "файлов"
        }
        return "Скачать $count $word"
    }

    // ---------------------------------------------------------- Экран загрузок

    const val statusQueued = "В очереди"
    const val statusDownloading = "Скачивание"
    const val statusDone = "Готово"
    const val statusFailed = "Ошибка"
    fun statusDownloadingPct(progress: Int): String = "Скачивание $progress%"
    fun statusEncodingPct(progress: Int): String = "Кодирование GIF $progress%"

    const val downloadsEmptyTitle = "Пока ничего не скачано"
    const val downloadsEmptyDesc = "Вставьте ссылку на пост X на вкладке «Скачать» или поделитесь ссылкой из приложения X."
    const val downloadsEmptyMeta = "Movies/XDown · Pictures/XDown"

    const val open = "Открыть"
    const val share = "Поделиться"
    const val removeFromHistory = "Убрать из истории"
    const val shareChooserTitle = "Поделиться файлом"
    const val fileOpenError = "Не удалось открыть файл"
    const val fileShareError = "Не удалось поделиться файлом"

    fun fileMeta(path: String, size: String): String = "$path · $size"

    // ------------------------------------------------------------ Сообщения UI

    fun message(msg: UiMessage): String = when (msg) {
        UiMessage.START_FAILED -> "Откройте XDown и повторите загрузку"
        UiMessage.CLIPBOARD_EMPTY -> "Буфер обмена пуст"
        UiMessage.SHARE_NO_LINK -> "В тексте нет ссылки на пост X"
        UiMessage.NO_MEDIA_IN_POST -> noMediaTitle
        UiMessage.SELECT_AT_LEAST_ONE -> "Выберите хотя бы одно вложение"
        UiMessage.NO_SELECTION -> "Нет выбранных вложений для загрузки"
    }

    // ----------------------------------------------------------- Уведомления

    const val channelName = "Загрузки XDown"
    const val channelDescription = "Прогресс и результат загрузок фото, видео и GIF"
    const val notifPreparing = "Подготовка загрузки…"
    fun notifBatchTitle(index: Int, total: Int): String =
        "Файл $index из $total"

    const val notifDoneTitle = "Загрузка завершена. Нажмите, чтобы открыть"
    const val notifErrorTitle = "Ошибка загрузки"
    fun notifErrorMany(count: Int): String = "Не удалось сохранить файлов: $count"

    // ---------------------------------------------------------------- Размеры

    fun formatSize(bytes: Long): String {
        if (bytes <= 0L) return "0 ${units[0]}"
        var value = bytes.toDouble()
        var index = 0
        while (value >= 1024.0 && index < units.lastIndex) {
            value /= 1024.0
            index++
        }
        val raw = if (index == 0) value.toLong().toString() else String.format(locale, "%.1f", value).removeSuffix(",0")
        return "$raw ${units[index]}"
    }

    // ----------------------------------------------------------------- Ошибки

    fun error(code: ErrorCode, arg: String? = null): String {
        val a = arg?.takeIf { it.matches(Regex("""\d+(/\d+)?|[\w.+-]+/[\w.+-]+""")) }
        val aText = a ?: ""
        val noNetworkDetails = "сетевая ошибка"
        val noWriteDetails = "ошибка записи"
        val noGifDetails = "ошибка кодирования"
        return when (code) {
            ErrorCode.POST_NETWORK -> "Не удалось подключиться к X. Проверьте сеть."
            ErrorCode.INVALID_LINK -> "Не удалось найти ссылку на пост X. Пример: https://x.com/user/status/1577719286659006464"
            ErrorCode.TWEET_NOT_FOUND -> "Пост не найден. Проверьте ссылку."
            ErrorCode.TWEET_UNAVAILABLE -> "Пост удалён или недоступен. Возможно, он удалён автором или аккаунт закрыт."
            ErrorCode.TWEET_LOOKUP_FAILED -> "Пост не найден или недоступен"
            ErrorCode.HTTP_FORBIDDEN -> "X отклонил запрос (код $aText). Попробуйте позже."
            ErrorCode.RATE_LIMITED -> "Слишком много запросов к X. Попробуйте через минуту."
            ErrorCode.HTTP_ERROR -> "X ответил ошибкой (код $aText)"
            ErrorCode.GRAPHQL_NO_TOKEN -> "Не удалось получить гостевой токен X (код $aText)"
            ErrorCode.GRAPHQL_NO_TOKEN_EMPTY -> "X не выдал гостевой токен"
            ErrorCode.GRAPHQL_BAD_RESPONSE -> "X вернул некорректный ответ"
            ErrorCode.SYNDICATION_UNAVAILABLE -> "Резервный источник X недоступен (код $aText)"
            ErrorCode.SYNDICATION_BAD_RESPONSE -> "Резервный источник X вернул некорректный ответ"
            ErrorCode.SYNDICATION_EMPTY -> "Пустой ответ резервного источника"
            ErrorCode.DOWNLOAD_HTTP -> "Не удалось скачать файл: сервер ответил кодом $aText"
            ErrorCode.DOWNLOAD_EMPTY_RESPONSE -> "Сервер вернул пустой ответ"
            ErrorCode.DOWNLOAD_NOT_VIDEO_MIME -> "Сервер вернул не видео ($aText). Ссылка на видео могла устареть."
            ErrorCode.DOWNLOAD_NOT_VIDEO -> "Сервер вернул не видео. Ссылка на видео могла устареть."
            ErrorCode.DOWNLOAD_NOT_IMAGE_MIME -> "Сервер вернул не изображение ($aText). Ссылка на фото могла устареть."
            ErrorCode.DOWNLOAD_NOT_IMAGE -> "Сервер вернул не изображение. Ссылка на фото могла устареть."
            ErrorCode.DOWNLOAD_INTERRUPTED -> "Соединение прервалось при скачивании: ${a ?: noNetworkDetails}"
            ErrorCode.DOWNLOAD_EMPTY_FILE -> "Сервер вернул пустой файл"
            ErrorCode.DOWNLOAD_INCOMPLETE -> "Файл скачан не полностью (получено $aText байт)."
            ErrorCode.DOWNLOAD_NETWORK -> "Не удалось скачать файл: ${a ?: noNetworkDetails}"
            ErrorCode.NO_MP4_VARIANT -> "Нет подходящего MP4-варианта для выбранного качества"
            ErrorCode.NO_IMAGE_URL -> "Не удалось получить ссылку на изображение"
            ErrorCode.GIF_OPEN_FAILED -> "Не удалось открыть видео для перекодирования в GIF"
            ErrorCode.GIF_NO_DURATION -> "Не удалось определить длительность видео для GIF"
            ErrorCode.GIF_NO_FRAME -> "Не удалось декодировать кадр видео"
            ErrorCode.GIF_START_FAILED -> "Не удалось начать кодирование GIF"
            ErrorCode.GIF_FRAME_FAILED -> "Ошибка кодирования кадра GIF"
            ErrorCode.GIF_NO_FRAMES -> "Не удалось получить ни одного кадра для GIF"
            ErrorCode.GIF_FINISH_FAILED -> "Не удалось завершить кодирование GIF"
            ErrorCode.GIF_EMPTY_FILE -> "Получился пустой GIF"
            ErrorCode.GIF_FAILED -> "Не удалось перекодировать видео в GIF: ${a ?: noGifDetails}"
            ErrorCode.SAVE_CREATE_FAILED -> "Не удалось создать файл в галерее"
            ErrorCode.SAVE_OPEN_FAILED -> "Не удалось открыть файл в галерее для записи"
            ErrorCode.SAVE_WRITE_EMPTY -> "Не удалось записать файл в галерею"
            ErrorCode.SAVE_FAILED -> "Не удалось сохранить файл в галерею: ${a ?: noWriteDetails}"
            ErrorCode.INTERRUPTED -> "Загрузка прервана: приложение было закрыто"
            ErrorCode.UNKNOWN -> "Неизвестная ошибка"
        }
    }
}
