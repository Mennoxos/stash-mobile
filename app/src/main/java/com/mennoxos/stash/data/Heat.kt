package com.mennoxos.stash.data

import android.content.Context
import android.os.Build
import android.util.Log
import com.mennoxos.stash.player.SceneSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.util.TimeZone
import kotlin.math.exp
import kotlin.math.max

/**
 * Where a scene gets watched most, as [values] from 0 to 1 over its length (100 slices).
 * [peakSec] is where "Best part" jumps to; null when the heat is too flat to say.
 */
data class HeatMap(val values: List<Float>, val durationSec: Double, val peakSec: Double?, val sessions: Int, val fromServer: Boolean) {
    val isEmpty get() = values.all { it <= 0f }
}

/** The maths of the heat bar. Pure and unit tested. */
object HeatMath {
    const val BUCKETS = 100

    /** Watched seconds per slice, from [from, to] ranges in seconds. */
    fun fromRanges(ranges: List<Pair<Double, Double>>, duration: Double, buckets: Int = BUCKETS): DoubleArray {
        val out = DoubleArray(buckets)
        if (duration <= 0) return out
        val size = duration / buckets
        for ((a0, b0) in ranges) {
            val a = a0.coerceIn(0.0, duration); val b = b0.coerceIn(0.0, duration)
            if (b <= a) continue
            var i = (a / size).toInt().coerceIn(0, buckets - 1)
            while (i < buckets && i * size < b) {
                val lo = max(a, i * size); val hi = minOf(b, (i + 1) * size)
                if (hi > lo) out[i] += (hi - lo) / size
                i++
            }
        }
        return out
    }

    fun add(a: DoubleArray, b: DoubleArray): DoubleArray = DoubleArray(maxOf(a.size, b.size)) { (a.getOrElse(it) { 0.0 }) + (b.getOrElse(it) { 0.0 }) }

    /** A soft bump at [atSec] (an O, for example) worth [weight] full watches at its centre. */
    fun bump(arr: DoubleArray, atSec: Double, duration: Double, weight: Double, widthSlices: Double = 2.5) {
        if (duration <= 0) return
        val center = atSec / duration * arr.size
        for (i in arr.indices) {
            val d = (i + 0.5 - center) / widthSlices
            arr[i] += weight * exp(-d * d / 2)
        }
    }

    /** Gaussian smoothing so the curve reads as a shape, not as noise. */
    fun smooth(arr: DoubleArray, radius: Int = 2): DoubleArray {
        if (radius <= 0 || arr.isEmpty()) return arr.copyOf()
        val k = DoubleArray(radius * 2 + 1) { val x = (it - radius).toDouble() / max(1.0, radius / 1.5); exp(-x * x / 2) }
        return DoubleArray(arr.size) { i ->
            var s = 0.0; var w = 0.0
            for (j in -radius..radius) {
                val idx = i + j
                if (idx in arr.indices) { s += arr[idx] * k[j + radius]; w += k[j + radius] }
            }
            if (w > 0) s / w else 0.0
        }
    }

    fun normalize(arr: DoubleArray): List<Float> {
        val m = arr.maxOrNull() ?: 0.0
        return if (m <= 0) arr.map { 0f } else arr.map { (it / m).toFloat() }
    }

    /**
     * Start of the hottest stretch, in seconds. Only when it clearly stands out (well above the
     * median) and isn't just the first seconds everyone sees when a scene starts.
     */
    fun peak(arr: DoubleArray, duration: Double): Double? {
        if (arr.isEmpty() || duration <= 0) return null
        val skip = (arr.size * 0.04).toInt()
        var best = -1; var bestV = 0.0
        for (i in skip until arr.size) if (arr[i] > bestV) { bestV = arr[i]; best = i }
        if (best < 0 || bestV <= 0) return null
        val sorted = arr.sorted()
        val median = sorted[sorted.size / 2]
        if (bestV < median * 1.35 + 0.05) return null
        var start = best
        while (start > skip && arr[start - 1] >= bestV * 0.7) start--
        val sec = start.toDouble() / arr.size * duration
        return (sec - 2.0).coerceAtLeast(0.0)
    }
}

/**
 * Heat for the player's seek bar. The Stash Stats plugin, when installed, is the shared source
 * (it already has the web player's sessions, and the app sends its own there too). Without it, the
 * phone keeps its own sessions. O moments pressed in the app add a bump either way.
 */
class HeatRepository(context: Context, private val repo: StashRepository) {
    private val dir = File(context.filesDir, "heat")
    @Volatile private var statsAvailable: Boolean? = null
    private var statsServer: String? = null

    @Serializable
    private data class Local(val ranges: List<List<Double>> = emptyList(), val os: List<Double> = emptyList(), val duration: Double = 0.0, val sessions: Int = 0)

    private fun file(sceneId: String): File {
        val server = repo.client.server.url.hashCode().toUInt().toString(16)
        return File(dir, "$server/$sceneId.json")
    }

    private fun readLocal(sceneId: String): Local = runCatching {
        file(sceneId).takeIf { it.exists() }?.readText()?.let { StashJson.decodeFromString(Local.serializer(), it) }
    }.getOrNull() ?: Local()

    private fun writeLocal(sceneId: String, l: Local) {
        runCatching { file(sceneId).apply { parentFile?.mkdirs() }.writeText(StashJson.encodeToString(Local.serializer(), l)) }
    }

