package com.mennoxos.stash

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import java.awt.Color
import java.awt.GradientPaint
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO

/**
 * A fake Stash server for screenshot tests: answers the app's GraphQL queries with generated
 * scenes, performers, studios, tags and the Matte plugin, and serves
 * gradient images like the Matte README screenshots.
 */
class MockStash {
    val server = MockWebServer()
    val queries = mutableListOf<String>()

    private val performerNames = listOf("Ava Lane", "Mia Stone", "Lexi Marvel", "Sky Bri", "Corinna Kopf", "Sophie Rain", "Kira Pregiato", "Nora Vale", "Ruby Fox", "Ivy Moss")
    private val studioNames = listOf("Northlight", "Driftwood Films", "Harbor Lane", "Slow Fade Co")
    private val tagNames = listOf("Outdoor", "Vertical", "POV", "Short", "Beach", "Night", "Studio", "Dance", "Behind the scenes", "Travel")
    private val titles = listOf("Signal Test", "Color Bars at Dusk", "Slow Fade", "Long Exposure", "Fractal Study", "Morning Over the Harbor",
        "Night Drive", "Golden Hour", "Rooftop", "Neon Rain", "Sunday Light", "Afterglow", "Paper Planes", "Blue Hour", "Tidal", "Echoes")

    private fun perf(i: Int) = buildJsonObject {
        val n = i % performerNames.size
        put("id", "${n + 1}"); put("name", performerNames[n]); put("image_path", url("/performer/${n + 1}/image"))
    }
    private fun tag(i: Int) = buildJsonObject { val n = i % tagNames.size; put("id", "${n + 1}"); put("name", tagNames[n]) }
    private fun studio(i: Int) = buildJsonObject { val n = i % studioNames.size; put("id", "${n + 1}"); put("name", studioNames[n]); put("image_path", url("/studio/${n + 1}/image")) }
    private fun url(p: String) = server.url(p).toString()

    fun scene(i: Int, full: Boolean = false): JsonObject = buildJsonObject {
        val id = i + 1
        put("id", "$id"); put("title", titles[i % titles.size]); put("date", "2026-%02d-%02d".format(i % 12 + 1, i % 27 + 1))
        if (i % 3 == 0) put("rating100", 60 + (i % 3) * 20)
        put("o_counter", i % 4); put("organized", i % 5 == 1); put("play_count", i % 4)
        if (i % 4 == 2) put("resume_time", 20.0)
        put("created_at", "2026-11-01T10:00:00Z")
        val portrait = i % 3 == 1
        putJsonArray("files") {
            add(buildJsonObject {
                put("path", "/media/clips/clip_$id.mp4"); put("basename", "clip_$id.mp4")
                put("duration", 20.0 + i * 37 % 300); put("width", if (portrait) 1080 else 1920); put("height", if (portrait) 1920 else 1080)
                put("video_codec", if (i % 2 == 0) "h264" else "hevc"); put("audio_codec", "aac"); put("frame_rate", 30.0); put("bit_rate", 8_000_000); put("size", 52_000_000); put("format", "mp4")
            })
        }
        putJsonObject("paths") {
            put("screenshot", url("/scene/$id/screenshot")); put("stream", url("/scene/$id/stream")); put("preview", url("/scene/$id/preview"))
            put("vtt", url("/scene/$id/vtt/thumbs")); put("sprite", url("/scene/$id/vtt/sprite"))
        }
        put("studio", studio(i))
        putJsonArray("performers") { add(perf(i)); if (i % 2 == 0) add(perf(i + 3)); if (i % 5 == 0) add(perf(i + 5)) }
        putJsonArray("tags") { for (k in 0 until (i % 4 + 1)) add(tag(i + k)) }
        if (full) {
            put("details", "A calm test clip used by the screenshot tests. Hairline borders, no gloss, one muted accent.")
            putJsonArray("scene_markers") {
                for (k in 0..2) add(buildJsonObject {
                    put("id", "${id}0$k"); put("title", listOf("Intro", "Best part", "Outro")[k]); put("seconds", 5.0 + k * 12)
                    put("screenshot", url("/scene/$id/marker$k.png")); putJsonObject("primary_tag") { put("id", "1"); put("name", "Outdoor") }; putJsonArray("tags") {}
                })
            }
            putJsonArray("galleries") {}; putJsonArray("groups") {}
            putJsonArray("sceneStreams") {
                add(buildJsonObject { put("url", url("/scene/$id/stream")); put("mime_type", "video/mp4"); put("label", "Direct stream") })
                add(buildJsonObject { put("url", url("/scene/$id/stream.m3u8")); put("mime_type", "application/vnd.apple.mpegurl"); put("label", "HLS") })
            }
        }
    }

