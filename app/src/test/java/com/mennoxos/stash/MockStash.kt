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
 * scenes, performers, studios, tags and the three plugins (Matte, Stats, Social), and serves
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

    private fun performerFull(i: Int) = buildJsonObject {
        val n = i % performerNames.size
        put("id", "${n + 1}"); put("name", performerNames[n]); put("image_path", url("/performer/${n + 1}/image"))
        put("birthdate", "199${n}-0${n % 9 + 1}-1${n}"); put("country", listOf("US", "NL", "UK", "CA")[n % 4]); put("favorite", n % 3 == 0)
        if (n % 2 == 0) put("rating100", 80); put("scene_count", 12 + n * 3); put("image_count", 40 + n * 7); put("gallery_count", n + 1); put("o_counter", n)
        put("height_cm", 160 + n * 2); put("gender", "FEMALE"); putJsonArray("alias_list") {}; putJsonArray("urls") {}; putJsonArray("tags") { add(tag(n)) }
        put("details", "Performer used in screenshot tests.")
    }

    private fun page(field: String, items: List<JsonObject>) = buildJsonObject { put("count", items.size * 3); put(field, JsonArray(items)) }

    private val socialStore: String by lazy {
        val now = System.currentTimeMillis()
        val db = buildJsonObject {
            put("v", 3)
            putJsonObject("me") { put("name", "Mika"); put("handle", "mika"); put("avatar", "") }
            putJsonObject("cast") {
                for (k in 0..3) putJsonObject("${k + 1}") { put("id", "${k + 1}"); put("name", performerNames[k]); put("handle", performerNames[k].lowercase().replace(" ", "")); put("image", "http://localhost:9999/performer/${k + 1}/image"); put("verified", k == 0) }
            }
            putJsonArray("posts") {
                for (k in 0..5) add(buildJsonObject {
                    put("id", "p$k"); put("author", "${k % 4 + 1}"); put("caption", listOf("Golden hour again #sunset @mika", "New clip up", "Rooftop nights #city", "Behind the scenes", "Beach day #summer", "Late again")[k])
                    put("ts", now - k * 3_600_000L * 5)
                    putJsonArray("media") { add(buildJsonObject { put("k", "scene"); put("id", "${k + 1}"); put("title", titles[k]); put("thumb", "http://localhost:9999/scene/${k + 1}/screenshot") }) }
                    putJsonObject("likes") { put("2", true); if (k % 2 == 0) put("me", true) }
                    putJsonArray("comments") { add(buildJsonObject { put("id", "c$k"); put("author", "me"); put("text", "love this"); put("ts", now - 60_000) }) }
                })
            }
            putJsonArray("stories") {
                for (k in 0..2) add(buildJsonObject { put("id", "s$k"); put("author", "${k + 1}"); put("kind", "text"); put("text", "Story $k"); put("bg", "#3a4a5a"); put("ts", now - 3_600_000) })
            }
        }
        buildJsonObject { put("active", "main"); putJsonObject("slots") { putJsonObject("main") { put("name", "Main save"); put("updated", now); put("db", db) } } }.toString()
    }

    private fun statsRow(id: String, name: String, secs: Double, image: String) = buildJsonObject {
        put("id", id); put("name", name); put("image", image); put("sessions", (secs / 300).toInt() + 1); put("secs", secs); put("items", 3); put("days", 2); put("marks", 1)
    }

    private fun statsOverview(scale: Double) = buildJsonObject {
        put("sessions", (42 * scale).toInt()); put("plays", (50 * scale).toInt()); put("secs", 3600 * 9.5 * scale); put("items", 30); put("scenes", (28 * scale).toInt()); put("images", 12)
        put("days", 18); put("completed", 20); put("avg_coverage", 0.64); put("avg_scene_secs", 610.0); put("marks", (9 * scale).toInt())
        putJsonObject("streak") { put("current", 4); put("longest", 11) }
    }

    private fun pluginOp(args: JsonObject): JsonObject? {
        val op = args["op"]?.jsonPrimitive?.content
        if (op == "record") return buildJsonObject { put("events", 1) }
        if (op != "query") return null
        return when (args["q"]?.jsonPrimitive?.content) {
            "batch" -> buildJsonObject {
                putJsonObject("compare") { put("current", statsOverview(1.0)); put("previous", statsOverview(0.8)) }
                putJsonArray("series") { for (d in 1..30) add(buildJsonObject { put("k", "2026-11-%02d".format(d)); put("sessions", d % 5); put("secs", ((d * 37) % 11) * 600.0) }) }
                putJsonArray("grid") { for (d in 0..6) for (h in 0..23) if ((d + h) % 3 != 0 && h > 7) add(buildJsonObject { put("dow", d); put("hour", h); put("sessions", 1); put("secs", ((d * 7 + h * 3) % 13) * 300.0) }) }
                putJsonObject("performers") { put("rows", JsonArray((0..5).map { statsRow("${it + 1}", performerNames[it], 9000.0 - it * 1200, "/performer/${it + 1}/image") })) }
                putJsonObject("scenes") { put("rows", JsonArray((0..5).map { statsRow("${it + 1}", titles[it], 5000.0 - it * 600, "/scene/${it + 1}/screenshot") })) }
                putJsonObject("tags") { put("rows", JsonArray((0..4).map { statsRow("${it + 1}", tagNames[it], 7000.0 - it * 1300, "") })) }
                putJsonObject("studios") { put("rows", JsonArray((0..3).map { statsRow("${it + 1}", studioNames[it], 6000.0 - it * 1400, "") })) }
                putJsonObject("history") {
                    put("rows", buildJsonArray {
                        for (k in 0..5) add(buildJsonObject {
                            put("id", "e$k"); put("kind", "scene"); put("item", "${k + 1}"); put("start", System.currentTimeMillis() - k * 7_200_000L); put("secs", 300.0 + k * 50)
                            put("plays", if (k == 1) 3 else 1); put("coverage", 0.5 + k * 0.08); put("device", "Android · Pixel 9"); put("title", titles[k]); put("image", "/scene/${k + 1}/screenshot")
                        })
                    })
                }
            }
            "entity" -> buildJsonObject { put("overview", statsOverview(0.3)); putJsonObject("rank") { put("rank", 2); put("of", 41) }; putJsonArray("series") {} }
            "summary" -> buildJsonObject { }
            else -> buildJsonObject { }
        }
    }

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
                listOf("matte-stash", "stash-stats", "stash-social").forEach { add(buildJsonObject { put("id", it); put("name", it); put("enabled", true) }) }
            }
            if ("configuration { plugins }" in q) putJsonObject("configuration") {
                putJsonObject("plugins") {
                    putJsonObject("matte-stash") { put("accent", "steel") }
                    putJsonObject("stash-social") { put("store", socialStore) }
                }
            }
            if ("findScenes(" in q) {
                val n = if ("per_page: -1" in q) 6 else 24
                put("findScenes", page("scenes", (0 until n).map { scene(it) }))
            }
            if ("findScene(" in q) put("findScene", scene(((vars["id"]?.jsonPrimitive?.content?.toIntOrNull() ?: 1) - 1).coerceAtLeast(0), full = true))
            if ("findPerformers(" in q) put("findPerformers", page("performers", (0 until 10).map { performerFull(it) }))
            if ("findPerformer(" in q) put("findPerformer", performerFull((vars["id"]?.jsonPrimitive?.content?.toIntOrNull() ?: 1) - 1))
            if ("findStudios(" in q) put("findStudios", page("studios", (0 until 4).map { k -> buildJsonObject { put("id", "${k + 1}"); put("name", studioNames[k]); put("scene_count", 40 + k); put("performer_count", 9 + k); put("image_path", url("/studio/${k + 1}/image")) } }))
            if ("findTags(" in q) put("findTags", page("tags", (0 until 10).map { k -> buildJsonObject { put("id", "${k + 1}"); put("name", tagNames[k]); put("scene_count", 100 - k * 7); put("performer_count", 20 - k); put("image_path", url("/tag/${k + 1}/image")) } }))
            if ("findGalleries(" in q) put("findGalleries", page("galleries", listOf()))
            if ("findGroups(" in q) put("findGroups", page("groups", listOf()))
            if ("findImages(" in q) put("findImages", page("images", listOf()))
            if ("findSceneMarkers(" in q) put("findSceneMarkers", page("scene_markers", listOf()))
            if ("runPluginOperation" in q) put("runPluginOperation", pluginOp(vars["a"]?.jsonObject ?: JsonObject(emptyMap())) ?: JsonObject(emptyMap()))
            if ("sceneSaveActivity" in q) put("sceneSaveActivity", true)
        }
        return buildJsonObject { put("data", data) }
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
                if (path.contains("/stream") || path.contains("/vtt")) return MockResponse().setResponseCode(404)
                val seed = Regex("/(\\d+)/").find(path)?.groupValues?.get(1)?.toIntOrNull() ?: path.hashCode()
                val portrait = path.startsWith("/performer")
                val bytes = png(seed, if (portrait) 200 else 320, if (portrait) 300 else 180)
                return MockResponse().setHeader("Content-Type", "image/png").setBody(Buffer().write(bytes))
            }
        }
        server.start()
    }

    val baseUrl get() = server.url("/").toString().trimEnd('/')
}
