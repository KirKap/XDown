package com.xdown.app.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject

/**
 * Чистые функции разбора ответов X (GraphQL TweetResultByRestId и syndication tweet-result).
 */
object TweetParser {

    private val DIMENSION_REGEX = Regex("/(\\d{2,4})x(\\d{2,4})/")
    private const val BITRATE_THRESHOLD_720 = 1_500_000

    // ---------------------------------------------------------------- GraphQL

    fun parseGraphql(root: JsonElement, tweetId: String, canonicalUrl: String): ParsedPost {
        val tweetResult = root.objOrNull()?.get("data").objOrNull()?.get("tweetResult").objOrNull()
            ?: throw XDownException(ErrorCode.TWEET_LOOKUP_FAILED)
        val raw = tweetResult["result"]
        if (raw == null || raw is JsonNull) throw TweetUnavailableException()
        val obj = raw as? JsonObject ?: throw TweetUnavailableException()
        val tweet = resolveTweet(obj, allowRetweet = true)
        return parseTweetObject(tweet, tweetId, canonicalUrl)
    }

    private fun resolveTweet(obj: JsonObject, allowRetweet: Boolean): JsonObject {
        when (obj.stringOrNull("__typename")) {
            "TweetWithVisibilityResults" -> {
                val inner = obj["tweet"] as? JsonObject ?: throw TweetUnavailableException()
                return resolveTweet(inner, allowRetweet)
            }
            "TweetUnavailable", "TweetTombstone" -> throw TweetUnavailableException()
        }
        if (allowRetweet) {
            val outerLegacy = obj["legacy"].objOrNull()
            val retweeted = outerLegacy?.get("retweeted_status_result").objOrNull()?.get("result")
            if (retweeted is JsonObject) {
                val type = retweeted.stringOrNull("__typename")
                if (type != "TweetUnavailable" && type != "TweetTombstone") {
                    try {
                        return resolveTweet(retweeted, allowRetweet = false)
                    } catch (e: TweetUnavailableException) {
                        // оригинал ретвита недоступен — пробуем разобрать внешний объект
                    }
                }
            }
        }
        if (obj["legacy"] !is JsonObject) throw TweetUnavailableException()
        return obj
    }

    private fun parseTweetObject(tweet: JsonObject, tweetId: String, canonicalUrl: String): ParsedPost {
        val legacy = tweet["legacy"].objOrNull() ?: throw TweetUnavailableException()

        val noteText = tweet["note_tweet"].objOrNull()
            ?.get("note_tweet_results").objOrNull()
            ?.get("result").objOrNull()
            ?.stringOrNull("text")
        val fullText = legacy.stringOrNull("full_text").orEmpty()
        val text = if (!noteText.isNullOrBlank()) noteText else fullText

        val userResult = tweet["core"].objOrNull()
            ?.get("user_results").objOrNull()
            ?.get("result").objOrNull()
        val author = parseAuthor(userResult)

        val extended = legacy["extended_entities"].objOrNull()?.get("media") as? JsonArray
        val entities = legacy["entities"].objOrNull()?.get("media") as? JsonArray
        val rawMedia: List<JsonElement> = when {
            extended != null && extended.isNotEmpty() -> extended
            entities != null && entities.isNotEmpty() -> entities
            extended != null -> extended
            else -> emptyList()
        }
        val media = rawMedia.mapIndexedNotNull { index, element ->
            (element as? JsonObject)?.let { parseMediaObject(it, index) }
        }

        return ParsedPost(
            tweetId = tweetId,
            authorName = author.first,
            authorHandle = author.second,
            authorAvatarUrl = author.third,
            text = text,
            media = media.distinctBy { it.id },
            canonicalUrl = canonicalUrl.ifBlank { "https://x.com/i/status/$tweetId" },
        )
    }

