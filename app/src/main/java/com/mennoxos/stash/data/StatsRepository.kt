package com.mennoxos.stash.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.nullable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.TimeZone

// Shapes returned by the Stash Stats plugin backend (stats_store.py). See stash-stats/docs/DESIGN.md.

@Serializable
data class Streak(val current: Int = 0, val longest: Int = 0)

@Serializable
data class StatsOverview(
    val sessions: Int = 0,
    val plays: Int = 0,
    val secs: Double = 0.0,
    val items: Int = 0,
    val scenes: Int = 0,
    val images: Int = 0,
    val scene_secs: Double = 0.0,
    val image_secs: Double = 0.0,
    val days: Int = 0,
    val longest: Double? = null,
    val completed: Int = 0,
    val avg_coverage: Double? = null,
    val avg_scene_secs: Double? = null,
    val streak: Streak = Streak(),
    val top_hour: Int? = null,
    val top_dow: Int? = null,
    val marks: Int = 0,
)

@Serializable
data class StatsRow(
    val id: String = "",
    val name: String? = null,
    val image: String? = null,
    val sessions: Int = 0,
    val plays: Int? = null,
    val secs: Double = 0.0,
    val items: Int = 0,
    val days: Int = 0,
    val last: Long? = null,
    val marks: Int = 0,
    val duration: Double? = null,
)

@Serializable
data class StatsSeries(val k: String = "", val sessions: Int = 0, val secs: Double = 0.0, val items: Int = 0, val marks: Int = 0)

@Serializable
data class StatsGridCell(val dow: Int = 0, val hour: Int = 0, val sessions: Int = 0, val secs: Double = 0.0)

@Serializable
data class StatsHistoryRow(
    val id: String = "",
    val kind: String = "scene",
    val item: String = "",
    val start: Long = 0,
    val secs: Double = 0.0,
    val plays: Int = 1,
    val coverage: Double? = null,
    val completed: Int = 0,
    val device: String? = null,
    val source: String? = null,
    val title: String? = null,
    val image: String? = null,
    val performers: String? = null,
    val studio: String? = null,
)

@Serializable
data class StatsRank(val rank: Int? = null, val of: Int = 0)

@Serializable
data class StatsEntity(
    val overview: StatsOverview = StatsOverview(),
    val series: List<StatsSeries> = emptyList(),
    val rank: StatsRank = StatsRank(),
    val hotspots: JsonElement? = null,
)

data class StatsDashboard(
    val overview: StatsOverview,
    val previous: StatsOverview?,
    val series: List<StatsSeries>,
    val grid: List<StatsGridCell>,
    val performers: List<StatsRow>,
    val scenes: List<StatsRow>,
    val tags: List<StatsRow>,
    val studios: List<StatsRow>,
    val history: List<StatsHistoryRow>,
)

/** One scene play, in the event format stash-stats records (see SceneSession.toEvent in stats-tracker.js). */
data class PlayEvent(
    val id: String,
    val sceneId: String,
    val start: Long,
    val end: Long,
    val secs: Double,
    val pos0: Double?,
    val pos1: Double?,
    val duration: Double?,
    val ranges: List<Pair<Double, Double>>,
    val completed: Boolean,
    val seeks: Int,
    val plays: Int,
    val rate: Float,
    val source: String,
    val device: String,
)

/**
 * Talks to the Stash Stats plugin over runPluginOperation. Everything is optional: when the plugin
 * isn't installed, [available] is false and the app hides the Stats screens.
 */
class StatsRepository(private val repo: StashRepository) {
    companion object { const val PLUGIN_ID = "stash-stats" }

    @Volatile var available: Boolean? = null
        private set

    suspend fun detect(): Boolean {
        val ok = repo.plugins().any { it.id == PLUGIN_ID && it.enabled }
        available = ok
        return ok
    }

    private fun tzOffsetMinutes() = TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 60000

    private fun today() = LocalDate.now().toString()

    private suspend fun op(args: JsonObject): JsonElement? {
        val r = repo.runPluginOperation(PLUGIN_ID, args)
        if (r is JsonObject && ("output" in r || "error" in r) && r.size <= 2) {
            val err = (r["error"] as? JsonPrimitive)?.content
            if (!err.isNullOrBlank() && (r["output"] == null || r["output"] is JsonNull)) throw StashException(err)
            return r["output"]
        }
        return r
    }