    /** Unorganized scenes for the organizer: no performers yet, names hidden in the file path. */
    private fun orgScene(i: Int) = buildJsonObject {
        val id = i + 1
        val name = performerNames[i % performerNames.size]
        val file = name.lowercase().replace(' ', '.') + "-" + titles[i % titles.size].lowercase().replace(' ', '_') + "_1080p.mp4"
        put("id", "$id"); put("title", ""); put("date", "2026-11-%02d".format(i % 27 + 1)); put("organized", false)
        putJsonArray("files") { add(buildJsonObject { put("path", "/media/inbox/${studioNames[i % studioNames.size]}/$file"); put("basename", file); put("duration", 600.0 + i * 13); put("width", 1920); put("height", 1080) }) }
        putJsonObject("paths") { put("screenshot", url("/scene/$id/screenshot")); put("preview", url("/scene/$id/preview")) }
        putJsonArray("performers") { if (i % 3 == 2) add(perf(i)) }
        putJsonArray("tags") { if (i % 2 == 1) add(tag(i)) }
        putJsonArray("galleries") {}
    }

    val mutations = mutableListOf<String>()
    /** Tags the app may still remember but that were deleted on the server. */
    val deletedTags = setOf("549")

    private fun performerFull(i: Int) = buildJsonObject {
        val n = i % performerNames.size
        put("id", "${n + 1}"); put("name", performerNames[n]); put("image_path", url("/performer/${n + 1}/image"))
        put("birthdate", "199${n}-0${n % 9 + 1}-1${n}"); put("country", listOf("US", "NL", "UK", "CA")[n % 4]); put("favorite", n % 3 == 0)
        if (n % 2 == 0) put("rating100", 80); put("scene_count", 12 + n * 3); put("image_count", 40 + n * 7); put("gallery_count", n + 1); put("o_counter", n)
        put("height_cm", 160 + n * 2); put("gender", "FEMALE"); putJsonArray("alias_list") {}; putJsonArray("urls") {}; putJsonArray("tags") { add(tag(n)) }
        put("details", "Performer used in screenshot tests.")
    }

    private fun page(field: String, items: List<JsonObject>) = buildJsonObject { put("count", items.size * 3); put(field, JsonArray(items)) }

