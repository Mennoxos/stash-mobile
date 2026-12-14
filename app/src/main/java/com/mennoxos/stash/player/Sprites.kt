package com.mennoxos.stash.player

import com.mennoxos.stash.StashApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request

/** One thumbnail in Stash's scrubber sprite: a time range and a rectangle in the sprite image. */
data class SpriteCue(val start: Double, val end: Double, val x: Int, val y: Int, val w: Int, val h: Int)

data class SpriteSheet(val imageUrl: String, val cues: List<SpriteCue>) {
    fun at(seconds: Double): SpriteCue? = cues.firstOrNull { seconds >= it.start && seconds < it.end } ?: cues.lastOrNull()
}

/** Loads the WebVTT that Stash generates for the timeline preview (paths.vtt + paths.sprite). */
object Sprites {
    private val cache = HashMap<String, SpriteSheet?>()

    suspend fun load(vttUrl: String?, spriteUrl: String?): SpriteSheet? {
        val client = StashApp.container.client
        val vtt = client.resolve(vttUrl) ?: return null
        cache[vtt]?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching {
                val text = client.http.newCall(Request.Builder().url(vtt).build()).execute().use { if (it.isSuccessful) it.body?.string() else null } ?: return@runCatching null
                parse(text, vtt, spriteUrl?.let { client.resolve(it) })
            }.getOrNull().also { cache[vtt] = it }
        }
    }

    fun parse(text: String, vttUrl: String, spriteUrl: String?): SpriteSheet? {
        val cues = mutableListOf<SpriteCue>()
        var image: String? = null
        val lines = text.lines()
        var i = 0
        while (i < lines.size) {
            val line = lines[i].trim()
            if (line.contains("-->")) {
                val (a, b) = line.split("-->").map { parseTime(it.trim()) }
                val target = lines.getOrNull(i + 1)?.trim().orEmpty()
                val hash = target.substringAfter("#xywh=", "")
                val parts = hash.split(',').mapNotNull { it.trim().toIntOrNull() }
                if (parts.size == 4) {
                    cues += SpriteCue(a, b, parts[0], parts[1], parts[2], parts[3])
                    if (image == null) image = target.substringBefore('#')
                }
                i += 2
            } else i++
        }
        if (cues.isEmpty()) return null
        val img = spriteUrl ?: image?.let { if (it.startsWith("http")) it else vttUrl.substringBeforeLast('/') + "/" + it } ?: return null
        return SpriteSheet(img, cues)
    }

    private fun parseTime(s: String): Double {
        val p = s.split(':')
        return when (p.size) {
            3 -> p[0].toDouble() * 3600 + p[1].toDouble() * 60 + p[2].toDouble()
            2 -> p[0].toDouble() * 60 + p[1].toDouble()
            else -> s.toDoubleOrNull() ?: 0.0
        }
    }
}