    private fun parseAuthor(user: JsonObject?): Triple<String, String, String?> {
        if (user == null) return Triple("", "", null)
        val legacy = user["legacy"].objOrNull()
        val core = user["core"].objOrNull()
        val avatarObj = user["avatar"].objOrNull()
        val name = legacy?.stringOrNull("name")?.takeIf { it.isNotBlank() }
            ?: core?.stringOrNull("name")?.takeIf { it.isNotBlank() }
            ?: ""
        val handle = legacy?.stringOrNull("screen_name")?.takeIf { it.isNotBlank() }
            ?: core?.stringOrNull("screen_name")?.takeIf { it.isNotBlank() }
            ?: ""
        val rawAvatar = legacy?.stringOrNull("profile_image_url_https")
            ?: core?.stringOrNull("profile_image_url_https")
            ?: core?.stringOrNull("avatar_url")
            ?: avatarObj?.stringOrNull("image_url")
        val avatar = rawAvatar?.replace("_normal.", "_400x400.")
        return Triple(name, handle, avatar)
    }

    private fun parseMediaObject(obj: JsonObject, index: Int): MediaItem? {
        val type = when (obj.stringOrNull("type")) {
            "video" -> MediaType.VIDEO
            "animated_gif" -> MediaType.GIF
            "photo" -> MediaType.IMAGE
            else -> return null
        }
        val id = obj.stringOrNull("id_str")?.takeIf { it.isNotBlank() }
            ?: obj.stringOrNull("id")?.takeIf { it.isNotBlank() }
            ?: return null
        if (type == MediaType.IMAGE) return parseImageObject(obj, id)
        val videoInfo = obj["video_info"].objOrNull() ?: return null
        val variants = parseVariants(videoInfo["variants"] as? JsonArray)
        if (variants.isEmpty()) return null

        val previewUrl = obj.stringOrNull("media_url_https").orEmpty()
        val original = obj["original_info"].objOrNull()
        val width = original?.intOrNull("width")?.takeIf { it > 0 }
            ?: variants.firstNotNullOfOrNull { it.width }
            ?: 0
        val height = original?.intOrNull("height")?.takeIf { it > 0 }
            ?: variants.firstNotNullOfOrNull { it.height }
            ?: 0
        val duration = videoInfo.longOrNull("duration_millis")?.takeIf { it > 0 }

        return MediaItem(
            id = id,
            type = type,
            previewUrl = previewUrl,
            durationMs = duration,
            width = width,
            height = height,
            variants = variants,
        )
    }

    private fun parseImageObject(obj: JsonObject, id: String): MediaItem? {
        val rawUrl = obj.stringOrNull("media_url_https")
            ?: obj.stringOrNull("media_url")
            ?: return null
        val url = if (rawUrl.startsWith("http://")) "https://" + rawUrl.removePrefix("http://") else rawUrl
        if (!url.startsWith("https://")) return null
        val original = obj["original_info"].objOrNull()
        val large = obj["sizes"].objOrNull()?.get("large").objOrNull()
        val width = original?.intOrNull("width")?.takeIf { it > 0 }
            ?: large?.intOrNull("w")?.takeIf { it > 0 }
            ?: 0
        val height = original?.intOrNull("height")?.takeIf { it > 0 }
            ?: large?.intOrNull("h")?.takeIf { it > 0 }
            ?: 0
        val originalUrl = withImageVariant(url, "orig")
        return MediaItem(
            id = id,
            type = MediaType.IMAGE,
            previewUrl = withImageVariant(url, "large"),
            width = width,
            height = height,
            variants = listOf(
                VideoVariant(
                    url = originalUrl,
                    width = width.takeIf { it > 0 },
                    height = height.takeIf { it > 0 },
                ),
            ),
        )
    }
    /** Меняет параметр name у ссылки pbs.twimg.com, сохраняя остальные параметры (например, format). */
    fun withImageVariant(url: String, name: String): String {
        if (!url.contains("pbs.twimg.com/")) return url
        val base = url.substringBefore('?')
        val params = url.substringAfter('?', "")
            .split('&')
            .filter { it.isNotBlank() && !it.startsWith("name=") }
            .toMutableList()
        params.add("name=$name")
        return "$base?${params.joinToString("&")}"
    }
    private fun parseVariants(array: JsonArray?): List<VideoVariant> {
        if (array == null) return emptyList()
        return array.mapNotNull { element ->
            val variant = element as? JsonObject ?: return@mapNotNull null
            if (variant.stringOrNull("content_type") != "video/mp4") return@mapNotNull null
            val url = variant.stringOrNull("url")?.takeIf { it.startsWith("http") } ?: return@mapNotNull null
            val bitrate = variant.longOrNull("bitrate")?.toInt() ?: 0
            val dims = parseDimensions(url)
            VideoVariant(
                url = url,
                bitrate = bitrate,
                width = dims?.first,
                height = dims?.second,
            )
        }
    }