    private fun graphql(body: JsonObject): JsonObject {
        val q = body["query"]?.jsonPrimitive?.content.orEmpty()
        val vars = body["variables"] as? JsonObject ?: JsonObject(emptyMap())
        queries += q
        val data = buildJsonObject {
            if ("version {" in q) putJsonObject("version") { put("version", "v0.32.1") }
            if ("stats {" in q) putJsonObject("stats") {
                put("scene_count", 1248); put("scenes_size", 812e9); put("scenes_duration", 3600.0 * 410); put("image_count", 18342); put("gallery_count", 212)
                put("performer_count", 316); put("studio_count", 41); put("group_count", 12); put("tag_count", 288); put("total_o_count", 96); put("total_play_count", 2210); put("scenes_played", 640)
            }
            if ("plugins {" in q && "configuration" !in q) putJsonArray("plugins") {
                listOf("matte-stash", "stash-stats").forEach { add(buildJsonObject { put("id", it); put("name", it); put("enabled", true) }) }
            }
            if ("configuration { plugins }" in q) putJsonObject("configuration") {
                putJsonObject("plugins") {
                    putJsonObject("matte-stash") { put("accent", "steel") }
                }
            }
            if ("findScenes(" in q && "fragment OrgScene" in q) {
                put("findScenes", buildJsonObject { put("count", 37); put("scenes", JsonArray((0 until 12).map { orgScene(it) })) })
            } else if ("findScenes(" in q) {
                val n = if ("per_page: -1" in q) 6 else 24
                put("findScenes", page("scenes", (0 until n).map { scene(it) }))
            }
            if ("findScene(" in q && "fragment OrgScene" in q) put("findScene", orgScene(((vars["id"]?.jsonPrimitive?.content?.toIntOrNull() ?: 1) - 1).coerceAtLeast(0)))
            if ("runPluginOperation" in q) {
                val a = vars["a"] as? JsonObject
                if (a?.get("q")?.jsonPrimitive?.content == "hotspots") put("runPluginOperation", buildJsonObject {
                    put("duration", 20.0)
                    putJsonArray("buckets") { for (k in 0 until 100) add(JsonPrimitive(1.0 + 4.0 * kotlin.math.exp(-((k - 62) * (k - 62)) / 40.0) + 1.5 * kotlin.math.exp(-((k - 25) * (k - 25)) / 30.0))) }
                }) else put("runPluginOperation", buildJsonObject { put("events", 1) })
                mutations += "runPluginOperation:" + (a?.get("op")?.jsonPrimitive?.content ?: "")
            }
            listOf("sceneUpdate", "bulkSceneUpdate", "performerCreate", "tagCreate", "studioCreate", "galleryCreate").forEach { m ->
                if ("$m(" in q) { mutations += m + ":" + vars.toString(); putJsonObject(m) { put("id", "99") } }
            }
            if ("bulkImageUpdate(" in q) { mutations += "bulkImageUpdate:" + vars.toString(); putJsonArray("bulkImageUpdate") {} }
            if ("findScene(" in q && "fragment OrgScene" !in q) put("findScene", scene(((vars["id"]?.jsonPrimitive?.content?.toIntOrNull() ?: 1) - 1).coerceAtLeast(0), full = true))
            if ("findPerformers(" in q) put("findPerformers", page("performers", (0 until 10).map { performerFull(it) }))
            if ("findPerformer(" in q) put("findPerformer", performerFull((vars["id"]?.jsonPrimitive?.content?.toIntOrNull() ?: 1) - 1))
            if ("findStudios(" in q) put("findStudios", page("studios", (0 until 4).map { k -> buildJsonObject { put("id", "${k + 1}"); put("name", studioNames[k]); put("scene_count", 40 + k); put("performer_count", 9 + k); put("image_path", url("/studio/${k + 1}/image")) } }))
            if ("findTags(ids:" in q) put("findTags", buildJsonObject {
                putJsonArray("tags") { (vars["tags"] as? JsonArray).orEmpty().map { it.jsonPrimitive.content }.filter { it !in deletedTags }.forEach { id -> add(buildJsonObject { put("id", id) }) } }
            }) else if ("findTags(" in q) put("findTags", page("tags", (0 until 10).map { k -> buildJsonObject { put("id", "${k + 1}"); put("name", tagNames[k]); put("scene_count", 100 - k * 7); put("performer_count", 20 - k); put("image_path", url("/tag/${k + 1}/image")) } }))
            if ("findGalleries(" in q) put("findGalleries", page("galleries", (0 until 8).map { k -> buildJsonObject {
                put("id", "${k + 1}"); put("title", listOf("Beach day", "Studio set", "Golden hour", "City lights", "Backstage", "Poolside", "Rooftop", "Polaroids")[k])
                put("image_count", 12 + k * 5); putJsonObject("paths") { put("cover", url("/gallery/${k + 1}/cover")) }
            } }))
            if ("findGroups(" in q) put("findGroups", page("groups", listOf()))
            if ("findImages(" in q) put("findImages", page("images", (0 until 18).map { k -> buildJsonObject {
                put("id", "${k + 1}"); putJsonObject("paths") { put("thumbnail", url("/image/${k + 1}/thumb")); put("image", url("/image/${k + 1}/full")) }
                putJsonArray("visual_files") { add(buildJsonObject {
                    put("width", if (k % 3 == 0) 1200 else 800); put("height", if (k % 3 == 0) 800 else 1200)
                    put("path", "/media/sets/" + listOf("ava_lane-beach_day", "mia stone polaroids", "rooftop_shoot")[k / 7 % 3] + "/IMG_%04d.jpg".format(k))
                }) }
            } }))
            if ("findSceneMarkers(" in q) put("findSceneMarkers", page("scene_markers", listOf()))
            if ("sceneSaveActivity" in q) put("sceneSaveActivity", true)
        }
        return buildJsonObject { put("data", data) }
    }

