package com.mennoxos.stash.ratings

import com.mennoxos.stash.data.StashClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.time.Instant
import kotlin.random.Random

/** A performer or scene as VS mode and the rankings show it. */
data class VsEntry(
    val id: String,
    val kind: RKind,
    val name: String,
    val image: String?,
    val sub: String = "",
    val stats: VsStats = VsStats(),
    val score: Double? = null,
    val rating100: Int? = null,
)

data class EntityState(
    val kind: RKind,
    val id: String,
    val name: String,
    val image: String?,
    val rating100: Int?,
    val r: EntityRatings,
)

data class MatchResult(val entry: VsLogEntry, val a: VsStats, val b: VsStats)

enum class Pool(val key: String) { All("all"), Favorites("favorites"), Rated("rated"), Ranked("ranked") }

/**
 * Reads and writes ratings and VS stats in Stash with the same rules as the Stash Ratings plugin,
 * so whatever is rated here shows up in the web UI and the other way round.
 */
class RatingsRepository(private val client: StashClient, private val scope: CoroutineScope) {

    private class K(val one: String, val many: String, val list: String, val update: String, val input: String, val filterArg: String, val filterType: String, val fields: String)

    private fun k(kind: RKind) = when (kind) {
        RKind.Performer -> K("findPerformer", "findPerformers", "performers", "performerUpdate", "PerformerUpdateInput", "performer_filter", "PerformerFilterType",
            "id name image_path rating100 favorite custom_fields")
        RKind.Scene -> K("findScene", "findScenes", "scenes", "sceneUpdate", "SceneUpdateInput", "scene_filter", "SceneFilterType",
            "id title rating100 organized custom_fields paths { screenshot } files { basename } performers { name } studio { name }")
    }

    /** Fires after this device changed ratings or VS stats of an entity, so open screens refresh. */
    private val _changes = MutableSharedFlow<Pair<RKind, String>>(extraBufferCapacity = 16)
    val changes: SharedFlow<Pair<RKind, String>> = _changes

    private val _config = MutableStateFlow<RatingsConfig?>(null)
    val config: StateFlow<RatingsConfig?> = _config
    private var configAt = 0L

    // ------------------------------------------------------------ plugin settings (one map)

    suspend fun pluginSettings(): JsonObject {
        val d = client.query("query { configuration { plugins } }")
        val all = d["configuration"]?.jsonObject?.get("plugins") as? JsonObject
        return all?.get(PLUGIN_ID) as? JsonObject ?: JsonObject(emptyMap())
    }

    /** configurePlugin replaces the whole map: read it, change only [patch]'s keys, write it all back. */
    suspend fun savePluginKeys(patch: Map<String, JsonElement>) {
        val cur = pluginSettings()
        val input = JsonObject(cur + patch)
        client.query(
            "mutation(\$id: ID!, \$input: Map!) { configurePlugin(plugin_id: \$id, input: \$input) }",
            buildJsonObject { put("id", PLUGIN_ID); put("input", input) },
        )
    }

    /** The plugin's config, refreshed at most every 30 s unless [force]. */
    suspend fun loadConfig(force: Boolean = false): RatingsConfig {
        val cached = _config.value
        if (!force && cached != null && System.currentTimeMillis() - configAt < 30_000) return cached
        val cfg = runCatching { RatingsConfig.parse(pluginSettings()["config"]) }.getOrElse { cached ?: RatingsConfig() }
        _config.value = cfg; configAt = System.currentTimeMillis()
        return cfg
    }

    // ------------------------------------------------------------ ratings

    private fun nameOf(o: JsonObject): String {
        o.str("name")?.takeIf { it.isNotBlank() }?.let { return it }
        o.str("title")?.takeIf { it.isNotBlank() }?.let { return it }
        val base = (o["files"] as? JsonArray)?.firstOrNull()?.let { (it as? JsonObject)?.str("basename") }
        return base?.substringBeforeLast('.') ?: "#${o.str("id")}"
    }
    private fun imageOf(o: JsonObject): String? = o.str("image_path") ?: (o["paths"] as? JsonObject)?.str("screenshot")
    private fun cf(o: JsonObject?): JsonObject = (o?.get("custom_fields") as? JsonObject) ?: JsonObject(emptyMap())

    private suspend fun fetch(kind: RKind, id: String): JsonObject {
        val q = k(kind)
        val d = client.query("query(\$id: ID!) { ${q.one}(id: \$id) { ${q.fields} } }", buildJsonObject { put("id", id) })
        return d[q.one] as? JsonObject ?: throw IllegalStateException("${kind.label} $id not found")
    }

    suspend fun get(kind: RKind, id: String): EntityState {
        val o = fetch(kind, id)
        return EntityState(kind, id, nameOf(o), imageOf(o), o.num("rating100")?.toInt(), EntityRatings.parse(cf(o)))
    }

