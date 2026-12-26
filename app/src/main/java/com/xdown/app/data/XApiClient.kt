package com.xdown.app.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/**
 * Клиент публичных данных X: GraphQL TweetResultByRestId с гостевым токеном,
 * при ошибке — резервный cdn.syndication.twimg.com.
 */
class XApiClient(
    private val http: OkHttpClient = defaultHttpClient(),
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    @Volatile
    private var guestToken: String? = null
    private val tokenLock = Any()

    /**
     * Загружает и разбирает пост. Блокирующий вызов — вызывать с IO-диспетчера.
     * Если GraphQL недоступен, пробует syndication; если и он не сработал — пробрасывает исходную ошибку GraphQL.
     */
    fun fetchTweet(tweetId: String, canonicalUrl: String): ParsedPost {
        val url = canonicalUrl.ifBlank { "https://x.com/i/status/$tweetId" }
        val graphqlError: Exception
        try {
            return fetchViaGraphql(tweetId, url)
        } catch (e: Exception) {
            graphqlError = e
        }
        return try {
            fetchViaSyndication(tweetId, url)
        } catch (e: Exception) {
            throw graphqlError
        }
    }

    // --------------------------------------------------------------- GraphQL

    private fun fetchViaGraphql(tweetId: String, canonicalUrl: String): ParsedPost {
        var refreshed = false
        while (true) {
            val token = getGuestToken(forceRefresh = refreshed)
            val request = Request.Builder()
                .url(buildGraphqlUrl(tweetId))
                .header("Authorization", "Bearer $BEARER_TOKEN")
                .header("x-guest-token", token)
                .header("User-Agent", BROWSER_USER_AGENT)
                .header("Referer", "https://x.com/")
                .header("Accept", "*/*")
                .get()
                .build()

            val response = http.newCall(request).execute()
            val code = response.code
            val body = response.use { it.body?.string().orEmpty() }

            if (code == 403 && !refreshed) {
                invalidateToken(token)
                refreshed = true
                continue
            }
            if (code != 200) throw mapHttpError(code)

            val root = try {
                json.parseToJsonElement(body)
            } catch (e: Exception) {
                throw XDownException(ErrorCode.GRAPHQL_BAD_RESPONSE)
            }
            return TweetParser.parseGraphql(root, tweetId, canonicalUrl)
        }
    }

    private fun getGuestToken(forceRefresh: Boolean): String = synchronized(tokenLock) {
        val cached = guestToken
        if (!forceRefresh && !cached.isNullOrBlank()) return cached
        val fresh = activateGuestToken()
        guestToken = fresh
        fresh
    }

    private fun invalidateToken(used: String) = synchronized(tokenLock) {
        if (guestToken == used) guestToken = null
    }

    private fun activateGuestToken(): String {
        val request = Request.Builder()
            .url(ACTIVATE_URL)
            .post(ByteArray(0).toRequestBody("text/plain".toMediaType()))
            .header("Authorization", "Bearer $BEARER_TOKEN")
            .header("User-Agent", BROWSER_USER_AGENT)
            .header("Accept", "*/*")
            .build()
        val response = http.newCall(request).execute()
        val code = response.code
        val body = response.use { it.body?.string().orEmpty() }
        if (code != 200) throw XDownException(ErrorCode.GRAPHQL_NO_TOKEN, code.toString())
        val token = try {
            (json.parseToJsonElement(body) as? JsonObject)?.stringOrNull("guest_token")
        } catch (e: Exception) {
            null
        }
        if (token.isNullOrBlank()) throw XDownException(ErrorCode.GRAPHQL_NO_TOKEN_EMPTY)
        return token
    }

    private fun buildGraphqlUrl(tweetId: String): String {
        val variables = buildJsonObject {
            put("tweetId", tweetId)
            put("withCommunity", false)
            put("includePromotedContent", false)
            put("withVoice", false)
        }.toString()
        return "$GRAPHQL_BASE/$QUERY_ID/TweetResultByRestId".toHttpUrl().newBuilder()
            .addQueryParameter("variables", variables)
            .addQueryParameter("features", FEATURES_JSON)
            .addQueryParameter("fieldToggles", FIELD_TOGGLES_JSON)
            .build()
            .toString()
    }

    // ----------------------------------------------------------- Syndication

    private fun fetchViaSyndication(tweetId: String, canonicalUrl: String): ParsedPost {
        val token = SyndicationToken.generate(tweetId)
        val url = SYNDICATION_URL.toHttpUrl().newBuilder()
            .addQueryParameter("id", tweetId)
            .addQueryParameter("lang", "ru")
            .addQueryParameter("token", token)
            .build()
            .toString()
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Googlebot")
            .header("Accept", "*/*")
            .get()
            .build()
        val response = http.newCall(request).execute()
        val code = response.code
        val body = response.use { it.body?.string().orEmpty() }
        if (code != 200) throw XDownException(ErrorCode.SYNDICATION_UNAVAILABLE, code.toString())
        val root = try {
            json.parseToJsonElement(body)
        } catch (e: Exception) {
            throw XDownException(ErrorCode.SYNDICATION_BAD_RESPONSE)
        }
        return TweetParser.parseSyndication(root, tweetId, canonicalUrl)
    }

    private fun mapHttpError(code: Int): XDownException = when (code) {
        401, 403 -> XDownException(ErrorCode.HTTP_FORBIDDEN, code.toString())
        404 -> XDownException(ErrorCode.TWEET_NOT_FOUND)
        429 -> XDownException(ErrorCode.RATE_LIMITED)
        else -> XDownException(ErrorCode.HTTP_ERROR, code.toString())
    }

    companion object {
        const val BEARER_TOKEN =
            "AAAAAAAAAAAAAAAAAAAAANRILgAAAAAAnNwIzUejRCOuH5E6I8xnZz4puTs%3D1Zv7ttfk8LF81IUq16cHjhLTvJu4FA33AGWWjCpTnA"
        const val BROWSER_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
        const val QUERY_ID = "2ICDjqPd81tulZcYrtpTuQ"
        const val ACTIVATE_URL = "https://api.x.com/1.1/guest/activate.json"
        const val GRAPHQL_BASE = "https://x.com/i/api/graphql"
        const val SYNDICATION_URL = "https://cdn.syndication.twimg.com/tweet-result"
        const val FIELD_TOGGLES_JSON = """{"withArticleRichContentState":false}"""
        const val FEATURES_JSON =
            """{"creator_subscriptions_tweet_preview_api_enabled":true,"tweetypie_unmention_optimization_enabled":true,"responsive_web_edit_tweet_api_enabled":true,"graphql_is_translatable_rweb_tweet_is_translatable_enabled":true,"view_counts_everywhere_api_enabled":true,"longform_notetweets_consumption_enabled":true,"responsive_web_twitter_article_tweet_consumption_enabled":false,"tweet_awards_web_tipping_enabled":false,"freedom_of_speech_not_reach_fetch_enabled":true,"standardized_nudges_misinfo":true,"tweet_with_visibility_results_prefer_gql_limited_actions_policy_enabled":true,"longform_notetweets_rich_text_read_enabled":true,"longform_notetweets_inline_media_enabled":true,"responsive_web_graphql_exclude_directive_enabled":true,"verified_phone_label_enabled":false,"responsive_web_media_download_video_enabled":false,"responsive_web_graphql_skip_user_profile_image_extensions_enabled":false,"responsive_web_graphql_timeline_navigation_enabled":true,"responsive_web_enhance_cards_enabled":false}"""

        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .callTimeout(45, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }
}
