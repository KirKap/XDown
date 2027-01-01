[![Русский](https://img.shields.io/badge/RU-%D0%A0%D1%83%D1%81%D1%81%D0%BA%D0%B8%D0%B9-2da44e?style=for-the-badge)](README.md) [![English](https://img.shields.io/badge/ENG-English-6e7781?style=for-the-badge)](README.en.md)

# XDown for Android

[![Release](https://img.shields.io/github/v/release/KirKap/XDown?label=release)](https://github.com/KirKap/XDown/releases/latest)
[![License: KirKap No-Anthropic 1.0](https://img.shields.io/badge/license-KirKap%20No--Anthropic%201.0-red.svg)](LICENSE)
![Android 10+](https://img.shields.io/badge/Android-10%2B%20(API%2029)-3DDC84.svg)
![Kotlin 2.5.0](https://img.shields.io/badge/Kotlin-2.5.0-7F52FF.svg)
[![Build](https://github.com/KirKap/XDown/actions/workflows/build.yml/badge.svg)](https://github.com/KirKap/XDown/actions/workflows/build.yml)

XDown saves photos, videos and animated GIFs from public `x.com` and `twitter.com` posts. The app fetches the post, previews and media directly from X servers. There is no backend, cloud converter or analytics. An internet connection is required to fetch posts and download files.

<img src="docs/render-home.png" alt="XDown home screen" width="320">

## Usage

- **Download.** Enter a link or paste it from the clipboard and tap "Parse". The screen shows the author, the post text and all available photos, videos and GIFs. All attachments are selected by default. Tap a card to change the selection. The download button stays pinned at the bottom.
- **Quality.** "Best" picks the highest bitrate. For 720p and 480p, it picks the highest bitrate among variants that fit the height limit. If every variant is taller, the smallest available height is used. When dimensions are unknown, the bitrate estimate is used. Video is never scaled to produce a missing resolution.
- **Format.** "Original" saves videos as MP4 and `animated_gif` as GIF. "GIF" converts videos and GIFs into looping GIFs without sound. Photos are always saved in their original format (JPG, PNG, etc.) regardless of quality and format settings. X serves the original animations as MP4.
- **Share.** In X or a browser, choose "Share" → XDown. The app accepts text with a link (`ACTION_SEND`, `text/plain`), parses the post and starts downloading all of its photos, videos and GIFs with the "Best" and "Original" settings. No manual confirmation is required.
- **Downloads.** This tab shows the queue, progress, errors and saved files. You can retry a failed download, open, share or remove a history entry. Removing an entry keeps the file in the gallery. Duplicate jobs with the same post, attachment, quality and format are skipped while they are active or marked as completed. To re-download a file removed from the gallery, remove its history entry first.

MP4 files are saved to `Movies/XDown`, GIFs and photos to `Pictures/XDown` via MediaStore. The file name contains the author, post ID, attachment ID and its index. If names collide, the actual name assigned by MediaStore is used. No full storage access permission is required. On Android 13+, you can allow notifications about download progress and results.

### What's new in 1.0.3
- Build stack updated: Gradle 9.9.4, AGP 9.5.3, built-in Kotlin 2.5.0, Compose BOM 2026.12.00, compileSdk/targetSdk 37; libraries updated, including OkHttp 5.5.1 and Glide gifencoder-integration 5.0.10.
- User-facing features and UI are unchanged. The APK is signed with the same debug key and installs over 1.0.2; unit tests, lint and APK build were verified.

### What's new in 1.0.2
- The app now saves images from public posts: a single photo, multiple photos, and photos mixed with videos or GIFs. Cards show previews, format and resolution; the quality and format block is hidden for photo-only posts. Photos are downloaded at original size and saved to `Pictures/XDown`, with the same selection, queue, progress, notifications and history as videos.
- The parser supports `photo` in GraphQL and Syndication, requests the original URL with `name=orig`, uses `name=large` for previews and detects the extension and MIME type from the URL. The downloader validates JPEG, PNG, WebP and GIF signatures and rejects spoofed responses. Photo jobs are never converted to GIF and keep their original format.
- Verified on live X posts and on a connected Android device: one JPG photo, one PNG photo and a post with two photos; all files were downloaded, saved to `Pictures/XDown` and checked by signature and MediaStore records. Videos are still saved to `Movies/XDown`, and history shows the correct folder for each file type. Unit tests now cover single and multiple photos, URL selection, file names, destination folders and rejection of fake images.
### What's new in 1.0.1

- Downloads scrolls to new files, including those added via Share. Progress updates and removing entries keep your place in the list.
- The notification shows progress for the current file and its position in a batch. If the file size is unknown, the indicator runs without a percentage. Adding more tasks preserves the current progress.
- Each saved MP4 or GIF gets a separate notification with its file name. Tap it to open the file. A separate notification shows the reason for a single failure or the number of failures if several files failed.

## Language and appearance

XDown works in Russian only, regardless of the system locale. The interface, notifications, error messages and the "Download in XDown" share label are always in Russian. Post text and author names are shown as-is. The language of system dialogs and the Share menu itself is controlled by Android.

**XDown starts in the dark theme by default**, even if Android uses a light theme. On both screens, the header on the right contains only a theme toggle. Tap the sun to switch to the light theme or the moon to return to the dark one. The choice is saved in SharedPreferences. Interface colors and system bar icon colors change without a restart.

The dark palette combines a graphite background, warm paper-colored text and an orange-red accent. When Android animations are disabled, the theme icon changes instantly. Seven `@Preview` functions in `app/src/debug/java/com/xdown/app/ui/ScreenPreviews.kt` cover both themes and a 320 dp width with large font.

Renders: [home screen](docs/render-home.png), [result with sample data](docs/render-result.png), [light theme](docs/render-home-light.png).

## Build and install

Android 10+ (API 29), compileSdk 37 (37.2) and targetSdk 37. Stack: Kotlin 2.5.0 (built into AGP 9), Compose Material 3, AGP 9.5.3, Gradle Wrapper 9.9.4, JDK 21, JVM target 17. Install Android SDK Platform 37.2 and Build Tools 37.0.0. The first build requires access to dependency repositories.

From the repository root (Windows example, use your own paths to JDK 21 and the Android SDK):

```powershell
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-21'
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
.\gradlew.bat :app:lintDebug
```

The debug APK is written to `app\build\outputs\apk\debug\app-debug.apk`. To install it on a connected device with USB debugging enabled:

```powershell
& "$env:ANDROID_HOME\platform-tools\adb.exe" install -r ".\app\build\outputs\apk\debug\app-debug.apk"
```

## Architecture

- `MainActivity` accepts links on start and via `onNewIntent`. `MainViewModel` handles parsing, selection and job creation. Compose screens receive state via `StateFlow`. Russian strings are collected in `AppStrings` and `res/values/strings.xml`.
- `UrlParser` extracts the post ID from a link. `XApiClient` uses OkHttp to activate an X guest token and call the GraphQL `TweetResultByRestId` endpoint. On 403 it refreshes the token once. The fallback source is X Syndication. `TweetParser`, built on kotlinx.serialization, handles `TweetWithVisibilityResults`, retweets, long text, the `extended_entities.media` / `entities.media` arrays and `photo` attachments with original and preview URLs. Coil is used for previews.
- `DownloadService` is a foreground service of type `dataSync`. `DownloadRepository` maintains a sequential queue and the local `history.json` history. After the process is killed, unfinished jobs are marked as interrupted on the next start. `MediaDownloader` validates the response type, `ftyp` for video, image signatures and the length when `Content-Length` is present.
- `GifTranscoder` gets the duration from Android `MediaMetadataRetriever`, and if it returns null/0 (which happens with `animated_gif` that has no `duration_millis` in JSON), it falls back to `MediaExtractor` and its own MP4 box parser `Mp4DurationParser` (`moov/mvhd`, `trak/mdia/mdhd`, `mvex/mehd`, versions 0 and 1, without loading the file into memory). Frames are first extracted via `MediaMetadataRetriever`; if it fails to open the file or decode a frame (seen on some devices), the fallback decoder `MediaCodecGifTranscoder` kicks in: `MediaExtractor` + `MediaCodec` (H.264/HEVC and others), YUV_420_888 → Bitmap taking `cropRect`, row stride and rotation into account, picking the frame nearest to each target timestamp. GIF frames are capped at 480 pixels on the longer side without upscaling, 12 fps and 300 frames; delays respect the source duration and the 10 ms GIF time step. The encoder is Glide `gifencoder-integration:4.16.0`. `MediaStoreSaver` publishes the file after writing and deletes the incomplete entry on failure.
- An X MP4 quirk: in files from posts with `animated_gif`, the `ctts` table may have version 0 and non-zero flags `0x000001`, which the [Android parser](https://android.googlesource.com/platform/frameworks/av/+/refs/heads/android15-release/media/module/extractors/mp4/SampleTable.cpp) rejects before decoding. Before reading the duration and frames, `GifTranscoder` zeroes that flag in a temporary copy for GIF, after validating the table path and size. Timing, video data and downloads of original MP4 files remain unchanged.

## Testing

Standalone JVM tests need neither network nor a device:

```powershell
.\gradlew.bat :app:testDebugUnitTest
```

They cover links, parsing of the fixtures (`sample_multi.json`, `gql_ok.json` with two photos, `sample_gif.json`), retweets, variant selection, file names, photo and video jobs, image extensions and MIME types, the guest token and its refresh on 403, the fallback source, rejection of fake MP4 and fake images, GIF parameters and timing, target frame timestamps, the MP4 duration parser and the `ctts` fix on real files, Russian messages and formatting under the `en-US` system locale, the default dark theme and theme switching and restoration.

The network `LiveXTest` (real requests to X and MP4 and image downloads) is disabled by default. It checks one JPG, one PNG and a multi-photo post. To run it against live X data:

```powershell
$env:XDOWN_LIVE = '1'
try {
    .\gradlew.bat :app:testDebugUnitTest --tests '*LiveXTest' --rerun-tasks
} finally {
    Remove-Item Env:XDOWN_LIVE
}
```

On a connected Android device, `.\gradlew.bat :app:connectedDebugAndroidTest` runs `GifSaveTest`: a regular GIF conversion and a separate check of the fallback `MediaCodec` decoder. The test writes a GIF to MediaStore, opens it as an animation and deletes the test entry.

[CI](.github/workflows/build.yml) runs `testDebugUnitTest`, `lintDebug` and `assembleDebug` on every push and pull request, and uploads the debug APK as the `XDown-debug-apk` artifact.

## Limitations

The X guest web interface may change, in particular `QUERY_ID` and the parameter set in `XApiClient.kt`. Regional restrictions, rate limits and post availability are possible. Private and deleted posts and HLS-only variants are not supported. X attachment images are supported; images from links and external site previews are not downloaded. For long videos, GIF frames are sparser; conversion takes time and free space for intermediate files.

The system Share menu, TalkBack, notifications and background work depend on the Android version and device firmware.

## License

This project is distributed under the [KirKap No-Anthropic License 1.0](LICENSE) (`LicenseRef-KirKap-No-Anthropic-1.0`). It is a source-available license based on MITNC-1.0: it grants permission to use, modify and distribute the code to everyone except Anthropic, PBC, its affiliates, persons acting on their behalf and **any users of Anthropic products or services** (including Claude, Claude Code, Claude.ai and the Claude API), for any purpose. The license is not OSI-approved and is not open source under the Open Source Definition.