    /**
     * Changes some categories ([partial]: category id -> 0..100, or null to clear), recomputes the
     * score, and writes rating.score and (if the plugin says so) the native rating, like setEntityRatings.
     */
    suspend fun set(kind: RKind, id: String, partial: Map<String, Double?>, notes: String? = null): EntityState {
        val cfg = loadConfig()
        val q = k(kind)
        val cur = cf(fetch(kind, id)).toMutableMap()
        var removed = false
        for ((cat, v) in partial) {
            val key = FIELD + cat
            if (v == null) { if (cur.remove(key) != null) removed = true }
            else cur[key] = JsonPrimitive(round1(v.coerceIn(0.0, 100.0)))
        }
        if (notes != null) {
            if (notes.isNotBlank()) cur["rating.notes"] = JsonPrimitive(notes) else if (cur.remove("rating.notes") != null) removed = true
        }
        val agg = aggregate(cfg, kind, EntityRatings.parse(JsonObject(cur)).ratings)
        if (agg.score == null) { if (cur.remove(SCORE_FIELD) != null) removed = true } else cur[SCORE_FIELD] = JsonPrimitive(agg.score)
        cur["rating.updated"] = JsonPrimitive(Instant.now().toString())
        val input = buildJsonObject {
            put("id", id)
            putJsonObject("custom_fields") { put(if (removed) "full" else "partial", JsonObject(cur)) }
            val native = toNative(agg.score)
            if (cfg.syncFor(kind) && native != null) put("rating100", native)
        }
        val d = client.query("mutation(\$i: ${q.input}!) { ${q.update}(input: \$i) { ${q.fields} } }", buildJsonObject { put("i", input) })
        val o = d[q.update] as? JsonObject ?: throw IllegalStateException("Update failed")
        _changes.tryEmit(kind to id)
        return EntityState(kind, id, nameOf(o), imageOf(o), o.num("rating100")?.toInt(), EntityRatings.parse(cf(o)))
    }

    // ------------------------------------------------------------ lists

    private fun toEntry(kind: RKind, o: JsonObject): VsEntry {
        val r = EntityRatings.parse(cf(o))
        val sub = if (kind == RKind.Scene) listOfNotNull(
            (o["studio"] as? JsonObject)?.str("name"),
            (o["performers"] as? JsonArray)?.mapNotNull { (it as? JsonObject)?.str("name") }?.take(3)?.joinToString(", ")?.takeIf { it.isNotEmpty() },
        ).joinToString(" · ") else ""
        return VsEntry(o.str("id")!!, kind, nameOf(o), imageOf(o), sub, r.vs, r.score, o.num("rating100")?.toInt())
    }

    private suspend fun findMany(kind: RKind, filter: JsonObject, entityFilter: JsonObject): List<VsEntry> {
        val q = k(kind)
        val d = client.query(
            "query(\$f: FindFilterType, \$pf: ${q.filterType}) { ${q.many}(filter: \$f, ${q.filterArg}: \$pf) { count ${q.list} { ${q.fields} } } }",
            buildJsonObject { put("f", filter); put("pf", entityFilter) },
        )
        val arr = (d[q.many] as? JsonObject)?.get(q.list) as? JsonArray ?: return emptyList()
        return arr.mapNotNull { (it as? JsonObject)?.let { o -> toEntry(kind, o) } }
    }

    private fun notNull(field: String) = buildJsonObject {
        putJsonArray("custom_fields") { add(buildJsonObject { put("field", field); put("modifier", "NOT_NULL"); put("value", JsonArray(emptyList())) }) }
    }

    /** VS candidates in random order. */
    suspend fun pool(kind: RKind, pool: Pool, limit: Int = 300): List<VsEntry> {
        val pf = when (pool) {
            Pool.All -> JsonObject(emptyMap())
            Pool.Favorites -> if (kind == RKind.Performer) buildJsonObject { put("filter_favorites", true) }
            else buildJsonObject { putJsonObject("rating100") { put("value", 80); put("modifier", "GREATER_THAN") } }
            Pool.Rated -> notNull(SCORE_FIELD)
            Pool.Ranked -> notNull(VsFields.ELO)
        }
        return findMany(kind, buildJsonObject { put("per_page", limit); put("sort", "random_${Random.nextInt(1, 99_999_999)}") }, pf)
    }

    /** Everyone with an Elo, best first. */
    suspend fun eloBoard(kind: RKind): List<VsEntry> =
        findMany(kind, buildJsonObject { put("per_page", -1) }, notNull(VsFields.ELO)).sortedByDescending { it.stats.elo }

    /** Everyone with a category score, best first. */
    suspend fun scoreBoard(kind: RKind): List<VsEntry> =
        findMany(kind, buildJsonObject { put("per_page", -1) }, notNull(SCORE_FIELD)).sortedByDescending { it.score ?: 0.0 }

    // ------------------------------------------------------------ VS

    private fun statsFields(s: VsStats, now: String) = buildJsonObject {
        put(VsFields.ELO, round1(s.elo)); put(VsFields.WINS, s.wins); put(VsFields.LOSSES, s.losses); put(VsFields.DRAWS, s.draws)
        put(VsFields.BEST, s.bestStreak); put(VsFields.TITLES, s.titles); put(VsFields.LAST, now)
    }