    /** Размеры варианта из URL вида .../vid/1280x720/xxx.mp4. */
    fun parseDimensions(url: String?): Pair<Int, Int>? {
        if (url.isNullOrBlank()) return null
        val match = DIMENSION_REGEX.find(url) ?: return null
        val w = match.groupValues[1].toIntOrNull() ?: return null
        val h = match.groupValues[2].toIntOrNull() ?: return null
        if (w <= 0 || h <= 0) return null
        return w to h
    }

    // ------------------------------------------------------------ Syndication

    fun parseSyndication(root: JsonElement, tweetId: String, canonicalUrl: String): ParsedPost {
        val obj = root.objOrNull() ?: throw XDownException(ErrorCode.SYNDICATION_EMPTY)
        if (obj.isEmpty() || obj.stringOrNull("__typename") == "TweetTombstone" || obj.stringOrNull("type") == "tombstone" ||
            obj["tombstone"] != null || obj.stringOrNull("error") != null
        ) {
            throw TweetUnavailableException()
        }

        val text = obj.stringOrNull("text") ?: obj.stringOrNull("full_text") ?: ""
        val user = obj["user"].objOrNull()
        val name = user?.stringOrNull("name").orEmpty()
        val handle = user?.stringOrNull("screen_name").orEmpty()
        val avatar = user?.stringOrNull("profile_image_url_https")?.replace("_normal.", "_400x400.")
            ?: user?.stringOrNull("profile_image_url")

        val details = obj["mediaDetails"] as? JsonArray
        val media = details?.mapIndexedNotNull { index, element ->
            val mediaObj = element as? JsonObject ?: return@mapIndexedNotNull null
            val enriched = if (mediaObj.stringOrNull("id_str") == null && mediaObj["id"] == null) {
                JsonObject(mediaObj + ("id_str" to kotlinx.serialization.json.JsonPrimitive("m${index + 1}")))
            } else {
                mediaObj
            }
            parseMediaObject(enriched, index)
        } ?: emptyList()

        return ParsedPost(
            tweetId = tweetId,
            authorName = name,
            authorHandle = handle,
            authorAvatarUrl = avatar,
            text = text,
            media = media.distinctBy { it.id },
            canonicalUrl = canonicalUrl.ifBlank { "https://x.com/i/status/$tweetId" },
        )
    }

    // -------------------------------------------------------- Выбор качества

    /**
     * Выбирает MP4-вариант по качеству.
     * BEST — максимальный bitrate; P720/P480 — лучший (максимальный bitrate) среди вариантов с высотой ≤ лимита,
     * если подходящих по высоте нет — минимальный по высоте; если высоты неизвестны — отсечение по bitrate.
     */
    fun selectVariant(media: MediaItem, quality: Quality): VideoVariant? {
        val variants = media.variants.filter { it.url.isNotBlank() }
        if (variants.isEmpty()) return null
        return when (quality) {
            Quality.BEST -> variants.maxByOrNull { it.bitrate }
            Quality.P720 -> selectByHeight(variants, 720)
            Quality.P480 -> selectByHeight(variants, 480)
        }
    }

    private fun selectByHeight(variants: List<VideoVariant>, limit: Int): VideoVariant {
        val withHeight = variants.filter { (it.height ?: 0) > 0 }
        if (withHeight.isNotEmpty()) {
            val fitting = withHeight.filter { (it.height ?: 0) <= limit }
            if (fitting.isNotEmpty()) return fitting.maxByOrNull { it.bitrate }!!
            return withHeight.minWithOrNull(compareBy<VideoVariant> { it.height }.thenBy { it.bitrate })!!
        }
        val compatible = if (limit >= 720) {
            variants.filter { it.bitrate >= BITRATE_THRESHOLD_720 }
        } else {
            variants.filter { it.bitrate in 1 until BITRATE_THRESHOLD_720 }
        }
        return compatible.maxByOrNull { it.bitrate } ?: variants.minByOrNull { it.bitrate }!!
    }
}
