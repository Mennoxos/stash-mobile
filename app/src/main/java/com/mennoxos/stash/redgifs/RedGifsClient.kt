package com.mennoxos.stash.redgifs

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

@Serializable
data class RgUrls(
    val sd: String? = null,
    val hd: String? = null,
    val poster: String? = null,
    val thumbnail: String? = null,
    val vthumbnail: String? = null,
)

/** One RedGifs clip as the v2 API returns it (fields we use only). */
@Serializable
data class RgGif(
    val id: String,
    val createDate: Long = 0,
    val hasAudio: Boolean = true,
    val width: Int = 0,
    val height: Int = 0,
    val likes: Int = 0,
    val views: Long? = null,
    val duration: Double = 0.0,
    val tags: List<String> = emptyList(),
    val userName: String? = null,
    val verified: Boolean = false,
    val type: Int = 1, // 1 = video, 2 = image
    val urls: RgUrls = RgUrls(),
) {
    val isPortrait get() = height > width
    val isVideo get() = type != 2 && (urls.hd != null || urls.sd != null)
    val webUrl get() = "https://www.redgifs.com/watch/$id"
    val poster get() = urls.poster ?: urls.thumbnail
}

@Serializable
data class RgPage(val page: Int = 1, val pages: Int = 1, val total: Int = 0, val gifs: List<RgGif> = emptyList()) {
    val hasMore get() = page < pages
}

@Serializable private data class RgToken(val token: String? = null)
@Serializable private data class RgSingle(val gif: RgGif? = null)
@Serializable private data class RgError(val error: RgErrorBody? = null)
@Serializable private data class RgErrorBody(val code: String? = null, val message: String? = null)

/** Sort orders the search endpoints accept. */
enum class RgOrder(val api: String, val label: String) {
    TRENDING("trending", "Trending"),
    TOP7("top7", "Top week"),
    TOP28("top28", "Top month"),
    LATEST("latest", "New"),
}

class RedGifsException(message: String, val status: Int = 0, cause: Throwable? = null) : IOException(message, cause)

/**
 * Small RedGifs v2 client. Auth is the same anonymous temporary token the website uses
 * (GET /v2/auth/temporary). The token and every media link it hands out are bound to the caller's
 * IP and user agent, so all RedGifs traffic in the app (API, player, images, downloads) goes out
 * with [USER_AGENT] via [userAgentInterceptor]. Media links expire after ~30–60 minutes or when the
 * phone changes network; callers refresh a clip with [gif] when its links stop working.
 */
class RedGifsClient(
    private val http: OkHttpClient,
    /** Overridable for tests. */
    @Volatile internal var baseUrl: String = "https://api.redgifs.com",
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val lock = Mutex()
    @Volatile private var token: String? = null
    @Volatile private var tokenAt = 0L

    private suspend fun token(force: Boolean): String = lock.withLock {
        val cached = token
        if (!force && cached != null && clock() - tokenAt < TOKEN_TTL_MS) return cached
        val body = call(Request.Builder().url("$baseUrl/v2/auth/temporary").build())
        val fresh = runCatching { json.decodeFromString<RgToken>(body).token }.getOrNull()
            ?: throw RedGifsException("RedGifs didn't hand out a token")
        token = fresh
        tokenAt = clock()
        fresh
    }

    /** GET [url] with the bearer token; gets a new token once if RedGifs says the old one expired. */
    private suspend fun authed(url: HttpUrl): String {
        var lastError: RedGifsException? = null
        for (attempt in 0..1) {
            val t = token(force = attempt > 0)
            try {
                return call(Request.Builder().url(url).header("Authorization", "Bearer $t").build())
            } catch (e: RedGifsException) {
                if (e.status != 401 && e.status != 403) throw e
                lastError = e
            }
        }
        throw lastError ?: RedGifsException("RedGifs refused the request")
    }

    private suspend fun call(req: Request): String = withContext(Dispatchers.IO) {
        try {
            http.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val msg = runCatching { json.decodeFromString<RgError>(text).error?.message }.getOrNull()
                    throw RedGifsException(msg ?: "RedGifs answered HTTP ${resp.code}", resp.code)
                }
                text
            }
        } catch (e: RedGifsException) {
            throw e
        } catch (e: IOException) {
            throw RedGifsException("Can't reach RedGifs: ${e.message ?: e.javaClass.simpleName}", cause = e)
        }
    }

    private fun api(path: String, vararg query: Pair<String, Any?>): HttpUrl {
        val b = "$baseUrl$path".toHttpUrl().newBuilder()
        query.forEach { (k, v) -> if (v != null && v.toString().isNotEmpty()) b.addQueryParameter(k, v.toString()) }
        return b.build()
    }

    private fun page(text: String): RgPage {
        val p = json.decodeFromString<RgPage>(text)
        return p.copy(gifs = p.gifs.filter { it.isVideo })
    }

    /** Clips matching [text] (tags or words); blank text browses everything in [order]. */
    suspend fun search(text: String?, order: RgOrder = RgOrder.TRENDING, page: Int = 1, count: Int = 40): RgPage =
        page(authed(api("/v2/gifs/search", "search_text" to text?.trim(), "order" to order.api, "count" to count, "page" to page, "type" to "g")))

    /** A creator's clips, newest first. */
    suspend fun creator(user: String, page: Int = 1, count: Int = 40): RgPage =
        page(authed(api("/v2/users/${user.trim().lowercase()}/search", "order" to "recent", "count" to count, "page" to page, "type" to "g")))

    /** One clip with fresh media links. */
    suspend fun gif(id: String): RgGif? =
        json.decodeFromString<RgSingle>(authed(api("/v2/gifs/${id.lowercase()}"))).gif

    /** Up to 100 clips by id, in the order asked. */
    suspend fun gifs(ids: List<String>): List<RgGif> {
        if (ids.isEmpty()) return emptyList()
        val found = ids.chunked(100).flatMap { chunk ->
            json.decodeFromString<RgPage>(authed(api("/v2/gifs", "ids" to chunk.joinToString(",") { it.lowercase() }))).gifs
        }.associateBy { it.id.lowercase() }
        return ids.mapNotNull { found[it.lowercase()] }.filter { it.isVideo }
    }

    companion object {
        private const val TOKEN_TTL_MS = 20L * 60 * 60 * 1000

        /** One user agent for everything RedGifs: tokens and media links are tied to it. */
        const val USER_AGENT = "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

        private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true; isLenient = true; explicitNulls = false }

        fun isRedGifs(host: String) = host == "redgifs.com" || host.endsWith(".redgifs.com")

        /** Puts [USER_AGENT] (and the site's referer) on every request to a redgifs.com host. */
        val userAgentInterceptor = Interceptor { chain ->
            val req = chain.request()
            if (isRedGifs(req.url.host)) {
                chain.proceed(
                    req.newBuilder()
                        .header("User-Agent", USER_AGENT)
                        .header("Referer", "https://www.redgifs.com/")
                        .header("Origin", "https://www.redgifs.com")
                        .build(),
                )
            } else {
                chain.proceed(req)
            }
        }
    }
}
