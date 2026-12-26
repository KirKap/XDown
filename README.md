[![Русский](https://img.shields.io/badge/RU-%D0%A0%D1%83%D1%81%D1%81%D0%BA%D0%B8%D0%B9-2da44e?style=for-the-badge)](README.md) [![English](https://img.shields.io/badge/ENG-English-6e7781?style=for-the-badge)](README.en.md)

# XDown для Android

[![Release](https://img.shields.io/github/v/release/KirKap/XDown?label=release)](https://github.com/KirKap/XDown/releases/latest)
[![License: KirKap No-Anthropic 1.0](https://img.shields.io/badge/license-KirKap%20No--Anthropic%201.0-red.svg)](LICENSE)
![Android 10+](https://img.shields.io/badge/Android-10%2B%20(API%2029)-3DDC84.svg)
![Kotlin 2.0.21](https://img.shields.io/badge/Kotlin-2.0.21-7F52FF.svg)
[![Build](https://github.com/KirKap/XDown/actions/workflows/build.yml/badge.svg)](https://github.com/KirKap/XDown/actions/workflows/build.yml)

XDown сохраняет видео и анимированные GIF из публичных постов `x.com` и `twitter.com`. Приложение получает пост, превью и медиа напрямую с серверов X. Собственного бэкенда, облачного конвертера и аналитики нет. Для получения поста и загрузки файлов нужен интернет.

<img src="docs/render-home.png" alt="Главный экран XDown" width="320">

## Как пользоваться

- **Скачать.** Введите ссылку или вставьте её из буфера и нажмите «Разобрать». На экране появятся автор, текст и все доступные видео и GIF с MP4-источником. По умолчанию выбраны все вложения. Нажмите на карточку, чтобы изменить выбор. Внизу закреплена кнопка скачивания.
- **Качество.** «Лучшее» выбирает максимальный битрейт. Для 720p и 480p выбирается самый высокий битрейт среди вариантов, укладывающихся в ограничение по высоте. Если все выше, используется минимальная доступная высота. При неизвестных размерах используется оценка по битрейту. Видео не масштабируется для получения отсутствующего разрешения.
- **Формат.** «Оригинал» сохраняет видео как MP4, а `animated_gif` — как GIF. «GIF» преобразует все выбранные вложения в зацикленные GIF без звука. X отдаёт исходные анимации как MP4.
- **Поделиться.** В X или браузере выберите «Поделиться» → XDown. Приложение принимает текст со ссылкой (`ACTION_SEND`, `text/plain`), разбирает пост и запускает загрузку всех его видео и GIF с настройками «Лучшее» и «Оригинал». Ручное подтверждение не требуется.
- **Загрузки.** Здесь видны очередь, прогресс, ошибки и сохранённые файлы. Доступны повтор неудачной загрузки, открытие, отправка и удаление записи из истории. Удаление записи оставляет файл в галерее. Повторные задания с теми же постом, вложением, качеством и форматом пропускаются, пока активны или отмечены готовыми. Для повторного скачивания удалённого из галереи файла сначала уберите запись из истории.

MP4 сохраняются в `Movies/XDown`, GIF — в `Pictures/XDown` через MediaStore. Имя содержит автора, ID поста, ID вложения и его порядковый номер. При совпадении имён используется фактическое имя, назначенное MediaStore. Разрешение на доступ ко всему хранилищу не требуется. На Android 13+ можно разрешить уведомления о ходе и результате загрузок.

## Язык и оформление

XDown работает только на русском языке независимо от системной локали. Интерфейс, уведомления, сообщения об ошибках и подпись «Скачать в XDown» всегда русские. Текст поста и имя автора отображаются в оригинале. Язык системных диалогов и самого меню «Поделиться» определяет Android.

**По умолчанию XDown запускается в тёмной теме**, даже если Android использует светлую. На обоих экранах справа в шапке есть только переключатель темы. Нажмите солнце для перехода на светлую тему или луну для возврата к тёмной. Выбор сохраняется в SharedPreferences. Цвета интерфейса и значков системных панелей меняются без перезапуска.

Тёмная палитра сочетает графитовый фон, тёплый бумажный текст и оранжево-красный акцент. При отключении анимаций Android значок темы меняется сразу. Семь `@Preview` в `app/src/debug/java/com/xdown/app/ui/ScreenPreviews.kt` охватывают обе темы и ширину 320 dp с крупным шрифтом.

Рендеры: [главный экран](docs/render-home.png), [результат с тестовыми данными](docs/render-result.png), [светлая тема](docs/render-home-light.png).

## Сборка и установка

Android 10+ (API 29), compileSdk и targetSdk 35. Стек: Kotlin 2.0.21, Compose Material 3, AGP 8.7.3, Gradle Wrapper 8.9, JDK 21, JVM target 17. Установите Android SDK Platform 35 и Build Tools 35.0.0. Для первой сборки нужен доступ к репозиториям зависимостей.

Из корня репозитория (пример для Windows, укажите свои пути к JDK 21 и Android SDK):

```powershell
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-21'
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
.\gradlew.bat :app:lintDebug
```

Debug APK появится в `app\build\outputs\apk\debug\app-debug.apk`. Для установки на подключённое устройство с разрешённой отладкой по USB:

```powershell
& "$env:ANDROID_HOME\platform-tools\adb.exe" install -r ".\app\build\outputs\apk\debug\app-debug.apk"
```

## Архитектура

- `MainActivity` принимает ссылки при старте и через `onNewIntent`. `MainViewModel` управляет разбором, выбором и созданием задач. Экраны Compose получают состояние через `StateFlow`. Русские строки собраны в `AppStrings` и `res/values/strings.xml`.
- `UrlParser` извлекает ID из ссылки. `XApiClient` через OkHttp активирует гостевой токен X и вызывает GraphQL `TweetResultByRestId`. При 403 обновляет токен один раз. Резервный источник — X Syndication. `TweetParser` на kotlinx.serialization обрабатывает `TweetWithVisibilityResults`, ретвиты, длинный текст и массивы `extended_entities.media` / `entities.media`. Для превью используется Coil.
- `DownloadService` — foreground service типа `dataSync`. `DownloadRepository` ведёт последовательную очередь и локальную историю `history.json`. После завершения процесса незаконченные задания при следующем запуске помечаются прерванными. `MediaDownloader` проверяет тип ответа, `ftyp` и длину при наличии `Content-Length`.
- `GifTranscoder` определяет длительность через Android `MediaMetadataRetriever`, а если он вернул null/0 (так бывает у `animated_gif` без `duration_millis` в JSON) — через `MediaExtractor` и собственный парсер MP4-боксов `Mp4DurationParser` (`moov/mvhd`, `trak/mdia/mdhd`, `mvex/mehd`, версии 0 и 1, без загрузки файла в память). Кадры сначала извлекаются через `MediaMetadataRetriever`; если он не открыл файл или не смог декодировать кадр (встречается на части устройств), включается запасной декодер `MediaCodecGifTranscoder`: `MediaExtractor` + `MediaCodec` (H.264/HEVC и др.), YUV_420_888 → Bitmap с учётом `cropRect`, шага строк и поворота, выбор ближайшего кадра к каждому целевому моменту. Кадры GIF — до 480 пикселей по большей стороне без увеличения, до 12 кадров/с и 300 кадров; задержки учитывают длительность исходника и шаг GIF в 10 мс. Кодировщик — Glide `gifencoder-integration:4.16.0`. `MediaStoreSaver` публикует файл после записи и удаляет незавершённую запись при ошибке.
- Особенность MP4 от X: в файлах из постов с `animated_gif` таблица `ctts` может иметь версию 0 и ненулевые флаги `0x000001`, которые [парсер Android](https://android.googlesource.com/platform/frameworks/av/+/refs/heads/android15-release/media/module/extractors/mp4/SampleTable.cpp) отклоняет ещё до декодирования. Перед чтением длительности и кадров `GifTranscoder` обнуляет этот флаг во временном файле для GIF, проверив путь и размер таблицы. Тайминг, видеоданные и загрузка оригинальных MP4 остаются без изменений.

## Тестирование

Автономные JVM-тесты не требуют сети и устройства:

```powershell
.\gradlew.bat :app:testDebugUnitTest
```

Покрыты ссылки, разбор фикстур (`sample_multi.json`, `gql_ok.json`, `sample_gif.json`), ретвиты, выбор вариантов, имена файлов, гостевой токен и его обновление при 403, резервный источник, отклонение ложного MP4, параметры и тайминг GIF, расписание целевых моментов кадров, парсер длительности MP4 и исправление `ctts` на реальных файлах, русские сообщения и форматирование при системной локали `en-US`, тёмная тема по умолчанию, переключение и восстановление темы.

Сетевой `LiveXTest` (реальные запросы к X и скачивание MP4) выключен по умолчанию. Для запуска с актуальными данными X:

```powershell
$env:XDOWN_LIVE = '1'
try {
    .\gradlew.bat :app:testDebugUnitTest --tests '*LiveXTest' --rerun-tasks
} finally {
    Remove-Item Env:XDOWN_LIVE
}
```

На подключённом Android-устройстве команда `.\gradlew.bat :app:connectedDebugAndroidTest` запускает `GifSaveTest`: обычное преобразование в GIF и отдельную проверку резервного декодера `MediaCodec`. Тест записывает GIF в MediaStore, открывает его как анимацию и удаляет тестовую запись.

[CI](.github/workflows/build.yml) на каждый push и pull request запускает `testDebugUnitTest`, `lintDebug` и `assembleDebug`, а debug APK загружает артефактом `XDown-debug-apk`.

## Ограничения

Гостевой веб-интерфейс X может измениться: в частности, `QUERY_ID` и набор параметров в `XApiClient.kt`. Возможны ограничения по региону, частоте запросов и доступности поста. Закрытые и удалённые посты, фотографии и варианты только с HLS не поддерживаются. На длинных видео GIF имеет более редкие кадры; конвертация требует времени и свободного места для промежуточных файлов.

Системное меню «Поделиться», TalkBack, уведомления и фоновая работа зависят от версии Android и прошивки устройства.

## Лицензия

Проект распространяется по [KirKap No-Anthropic License 1.0](LICENSE) (`LicenseRef-KirKap-No-Anthropic-1.0`). Это source-available лицензия на основе MITNC-1.0: она разрешает использование, изменение и распространение кода всем, кроме Anthropic, PBC, её аффилированных лиц, действующих от их имени лиц и **любых пользователей продуктов или сервисов Anthropic** (включая Claude, Claude Code, Claude.ai и Claude API), для любых целей. Лицензия не одобрена OSI и не является open source в смысле Open Source Definition.
