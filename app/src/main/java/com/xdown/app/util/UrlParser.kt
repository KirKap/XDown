package com.xdown.app.util

/** Результат разбора ссылки на пост X. */
data class TweetLink(
    val tweetId: String,
    /** Нормализованная ссылка вида https://x.com/<user>/status/<id> или https://x.com/i/status/<id>. */
    val canonicalUrl: String,
    val author: String? = null,
)

object UrlParser {

    /**
     * Ищет ссылку на пост X/Twitter в произвольном тексте.
     * Поддерживает x.com, twitter.com, mobile.twitter.com, www., /<user>/status/<id>,
     * /i/status/<id>, /i/web/status/<id>, query и fragment.
     */
    private val LINK_REGEX = Regex(
        pattern = "(?i)(?<![A-Za-z0-9._/@-])(?:https?://)?(?:(?:www|mobile)\\.)?(?:x\\.com|twitter\\.com)/" +
            "(?:([A-Za-z0-9_]{1,15})|(i(?:/web)?))/status(?:es)?/(\\d{1,25})(?![A-Za-z0-9_])"
    )

    private val TRAILING_PUNCTUATION = charArrayOf('.', ',', ';', ':', '!', '?', ')', ']', '}', '»', '"', '\'')

    fun parseTweetLink(input: String?): TweetLink? {
        val text = input?.trim().orEmpty()
        if (text.isEmpty()) return null
        val match = LINK_REGEX.find(text) ?: return null
        val id = match.groupValues[3].trimStart('0')
        if (id.isEmpty() || id.length > 19) return null
        val user = match.groupValues[1]
        val author = user.takeIf { it.isNotEmpty() && !it.equals("i", true) && !it.equals("web", true) }
        val canonical = if (author != null) {
            "https://x.com/$author/status/$id"
        } else {
            "https://x.com/i/status/$id"
        }
        return TweetLink(tweetId = id, canonicalUrl = canonical, author = author)
    }

    /**
     * Возвращает саму ссылку из текста (для подстановки в поле ввода), либо null.
     */
    fun extractUrl(input: String?): String? {
        val text = input?.trim().orEmpty()
        if (text.isEmpty()) return null
        val match = LINK_REGEX.find(text) ?: return null
        val raw = match.value.trimEnd(*TRAILING_PUNCTUATION)
        return raw
    }
}