    /**
     * Plays one match: reads both sides fresh (the web UI may have played since), applies Elo, writes
     * both in one request and queues the log entry. [streak] is the winner's winner-stays streak.
     */
    suspend fun recordMatch(kind: RKind, a: String, b: String, w: Winner, mode: VsMode, run: String?, streak: Int = 0): MatchResult {
        val q = k(kind)
        val d = client.query(
            "query(\$a: ID!, \$b: ID!) { a: ${q.one}(id: \$a) { ${q.fields} } b: ${q.one}(id: \$b) { ${q.fields} } }",
            buildJsonObject { put("a", a); put("b", b) },
        )
        val oa = d["a"] as? JsonObject ?: throw IllegalStateException("One side of the match no longer exists")
        val ob = d["b"] as? JsonObject ?: throw IllegalStateException("One side of the match no longer exists")
        val sa = VsStats.parse(cf(oa)); val sb = VsStats.parse(cf(ob))
        var (na, nb) = Elo.apply(sa, sb, w)
        if (streak > 0) {
            if (w == Winner.A && streak > na.bestStreak) na = na.copy(bestStreak = streak)
            if (w == Winner.B && streak > nb.bestStreak) nb = nb.copy(bestStreak = streak)
        }
        val now = Instant.now().toString()
        client.query(
            "mutation(\$a: ${q.input}!, \$b: ${q.input}!) { a: ${q.update}(input: \$a) { id } b: ${q.update}(input: \$b) { id } }",
            buildJsonObject {
                putJsonObject("a") { put("id", a); putJsonObject("custom_fields") { put("partial", statsFields(na, now)) } }
                putJsonObject("b") { put("id", b); putJsonObject("custom_fields") { put("partial", statsFields(nb, now)) } }
            },
        )
        val entry = VsLogEntry(
            id = newId(), t = now, k = kind.key, m = mode.key, src = "app", a = a, b = b, an = nameOf(oa), bn = nameOf(ob),
            w = w.key, ra = sa.elo, rb = sb.elo, na = na.elo, nb = nb.elo, run = run,
        )
        queueLog(entry)
        _changes.tryEmit(kind to a); _changes.tryEmit(kind to b)
        return MatchResult(entry, na, nb)
    }

    /** Logs a finished run; a tournament champion also gets a title. */
    suspend fun recordRun(kind: RKind, mode: VsMode, run: String?, champ: VsEntry, streak: Int? = null, size: Int? = null, matches: Int? = null) {
        if (mode == VsMode.Tournament) {
            val q = k(kind)
            val s = VsStats.parse(cf(fetch(kind, champ.id)))
            client.query(
                "mutation(\$i: ${q.input}!) { ${q.update}(input: \$i) { id } }",
                buildJsonObject { putJsonObject("i") { put("id", champ.id); putJsonObject("custom_fields") { putJsonObject("partial") { put(VsFields.TITLES, s.titles + 1) } } } },
            )
            _changes.tryEmit(kind to champ.id)
        }
        queueLog(VsLogEntry(id = newId(), t = Instant.now().toString(), type = "run", k = kind.key, m = mode.key, src = "app", run = run,
            champ = champ.id, cn = champ.name, streak = streak, size = size, n = matches))
        flushLog()
    }

    private val pending = ArrayList<VsLogEntry>()
    private val logLock = Mutex()
    private var flushJob: Job? = null
    private val _log = MutableStateFlow<VsLog?>(null)
    val log: StateFlow<VsLog?> = _log

    private fun queueLog(e: VsLogEntry) {
        synchronized(pending) { pending += e }
        flushJob?.cancel()
        flushJob = scope.launch { delay(1500); runCatching { flushLog() } }
    }

    /** Merges queued entries into the shared log. Failed writes keep the entries for the next try. */
    suspend fun flushLog() = logLock.withLock {
        val batch = synchronized(pending) { pending.toList().also { pending.clear() } }
        if (batch.isEmpty()) return@withLock
        try {
            val merged = VsLog.merge(VsLog.parse(pluginSettings()[LOG_KEY]), VsLog(1, batch))
            savePluginKeys(mapOf(LOG_KEY to JsonPrimitive(merged.encode())))
            _log.value = merged
        } catch (e: Exception) {
            synchronized(pending) { pending.addAll(0, batch) }
            throw e
        }
    }

    suspend fun loadLog(): VsLog {
        val server = VsLog.parse(pluginSettings()[LOG_KEY])
        val mine = synchronized(pending) { pending.toList() }
        return VsLog.merge(server, VsLog(1, mine)).also { _log.value = it }
    }

    private fun newId() = java.lang.Long.toString(System.currentTimeMillis(), 36) + java.lang.Long.toString(Random.nextLong(0, 2_821_109_907_456L), 36)

    companion object {
        const val PLUGIN_ID = "stash-ratings"
        const val LOG_KEY = "vs_log"
    }
}