    suspend fun statsInstalled(): Boolean {
        val server = repo.client.server.url
        if (statsServer != server) { statsAvailable = null; statsServer = server }
        statsAvailable?.let { return it }
        val ok = runCatching { repo.plugins().any { it.id == STATS_ID && it.enabled } }.getOrDefault(false)
        statsAvailable = ok
        return ok
    }

    /** Keeps a finished session on the phone: its watched ranges, merged into the scene's history. */
    suspend fun recordLocal(sceneId: String, duration: Double?, ranges: List<Pair<Double, Double>>) = withContext(Dispatchers.IO) {
        if (ranges.isEmpty()) return@withContext
        val l = readLocal(sceneId)
        val all = (l.ranges + ranges.map { listOf(it.first, it.second) }).takeLast(400)
        writeLocal(sceneId, l.copy(ranges = all, duration = duration ?: l.duration, sessions = l.sessions + 1))
    }

    suspend fun recordO(sceneId: String, atSec: Double) = withContext(Dispatchers.IO) {
        val l = readLocal(sceneId)
        writeLocal(sceneId, l.copy(os = (l.os + atSec).takeLast(100)))
    }

    suspend fun load(sceneId: String, duration: Double): HeatMap? = withContext(Dispatchers.IO) {
        val local = readLocal(sceneId)
        val dur = if (duration > 0) duration else local.duration
        if (dur <= 0) return@withContext null
        var raw: DoubleArray? = null
        var fromServer = false
        if (statsInstalled()) {
            raw = runCatching { serverBuckets(sceneId) }.onFailure { Log.w(TAG, "hotspots", it) }.getOrNull()
            fromServer = raw != null && raw.any { it > 0 }
        }
        if (!fromServer) {
            raw = HeatMath.fromRanges(local.ranges.mapNotNull { r -> if (r.size >= 2) r[0] to r[1] else null }, dur)
        }
        val arr = raw ?: DoubleArray(HeatMath.BUCKETS)
        if (arr.all { it <= 0 } && local.os.isEmpty()) return@withContext null
        val maxW = (arr.maxOrNull() ?: 0.0).coerceAtLeast(1.0)
        local.os.forEach { HeatMath.bump(arr, it, dur, maxW * 0.6) }
        val smooth = HeatMath.smooth(arr)
        HeatMap(HeatMath.normalize(smooth), dur, HeatMath.peak(smooth, dur), local.sessions, fromServer)
    }

    private suspend fun statsOp(args: JsonObject): JsonElement? {
        val r = repo.runPluginOperation(STATS_ID, args)
        if (r is JsonObject && ("output" in r || "error" in r) && r.size <= 2) {
            val err = (r["error"] as? JsonPrimitive)?.content
            if (!err.isNullOrBlank() && (r["output"] == null || r["output"] is JsonNull)) throw StashException(err)
            return r["output"]
        }
        return r
    }

    private suspend fun serverBuckets(sceneId: String): DoubleArray? {
        val out = statsOp(buildJsonObject { put("op", "query"); put("q", "hotspots"); put("id", sceneId) }) as? JsonObject ?: return null
        val b = out["buckets"] as? JsonArray ?: return null
        return b.map { it.jsonPrimitive.doubleOrNull ?: 0.0 }.toDoubleArray()
    }

    private fun deviceName() = "Android · ${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}".take(60)

    /** Sends a session to the Stats plugin in the format its web tracker uses (upserted by id while it grows). */
    suspend fun sendSession(s: SceneSession, scene: Scene, source: String, withItem: Boolean) {
        if (!statsInstalled()) return
        val tz = TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 60000
        val z = Instant.ofEpochMilli(s.start).atZone(ZoneId.systemDefault())
        statsOp(buildJsonObject {
            put("op", "record"); put("tz", tz)
            putJsonArray("events") {
                add(buildJsonObject {
                    put("id", s.id); put("kind", "scene"); put("item", s.sceneId)
                    put("start", s.start); put("end", s.end); put("secs", Math.round(s.secs * 10) / 10.0)
                    put("day", z.toLocalDate().toString()); put("hour", z.hour); put("dow", z.dayOfWeek.value - 1)
                    put("pos0", s.pos0); put("pos1", s.pos1); s.duration?.let { put("duration", it) }
                    putJsonArray("ranges") { s.ranges().forEach { (a, b) -> add(JsonArray(listOf(JsonPrimitive(a), JsonPrimitive(b)))) } }
                    put("completed", s.completed()); put("seeks", s.seeks); put("plays", 1 + s.loops)
                    put("rate", s.rate.toDouble()); put("source", source); put("device", deviceName())
                })
            }
            putJsonArray("items") {
                if (withItem) add(buildJsonObject {
                    put("kind", "scene"); put("id", scene.id); put("title", scene.displayTitle)
                    put("duration", scene.duration); scene.date?.let { put("date", it) }
                    scene.paths.screenshot?.let { put("image", it) }
                    scene.rating100?.let { put("rating100", it) }
                    putJsonArray("performer") { scene.performers.forEach { p -> add(buildJsonObject { put("id", p.id); put("name", p.name); p.image_path?.let { put("image", it) } }) } }
                    putJsonArray("tag") { scene.tags.forEach { t -> add(buildJsonObject { put("id", t.id); put("name", t.name) }) } }
                    putJsonArray("studio") { scene.studio?.let { st -> add(buildJsonObject { put("id", st.id); put("name", st.name); st.image_path?.let { put("image", it) } }) } }
                })
            }
            putJsonArray("marks") {}
        })
    }

    companion object {
        const val STATS_ID = "stash-stats"
        private const val TAG = "Heat"
    }
}