    val redgifsCalls = mutableListOf<String>()
    private val creators = listOf("sunsetclips", "harborlights", "neonrain", "slowfade")
    private val rgTags = listOf("Outdoor", "Vertical", "Dance", "Beach", "Night", "Studio", "Golden Hour")

    fun gif(i: Int) = buildJsonObject {
        put("id", "mockgif$i"); put("createDate", 1_765_000_000L - i * 3600); put("hasAudio", i % 3 != 2)
        put("width", 1080); put("height", 1920); put("likes", 1200 + i * 97); put("views", 54_000 + i * 1000); put("duration", 9.0 + i % 20)
        put("userName", creators[i % creators.size]); put("verified", i % 2 == 0); put("type", 1)
        putJsonArray("tags") { (0 until 4).forEach { k -> add(JsonPrimitive(rgTags[(i + k) % rgTags.size])) } }
        putJsonObject("urls") { put("sd", url("/rgmedia/$i/sd.mp4")); put("hd", url("/rgmedia/$i/hd.mp4")); put("poster", url("/rgposter/$i/poster.jpg")) }
    }

    private fun redgifs(request: RecordedRequest): MockResponse {
        val path = request.path.orEmpty().removePrefix("/rg")
        redgifsCalls += path
        val json = { o: JsonObject -> MockResponse().setHeader("Content-Type", "application/json").setBody(o.toString()) }
        if (path.startsWith("/v2/auth/temporary")) return json(buildJsonObject { put("token", "mock-token") })
        if (request.getHeader("Authorization") != "Bearer mock-token") return MockResponse().setResponseCode(401)
        val page = Regex("page=(\\d+)").find(path)?.groupValues?.get(1)?.toIntOrNull() ?: 1
        return json(buildJsonObject {
            put("page", page); put("pages", 3); put("total", 60)
            putJsonArray("gifs") { (0 until 20).forEach { add(gif((page - 1) * 20 + it)) } }
        })
    }

    private val palette = listOf(Color(0x8a3b3b), Color(0x2f6f5a), Color(0x9a8a3a), Color(0x4a4d63), Color(0x9a5a3a), Color(0x2e4a6a), Color(0x5a3a6a), Color(0x2f6f6f))

    private fun png(seed: Int, w: Int, h: Int): ByteArray {
        val img = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        val c = palette[seed.mod(palette.size)]
        g.paint = GradientPaint(0f, 0f, c, w.toFloat(), h.toFloat(), Color(0x121315))
        g.fillRect(0, 0, w, h)
        g.dispose()
        return ByteArrayOutputStream().also { ImageIO.write(img, "png", it) }.toByteArray()
    }

    fun start() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                if (path.startsWith("/graphql")) {
                    val body = kotlinx.serialization.json.Json.parseToJsonElement(request.body.readUtf8()).jsonObject
                    return MockResponse().setHeader("Content-Type", "application/json").setBody(graphql(body).toString())
                }
                if (path.startsWith("/rg/")) return redgifs(request)
                if (path.contains("/stream") || path.contains("/vtt")) return MockResponse().setResponseCode(404)
                val seed = Regex("/(\\d+)/").find(path)?.groupValues?.get(1)?.toIntOrNull() ?: path.hashCode()
                if (path.startsWith("/rgmedia")) return MockResponse().setResponseCode(404)
                val portrait = path.startsWith("/performer") || path.startsWith("/rgposter")
                val bytes = if (path.startsWith("/rgposter")) png(seed, 180, 320) else png(seed, if (portrait) 200 else 320, if (portrait) 300 else 180)
                return MockResponse().setHeader("Content-Type", "image/png").setBody(Buffer().write(bytes))
            }
        }
        server.start()
    }

    val baseUrl get() = server.url("/").toString().trimEnd('/')
}
