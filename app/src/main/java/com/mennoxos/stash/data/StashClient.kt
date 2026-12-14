package com.mennoxos.stash.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

class StashException(message: String, cause: Throwable? = null) : IOException(message, cause)

val StashJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
    coerceInputValues = true
    explicitNulls = false
    encodeDefaults = false
}

/**
 * Minimal GraphQL client for Stash. Every request (GraphQL, images, video) carries the
 * ApiKey header through [authInterceptor], so the same OkHttp client is shared with Coil and Media3.
 */
class StashClient {
    @Volatile var server: ServerConfig = ServerConfig("", "")
        private set

    fun configure(cfg: ServerConfig) {
        server = cfg.copy(url = normalizeUrl(cfg.url))
    }

    private val authInterceptor = Interceptor { chain ->
        val req = chain.request()
        val cfg = server
        val sameHost = cfg.url.isNotBlank() && req.url.toString().startsWith(cfg.url)
        if (sameHost && cfg.apiKey.isNotBlank() && req.header("ApiKey") == null) {
            chain.proceed(req.newBuilder().header("ApiKey", cfg.apiKey).build())
        } else {
            chain.proceed(req)
        }
    }

    /** Shared HTTP client: GraphQL, Coil images and Media3 streams. */
    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .addInterceptor(authInterceptor)
        .addInterceptor(com.mennoxos.stash.redgifs.RedGifsClient.userAgentInterceptor)
        .build()

    /** Turns a server path or an absolute URL from Stash into a URL on the configured server. */
    fun resolve(pathOrUrl: String?): String? {
        if (pathOrUrl.isNullOrBlank()) return null
        val base = server.url
        if (pathOrUrl.startsWith("http://") || pathOrUrl.startsWith("https://")) {
            // Stash builds absolute URLs from the request host, which is already right.
            // stash-social stores URLs as the browser saw them (e.g. localhost): re-root those paths.
            val path = pathOrUrl.substringAfter("://").substringAfter('/', "")
            val looksLocal = Regex("^https?://(localhost|127\\.0\\.0\\.1)(:\\d+)?/").containsMatchIn(pathOrUrl)
            return if (looksLocal && base.isNotBlank()) "$base/$path" else pathOrUrl
        }
        return if (pathOrUrl.startsWith("/")) base + pathOrUrl else "$base/$pathOrUrl"
    }

    suspend fun query(query: String, variables: JsonObject = JsonObject(emptyMap())): JsonObject =
        withContext(Dispatchers.IO) {
            val cfg = server
            if (cfg.url.isBlank()) throw StashException("No server configured")
            val body = buildJsonObject {
                put("query", query)
                put("variables", variables)
            }.toString().toRequestBody(JSON_TYPE)
            val req = Request.Builder().url(cfg.url + "/graphql").post(body).build()
            val text = try {
                http.newCall(req).execute().use { resp ->
                    val t = resp.body?.string().orEmpty()
                    if (resp.code == 401 || resp.code == 403) throw StashException("The server refused the API key (HTTP ${resp.code})")
                    if (!resp.isSuccessful && t.isBlank()) throw StashException("HTTP ${resp.code} from ${cfg.url}")
                    t
                }
            } catch (e: StashException) {
                throw e
            } catch (e: IOException) {
                throw StashException("Can't reach ${cfg.url}: ${e.message ?: e.javaClass.simpleName}", e)
            }
            val root = try {
                StashJson.parseToJsonElement(text).jsonObject
            } catch (e: Exception) {
                throw StashException("Unexpected answer from the server (is this the Stash address?)", e)
            }
            val errors = root["errors"]
            if (errors != null && errors !is JsonNull && errors.jsonArray.isNotEmpty()) {
                val msg = errors.jsonArray.first().jsonObject["message"]?.jsonPrimitive?.content ?: "GraphQL error"
                throw StashException(msg)
            }
            (root["data"] as? JsonObject) ?: JsonObject(emptyMap())
        }

    suspend inline fun <reified T> get(query: String, variables: JsonObject, field: String): T {
        val data = query(query, variables)
        val el: JsonElement = data[field] ?: JsonNull
        return StashJson.decodeFromJsonElement(el)
    }

    companion object {
        private val JSON_TYPE = "application/json; charset=utf-8".toMediaType()

        fun normalizeUrl(raw: String): String {
            var u = raw.trim().trimEnd('/')
            if (u.isEmpty()) return u
            if (!u.startsWith("http://") && !u.startsWith("https://")) u = "http://$u"
            if (u.endsWith("/graphql")) u = u.removeSuffix("/graphql")
            return u
        }
    }
}