    suspend fun record(events: List<PlayEvent>, items: List<Scene>) {
        if (events.isEmpty()) return
        val tz = tzOffsetMinutes()
        op(buildJsonObject {
            put("op", "record")
            put("tz", tz)
            putJsonArray("events") {
                events.forEach { e ->
                    val z = ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(e.start), ZoneId.systemDefault())
                    add(buildJsonObject {
                        put("id", e.id); put("kind", "scene"); put("item", e.sceneId)
                        put("start", e.start); put("end", e.end); put("secs", Math.round(e.secs * 10) / 10.0)
                        put("day", z.toLocalDate().toString()); put("hour", z.hour); put("dow", z.dayOfWeek.value - 1)
                        e.pos0?.let { put("pos0", it) }; e.pos1?.let { put("pos1", it) }; e.duration?.let { put("duration", it) }
                        putJsonArray("ranges") { e.ranges.forEach { (a, b) -> add(JsonArray(listOf(JsonPrimitive(a), JsonPrimitive(b)))) } }
                        put("completed", e.completed); put("seeks", e.seeks); put("plays", e.plays)
                        put("rate", e.rate.toDouble()); put("source", e.source); put("device", e.device)
                    })
                }
            }
            putJsonArray("items") {
                items.forEach { s ->
                    add(buildJsonObject {
                        put("kind", "scene"); put("id", s.id); put("title", s.displayTitle)
                        put("duration", s.duration); s.date?.let { put("date", it) }
                        s.paths.screenshot?.let { put("image", it) }
                        s.rating100?.let { put("rating100", it) }
                        putJsonArray("performer") { s.performers.forEach { p -> add(buildJsonObject { put("id", p.id); put("name", p.name); p.image_path?.let { put("image", it) } }) } }
                        putJsonArray("tag") { s.tags.forEach { t -> add(buildJsonObject { put("id", t.id); put("name", t.name) }) } }
                        putJsonArray("studio") { s.studio?.let { st -> add(buildJsonObject { put("id", st.id); put("name", st.name); st.image_path?.let { put("image", it) } }) } }
                        putJsonArray("gallery") { s.galleries.forEach { g -> add(buildJsonObject { put("id", g.id); put("name", g.title ?: "") }) } }
                        putJsonArray("group") { s.groups.mapNotNull { it.group }.forEach { g -> add(buildJsonObject { put("id", g.id); put("name", g.name) }) } }
                    })
                }
            }
            putJsonArray("marks") {}
        })
    }

    /** A filter for the last [days] days (0 = all time). */
    fun range(days: Int): JsonObject = buildJsonObject {
        put("today", today())
        if (days > 0) {
            put("from", LocalDate.now().minusDays((days - 1).toLong()).toString())
            put("to", today())
        }
    }

    private suspend fun query(q: String, filter: JsonObject, extra: JsonObject.() -> JsonObject = { this }): JsonElement? =
        op(buildJsonObject {
            put("op", "query"); put("q", q); put("today", today())
            put("filter", filter)
        }.extra())

    suspend fun dashboard(days: Int): StatsDashboard {
        val f = range(days)
        val by = if (days in 1..120) "day" else "month"
        val r = op(buildJsonObject {
            put("op", "query"); put("q", "batch"); put("today", today()); put("filter", f)
            putJsonObject("queries") {
                putJsonObject("compare") { put("q", "compare") }
                putJsonObject("series") { put("q", "series"); put("by", by) }
                putJsonObject("grid") { put("q", "grid") }
                putJsonObject("performers") { put("q", "top"); put("rel", "performer"); put("limit", 12) }
                putJsonObject("scenes") { put("q", "top"); put("rel", "scene"); put("limit", 12) }
                putJsonObject("tags") { put("q", "top"); put("rel", "tag"); put("limit", 12) }
                putJsonObject("studios") { put("q", "top"); put("rel", "studio"); put("limit", 8) }
                putJsonObject("history") { put("q", "history"); put("limit", 30) }
            }
        }) as? JsonObject ?: throw StashException("Stash Stats returned nothing")
        fun <T> dec(key: String, sub: String?, d: kotlinx.serialization.DeserializationStrategy<T>, fallback: T): T {
            return try {
                var el = r[key] ?: return fallback
                if (sub != null) el = (el as? JsonObject)?.get(sub) ?: return fallback
                if (el is JsonNull) fallback else StashJson.decodeFromJsonElement(d, el)
            } catch (e: Exception) { fallback }
        }
        return StatsDashboard(
            overview = dec("compare", "current", StatsOverview.serializer(), StatsOverview()),
            previous = dec("compare", "previous", StatsOverview.serializer().nullable, null),
            series = dec("series", null, kotlinx.serialization.builtins.ListSerializer(StatsSeries.serializer()), emptyList()),
            grid = dec("grid", null, kotlinx.serialization.builtins.ListSerializer(StatsGridCell.serializer()), emptyList()),
            performers = dec("performers", "rows", kotlinx.serialization.builtins.ListSerializer(StatsRow.serializer()), emptyList()),
            scenes = dec("scenes", "rows", kotlinx.serialization.builtins.ListSerializer(StatsRow.serializer()), emptyList()),
            tags = dec("tags", "rows", kotlinx.serialization.builtins.ListSerializer(StatsRow.serializer()), emptyList()),
            studios = dec("studios", "rows", kotlinx.serialization.builtins.ListSerializer(StatsRow.serializer()), emptyList()),
            history = dec("history", "rows", kotlinx.serialization.builtins.ListSerializer(StatsHistoryRow.serializer()), emptyList()),
        )
    }

    /** The "Your stats" card for a performer, studio, tag, gallery, group or scene. */
    suspend fun entity(rel: String, id: String, days: Int = 0): StatsEntity? {
        val r = op(buildJsonObject {
            put("op", "query"); put("q", "entity"); put("rel", rel); put("id", id); put("today", today())
            put("filter", range(days))
        }) ?: return null
        return try { StashJson.decodeFromJsonElement(StatsEntity.serializer(), r) } catch (e: Exception) { null }
    }

    /** Watch summary for many scenes at once (badges on cards). */
    suspend fun summary(ids: List<String>): Map<String, StatsRow> {
        if (ids.isEmpty()) return emptyMap()
        val r = op(buildJsonObject {
            put("op", "query"); put("q", "summary"); put("rel", "scene"); put("today", today())
            putJsonArray("ids") { ids.forEach { add(JsonPrimitive(it)) } }
            put("filter", buildJsonObject { })
        }) ?: return emptyMap()
        return try {
            when (r) {
                is JsonObject -> r.mapValues { StashJson.decodeFromJsonElement(StatsRow.serializer(), it.value) }
                is JsonArray -> r.map { StashJson.decodeFromJsonElement(StatsRow.serializer(), it) }.associateBy { it.id }
                else -> emptyMap()
            }
        } catch (e: Exception) { emptyMap() }
    }
}

