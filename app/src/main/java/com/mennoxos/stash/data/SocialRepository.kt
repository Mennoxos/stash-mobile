package com.mennoxos.stash.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.util.UUID

// Reads the Stash Social plugin's save (configuration.plugins["stash-social"].store), which the browser
// plugin mirrors to the server. The app shows the active save slot's feed, stories and profiles, and can
// like and comment as "me". Writes keep every other field untouched and bump the slot's `updated` time,
// so the browser plugin picks them up on its next pull (newest slot wins).

data class SocialAccount(
    val id: String,
    val name: String,
    val handle: String,
    val avatar: String?,
    val bio: String,
    val verified: Boolean,
)

data class SocialMedia(val kind: String, val id: String, val title: String, val thumb: String?, val src: String?) {
    val isVideo get() = kind == "scene" || (kind == "video")
}

data class SocialComment(val id: String, val author: String, val text: String, val ts: Long, val replyTo: String?)

data class SocialPost(
    val id: String,
    val author: String,
    val caption: String,
    val media: List<SocialMedia>,
    val ts: Long,
    val likes: Map<String, String>,
    val comments: List<SocialComment>,
    val place: String,
    val mood: String,
    val pinned: Boolean,
    val repostOf: String?,
    val views: Long?,
)

data class SocialStory(val id: String, val author: String, val kind: String, val text: String, val bg: String?, val media: SocialMedia?, val ts: Long)

data class SocialFeed(
    val me: SocialAccount,
    val accounts: Map<String, SocialAccount>,
    val posts: List<SocialPost>,
    val stories: List<SocialStory>,
    val slotName: String,
) {
    fun account(id: String) = accounts[id] ?: if (id == SocialRepository.ME) me else SocialAccount(id, "Unknown", "unknown", null, "", false)
    val videoPosts get() = posts.filter { p -> p.media.any { it.isVideo } }
}

class SocialRepository(private val repo: StashRepository) {
    companion object {
        const val PLUGIN_ID = "stash-social"
        const val ME = "me"
        const val HEART = "❤️"
    }

    private var rawConfig: JsonObject? = null

    private fun JsonElement?.str(): String = (this as? JsonPrimitive)?.contentOrNull ?: ""
    private fun JsonElement?.lng(): Long = (this as? JsonPrimitive)?.longOrNull ?: (this as? JsonPrimitive)?.contentOrNull?.toDoubleOrNull()?.toLong() ?: 0L
    private fun JsonElement?.bool(): Boolean = (this as? JsonPrimitive)?.booleanOrNull ?: false
    private fun JsonElement?.obj(): JsonObject = this as? JsonObject ?: JsonObject(emptyMap())
    private fun JsonElement?.arr(): JsonArray = this as? JsonArray ?: JsonArray(emptyList())

    private fun parseStore(cfg: JsonObject?): JsonObject? {
        val s = cfg?.get("store") ?: return null
        return when (s) {
            is JsonObject -> s
            is JsonPrimitive -> s.contentOrNull?.let { runCatching { StashJson.parseToJsonElement(it) as? JsonObject }.getOrNull() }
            else -> null
        }
    }

    suspend fun load(): SocialFeed? {
        val cfg = repo.pluginConfig(PLUGIN_ID)
        rawConfig = cfg
        val store = parseStore(cfg) ?: return null
        val slots = store["slots"].obj()
        val activeId = store["active"].str().ifEmpty { slots.keys.firstOrNull() ?: return null }
        val slot = slots[activeId].obj()
        val db = slot["db"].obj()
        return parseDb(db, slot["name"].str())
    }

    private fun media(m: JsonElement?): SocialMedia? {
        val o = m as? JsonObject ?: return null
        val kind = o["k"].str().ifEmpty { "image" }
        val id = o["id"].str()
        // Scene URLs are rebuilt from the id: the saved ones carry whatever host the browser used.
        val isStashScene = kind == "scene" && id.isNotEmpty() && !id.startsWith("ext")
        val thumb = if (isStashScene) "/scene/$id/screenshot" else o["thumb"].str().ifEmpty { null }
        val src = if (isStashScene) "/scene/$id/stream" else (o["stream"] ?: o["src"]).str().ifEmpty { null }
        return SocialMedia(kind, id, o["title"].str(), thumb, src)
    }

    private fun parseDb(db: JsonObject, slotName: String): SocialFeed {
        val meO = db["me"].obj()
        val me = SocialAccount(ME, meO["name"].str().ifEmpty { "You" }, meO["handle"].str().ifEmpty { "you" },
            meO["avatar"].str().ifEmpty { null }, meO["bio"].str(), meO["verified"].bool())
        val accounts = mutableMapOf(ME to me)
        db["cast"].obj().forEach { (id, v) ->
            val o = v.obj()
            val av = o["avatar"].str().ifEmpty { null }
                ?: if (!o["custom"].bool()) "/performer/$id/image" else o["image"].str().ifEmpty { null }
            accounts[id] = SocialAccount(id, o["name"].str().ifEmpty { "Unknown" }, o["handle"].str().ifEmpty { o["name"].str().lowercase().replace(" ", "") },
                av, o["bio"].str(), o["verified"].bool())
        }
        val now = System.currentTimeMillis()
        val hiddenFromMe = { author: String ->
            db["blocks"].obj()[ME].obj()[author].bool() || db["blocks"].obj()[author].obj()[ME].bool() || db["mutes"].obj()[ME].obj()[author].bool()
        }
        val posts = db["posts"].arr().mapNotNull { el ->
            val o = el.obj()
            val ts = o["ts"].lng()
            val author = o["author"].str()
            if (author != ME && (ts > now + 1000 || o["hidden"].bool() || hiddenFromMe(author))) return@mapNotNull null
            if (o["vis"].str() == "close" && author != ME && !db["close"].obj()[author].obj()[ME].bool()) return@mapNotNull null
            SocialPost(
                id = o["id"].str(), author = author, caption = o["caption"].str(),
                media = o["media"].arr().mapNotNull { media(it) }, ts = ts,
                likes = o["likes"].obj().mapValues { (_, v) -> if ((v as? JsonPrimitive)?.booleanOrNull == true) HEART else v.str() },
                comments = o["comments"].arr().map { c ->
                    val co = c.obj()
                    SocialComment(co["id"].str(), co["author"].str(), co["text"].str(), co["ts"].lng(), co["replyTo"].str().ifEmpty { null })
                },
                place = o["place"].str(), mood = o["mood"].str(), pinned = o["pinned"].bool(),
                repostOf = o["repostOf"].str().ifEmpty { null },
                views = (o["stats"].obj()["views"] as? JsonPrimitive)?.longOrNull,
            )
        }.sortedByDescending { it.ts }
        val stories = db["stories"].arr().mapNotNull { el ->
            val o = el.obj()
            val ts = o["ts"].lng()
            val keep = o["keep"].bool()
            if (ts > now + 1000 || (!keep && now - ts > 24 * 3600_000L)) return@mapNotNull null
            SocialStory(o["id"].str(), o["author"].str(), o["kind"].str(), o["text"].str(), o["bg"].str().ifEmpty { null }, media(o["media"]), ts)
        }.sortedBy { it.ts }
        return SocialFeed(me, accounts, posts, stories, slotName)
    }

    /** Re-reads the save, applies [change] to the active slot's db, and writes it back. */
    private suspend fun mutate(change: (MutableMap<String, JsonElement>) -> Unit): SocialFeed? {
        val cfg = repo.pluginConfig(PLUGIN_ID) ?: return null
        val store = parseStore(cfg) ?: return null
        val slots = store["slots"].obj()
        val activeId = store["active"].str().ifEmpty { slots.keys.firstOrNull() ?: return null }
        val slot = slots[activeId].obj()
        val db = slot["db"].obj().toMutableMap()
        change(db)
        val newDb = JsonObject(db)
        val newSlot = JsonObject(slot + mapOf("db" to newDb, "updated" to JsonPrimitive(System.currentTimeMillis())))
        val newStore = JsonObject(store + ("slots" to JsonObject(slots + (activeId to newSlot))))
        val newCfg = JsonObject(cfg + ("store" to JsonPrimitive(newStore.toString())))
        repo.configurePlugin(PLUGIN_ID, newCfg)
        rawConfig = newCfg
        return parseDb(newDb, slot["name"].str())
    }

    private fun MutableMap<String, JsonElement>.updatePost(postId: String, f: (MutableMap<String, JsonElement>) -> Unit) {
        val posts = this["posts"].arr().map { el ->
            val o = el.obj()
            if (o["id"].str() == postId) JsonObject(o.toMutableMap().also(f)) else el
        }
        this["posts"] = JsonArray(posts)
    }

    suspend fun toggleLike(postId: String): SocialFeed? = mutate { db ->
        db.updatePost(postId) { p ->
            val likes = p["likes"].obj().toMutableMap()
            if (likes.containsKey(ME)) likes.remove(ME) else likes[ME] = JsonPrimitive(HEART)
            p["likes"] = JsonObject(likes)
        }
    }

    suspend fun comment(postId: String, text: String): SocialFeed? = mutate { db ->
        db.updatePost(postId) { p ->
            val c = buildJsonObject {
                put("id", UUID.randomUUID().toString().take(10)); put("author", ME); put("text", text)
                put("ts", System.currentTimeMillis()); put("likes", JsonObject(emptyMap())); put("replyTo", JsonNull)
            }
            p["comments"] = JsonArray(p["comments"].arr() + c)
        }
    }
}
