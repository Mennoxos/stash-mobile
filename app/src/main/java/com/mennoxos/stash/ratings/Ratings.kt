package com.mennoxos.stash.ratings

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import com.mennoxos.stash.data.StashJson
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/*
 * The Stash Ratings plugin's data model, ported from ratings-core.js and ratings-vs.js
 * (github.com/Mennoxos/stash-ratings, docs/DESIGN.md is the contract). Everything lives in Stash,
 * so the phone and the web UI always show the same ratings and VS stats:
 *   plugin setting "config"   categories, scale, aggregate method   (JSON string)
 *   plugin setting "vs_log"   recent VS matches and runs            (JSON string)
 *   custom fields             rating.<category>, rating.score, vs.elo, vs.wins, ...
 */

enum class RKind(val key: String, val label: String, val plural: String) {
    Performer("performer", "Performer", "Performers"),
    Scene("scene", "Scene", "Scenes");

    companion object {
        fun of(key: String?) = entries.firstOrNull { it.key == key } ?: Performer
    }
}

data class RCategory(
    val id: String,
    val name: String,
    val description: String = "",
    val icon: String? = null,
    val color: String? = null,
    val weight: Double = 1.0,
    val enabled: Boolean = true,
)

data class Scale(val max: Double, val step: Double, val label: String)

data class RatingsConfig(
    val scale: String = "stars5",
    val step: Double = 0.5,
    val aggregate: String = "weighted",
    val ignoreUnrated: Boolean = true,
    val minRated: Int = 1,
    val syncNative: Boolean = true,
    val syncNativeScenes: Boolean = true,
    val categories: List<RCategory> = Presets.balanced,
    val sceneCategories: List<RCategory> = Presets.sceneBalanced,
    /** False when the plugin has never saved a config (the app then uses the same defaults as the plugin). */
    val fromServer: Boolean = false,
) {
    fun categoriesFor(kind: RKind) = (if (kind == RKind.Scene) sceneCategories else categories).filter { it.enabled }
    fun syncFor(kind: RKind) = if (kind == RKind.Scene) syncNativeScenes else syncNative
    val scaleInfo: Scale get() = SCALES[scale] ?: SCALES.getValue("stars5")

    /** 0..100 -> display units (e.g. 3.5 of 5 stars) */
    fun toDisplay(v100: Double?): Double? = v100?.let { (it / 100.0 * scaleInfo.max * 100).roundToInt() / 100.0 }

    /** display units -> 0..100, snapped to the step */
    fun fromDisplay(d: Double): Double {
        val s = scaleInfo
        val st = if (step > 0) step else s.step
        val snapped = (Math.round(d.coerceIn(0.0, s.max) / st) * st).coerceIn(0.0, s.max)
        return round1(snapped / s.max * 100)
    }

    fun format(v100: Double?): String {
        val d = toDisplay(v100) ?: return "–"
        return if (scaleInfo.max == 100.0) d.roundToInt().toString() else ((d * 10).roundToInt() / 10.0).let { if (it == it.toLong().toDouble()) it.toLong().toString() else it.toString() }
    }

    /** Number of segments a rating bar shows and the value of a touch at fraction x (0..1). */
    val segments: Int get() = if (scaleInfo.max <= 5) scaleInfo.max.toInt() else 10
    fun valueAt(x: Float): Double {
        val s = scaleInfo
        val st = if (step > 0) step else s.step
        val d = max(st, ceil(x * s.max / st - 1e-9) * st)
        return fromDisplay(min(s.max, d))
    }
    val bump: Double get() = (if (step > 0) step else scaleInfo.step) / scaleInfo.max * 100

    companion object {
        val SCALES = mapOf(
            "stars5" to Scale(5.0, 0.5, "5 stars"),
            "stars10" to Scale(10.0, 1.0, "10 stars"),
            "points10" to Scale(10.0, 0.1, "0 to 10"),
            "points100" to Scale(100.0, 1.0, "0 to 100"),
        )

        fun parse(raw: JsonElement?): RatingsConfig {
            val o: JsonObject = when (raw) {
                null, is JsonNull -> return RatingsConfig()
                is JsonPrimitive -> runCatching { StashJson.parseToJsonElement(raw.content).jsonObject }.getOrNull() ?: return RatingsConfig()
                is JsonObject -> raw
                else -> return RatingsConfig()
            }
            val scale = o.str("scale")?.takeIf { it in SCALES } ?: "stars5"
            val step = o.num("step")?.takeIf { it > 0 } ?: SCALES.getValue(scale).step
            val agg = o.str("aggregate")?.takeIf { it in listOf("weighted", "mean", "min", "max", "median") } ?: "weighted"
            return RatingsConfig(
                scale = scale,
                step = step,
                aggregate = agg,
                ignoreUnrated = o.bool("ignoreUnrated") != false,
                minRated = max(1, (o.num("minRated") ?: 1.0).toInt()),
                syncNative = o.bool("syncNative") != false,
                syncNativeScenes = o.bool("syncNativeScenes") != false,
                categories = parseCats(o["categories"]) ?: emptyList(),
                sceneCategories = parseCats(o["sceneCategories"]) ?: Presets.sceneBalanced,
                fromServer = true,
            )
        }

        private fun parseCats(e: JsonElement?): List<RCategory>? {
            val arr = runCatching { e?.jsonArray }.getOrNull() ?: return null
            val seen = HashSet<String>()
            return arr.mapNotNull { el ->
                val c = el as? JsonObject ?: return@mapNotNull null
                val name = c.str("name")?.trim().orEmpty()
                if (name.isEmpty()) return@mapNotNull null
                var id = slug(c.str("id") ?: name)
                if (!seen.add(id)) { var n = 2; while (!seen.add("${id}_$n")) n++; id = "${id}_$n" }
                RCategory(
                    id = id, name = name, description = c.str("description").orEmpty(), icon = c.str("icon"), color = c.str("color"),
                    weight = (c.num("weight") ?: 1.0).coerceIn(0.0, 100.0), enabled = c.bool("enabled") != false,
                )
            }
        }

        fun slug(s: String): String {
            val n = java.text.Normalizer.normalize(s.lowercase(), java.text.Normalizer.Form.NFKD).replace(Regex("[\\u0300-\\u036f]"), "")
            return n.replace(Regex("[^a-z0-9]+"), "_").trim('_').ifEmpty { "category" }
        }
    }
}

/** Default category sets, the same as the plugin's "balanced" and "scene-balanced" presets. */
object Presets {
    val balanced = listOf(
        RCategory("face", "Face", icon = "smile", weight = 1.5),
        RCategory("body", "Body", icon = "figure", weight = 1.5),
        RCategory("presence", "Presence", icon = "sparkles", weight = 1.0),
        RCategory("chemistry", "Chemistry", icon = "heart", weight = 1.0),
        RCategory("performance", "Performance", icon = "flame", weight = 1.5),
        RCategory("energy", "Energy", icon = "zap", weight = 1.0),
    )
    val sceneBalanced = listOf(
        RCategory("cast", "Cast", icon = "user", weight = 1.5),
        RCategory("chemistry", "Chemistry", icon = "heart", weight = 1.5),
        RCategory("action", "Action", icon = "flame", weight = 1.5),
        RCategory("production", "Production", icon = "film", weight = 1.0),
        RCategory("rewatch", "Rewatch value", icon = "repeat", weight = 1.0),
    )
}

data class Aggregate(val score: Double?, val rated: Int, val total: Int)

/** Weighted mean (or mean, min, max, median) over the enabled categories, exactly like the plugin. */
fun aggregate(cfg: RatingsConfig, kind: RKind, ratings: Map<String, Double>): Aggregate {
    val cats = cfg.categoriesFor(kind)
    val vals = ArrayList<Double>(); val ws = ArrayList<Double>()
    for (c in cats) {
        var v = ratings[c.id]
        if (v == null) { if (cfg.ignoreUnrated) continue; v = 0.0 }
        vals += v.coerceIn(0.0, 100.0); ws += c.weight
    }
    val rated = cats.count { ratings[it.id] != null }
    if (vals.isEmpty() || rated < cfg.minRated) return Aggregate(null, rated, cats.size)
    val s = when (cfg.aggregate) {
        "min" -> vals.min()
        "max" -> vals.max()
        "median" -> vals.sorted().let { a -> val m = a.size / 2; if (a.size % 2 == 1) a[m] else (a[m - 1] + a[m]) / 2 }
        "mean" -> vals.average()
        else -> { val tw = ws.sum(); if (tw <= 0) vals.average() else vals.indices.sumOf { vals[it] * ws[it] } / tw }
    }
    return Aggregate(round1(s), rated, cats.size)
}

/** Stash treats 0 as unrated, so the native rating is 1..100. */
fun toNative(score: Double?): Int? = score?.let { Math.round(it).toInt().coerceIn(1, 100) }

fun round1(v: Double) = Math.round(v * 10) / 10.0

const val FIELD = "rating."
const val SCORE_FIELD = "rating.score"
private val META = setOf("rating.score", "rating.updated", "rating.notes", "rating.preset")

/** What the plugin keeps in one performer's or scene's custom fields. */
data class EntityRatings(
    val ratings: Map<String, Double> = emptyMap(),
    val score: Double? = null,
    val notes: String = "",
    val updated: String? = null,
    val vs: VsStats = VsStats(),
) {
    companion object {
        fun parse(cf: JsonObject?): EntityRatings {
            if (cf == null) return EntityRatings()
            val r = LinkedHashMap<String, Double>()
            var score: Double? = null; var notes = ""; var updated: String? = null
            for ((k, v) in cf) {
                if (!k.startsWith(FIELD)) continue
                when (k) {
                    SCORE_FIELD -> score = v.numOrNull()
                    "rating.notes" -> notes = (v as? JsonPrimitive)?.content.orEmpty()
                    "rating.updated" -> updated = (v as? JsonPrimitive)?.content
                    "rating.preset" -> {}
                    else -> v.numOrNull()?.let { r[k.removePrefix(FIELD)] = it.coerceIn(0.0, 100.0) }
                }
            }
            return EntityRatings(r, score, notes, updated, VsStats.parse(cf))
        }
        fun isCategoryField(k: String) = k.startsWith(FIELD) && k !in META
    }
}

// ---------------------------------------------------------------- VS

object VsFields {
    const val ELO = "vs.elo"; const val WINS = "vs.wins"; const val LOSSES = "vs.losses"; const val DRAWS = "vs.draws"
    const val BEST = "vs.best_streak"; const val TITLES = "vs.titles"; const val LAST = "vs.last"
    val all = listOf(ELO, WINS, LOSSES, DRAWS, BEST, TITLES, LAST)
}

data class VsStats(
    val elo: Double = START,
    val ranked: Boolean = false,
    val wins: Int = 0,
    val losses: Int = 0,
    val draws: Int = 0,
    val bestStreak: Int = 0,
    val titles: Int = 0,
    val last: String? = null,
) {
    val matches get() = wins + losses + draws
    val winRate: Double? get() = if (matches == 0) null else (wins + draws / 2.0) / matches

    companion object {
        const val START = 1500.0
        fun parse(cf: JsonObject?): VsStats {
            if (cf == null) return VsStats()
            val e = cf[VsFields.ELO]?.numOrNull()
            fun i(k: String) = (cf[k]?.numOrNull() ?: 0.0).let { max(0, Math.round(it).toInt()) }
            return VsStats(
                elo = e ?: START, ranked = e != null,
                wins = i(VsFields.WINS), losses = i(VsFields.LOSSES), draws = i(VsFields.DRAWS),
                bestStreak = i(VsFields.BEST), titles = i(VsFields.TITLES),
                last = (cf[VsFields.LAST] as? JsonPrimitive)?.content,
            )
        }
    }
}

enum class Winner(val key: String) { A("a"), B("b"), Draw("d") }

enum class VsMode(val key: String, val title: String, val blurb: String) {
    Ranked("ranked", "Ranked", "Fair pairs by rating. Every pick moves the Elo ranking."),
    WinnerStays("winner", "Winner stays", "The winner stays on. How long a streak can you build?"),
    Tournament("bracket", "Tournament", "A seeded knockout bracket. One champion."),
}

/** Elo and matchmaking, identical to ratings-vs.js (tests share the fixtures). */
object Elo {
    fun kFactor(matches: Int) = when { matches < 10 -> 40.0; matches < 30 -> 24.0; else -> 16.0 }
    fun expected(ra: Double, rb: Double) = 1.0 / (1.0 + 10.0.pow((rb - ra) / 400.0))

    fun apply(a: VsStats, b: VsStats, w: Winner): Pair<VsStats, VsStats> {
        val sa = when (w) { Winner.A -> 1.0; Winner.B -> 0.0; Winner.Draw -> 0.5 }
        val ea = expected(a.elo, b.elo)
        val na = round1(a.elo + kFactor(a.matches) * (sa - ea))
        val nb = round1(b.elo + kFactor(b.matches) * ((1 - sa) - (1 - ea)))
        return when (w) {
            Winner.A -> a.copy(elo = na, wins = a.wins + 1, ranked = true) to b.copy(elo = nb, losses = b.losses + 1, ranked = true)
            Winner.B -> a.copy(elo = na, losses = a.losses + 1, ranked = true) to b.copy(elo = nb, wins = b.wins + 1, ranked = true)
            Winner.Draw -> a.copy(elo = na, draws = a.draws + 1, ranked = true) to b.copy(elo = nb, draws = b.draws + 1, ranked = true)
        }
    }

    fun pairKey(a: String, b: String) = if (a < b) "$a|$b" else "$b|$a"

    /** Least played first (within 2 of the minimum), opponent among the 5 closest in Elo not met recently. */
    fun <T> pickRanked(pool: List<T>, stats: (T) -> VsStats, id: (T) -> String, recent: Collection<String>, rnd: kotlin.random.Random): Pair<T, T>? {
        if (pool.size < 2) return null
        val minM = pool.minOf { stats(it).matches }
        val first = pool.filter { stats(it).matches <= minM + 2 }
        val a = first[rnd.nextInt(first.size)]
        var rest = pool.filter { id(it) != id(a) }
        val fresh = rest.filter { pairKey(id(a), id(it)) !in recent }
        if (fresh.isNotEmpty()) rest = fresh
        val near = rest.sortedBy { abs(stats(it).elo - stats(a).elo) }.take(5)
        val b = near[rnd.nextInt(near.size)]
        return if (rnd.nextBoolean()) a to b else b to a
    }

    fun <T> pickChallenger(pool: List<T>, id: (T) -> String, champ: String, faced: Collection<String>, rnd: kotlin.random.Random): T? {
        var c = pool.filter { id(it) != champ && id(it) !in faced }
        if (c.isEmpty()) c = pool.filter { id(it) != champ }
        return if (c.isEmpty()) null else c[rnd.nextInt(c.size)]
    }

    /** Best Elo first, standard bracket order (1 v 8, 4 v 5, 2 v 7, 3 v 6 for eight). */
    fun <T> seedBracket(entries: List<T>, stats: (T) -> VsStats): List<Pair<T, T>> {
        var n = 1
        while (n * 2 <= entries.size) n *= 2
        val seeded = entries.sortedByDescending { stats(it).elo }.take(n)
        var order = listOf(1)
        while (order.size < n) {
            val m = order.size * 2 + 1
            order = order.flatMap { listOf(it, m - it) }
        }
        return order.chunked(2).map { seeded[it[0] - 1] to seeded[it[1] - 1] }
    }

    fun <T> nextRound(winners: List<T>): List<Pair<T, T>> = winners.chunked(2).filter { it.size == 2 }.map { it[0] to it[1] }
}

/** One entry of the shared "vs_log" plugin setting. Names are stored so the log reads well later. */
@Serializable
data class VsLogEntry(
    val id: String,
    val t: String,
    val k: String = "performer",
    val m: String = "ranked",
    val src: String? = null,
    val type: String? = null,
    val a: String? = null,
    val b: String? = null,
    val an: String? = null,
    val bn: String? = null,
    val w: String? = null,
    val ra: Double? = null,
    val rb: Double? = null,
    val na: Double? = null,
    val nb: Double? = null,
    val run: String? = null,
    val champ: String? = null,
    val cn: String? = null,
    val streak: Int? = null,
    val size: Int? = null,
    val n: Int? = null,
) {
    val isRun get() = type == "run"
}

@Serializable
data class VsLog(val version: Int = 1, val entries: List<VsLogEntry> = emptyList()) {
    companion object {
        const val CAP = 600
        fun parse(raw: JsonElement?): VsLog {
            val text = (raw as? JsonPrimitive)?.content ?: (raw as? JsonObject)?.toString() ?: return VsLog()
            return runCatching { StashJson.decodeFromString(serializer(), text) }.getOrDefault(VsLog())
                .let { l -> l.copy(entries = l.entries.filter { it.id.isNotEmpty() && it.t.isNotEmpty() }) }
        }
        /** Union by id, oldest first, newest [CAP] kept: two devices writing at once lose nothing. */
        fun merge(a: VsLog, b: VsLog): VsLog {
            val by = LinkedHashMap<String, VsLogEntry>()
            (a.entries + b.entries).forEach { by[it.id] = it }
            val all = by.values.sortedWith(compareBy<VsLogEntry> { it.t }.thenBy { it.id })
            return VsLog(1, all.takeLast(CAP))
        }
    }
    fun encode(): String = StashJson.encodeToString(serializer(), this)
}

data class Rivalry(val a: String, val b: String, val an: String?, val bn: String?, val n: Int, val aw: Int, val bw: Int)
data class Upset(val m: VsLogEntry, val gap: Double)

data class VsSummary(
    val total: Int,
    val today: Int,
    val days: Int,
    val recent: List<VsLogEntry>,
    val upsets: List<Upset>,
    val rivalries: List<Rivalry>,
    val bestRun: VsLogEntry?,
    val champions: List<VsLogEntry>,
) {
    companion object {
        fun of(log: VsLog, kind: RKind?, todayIso: String = java.time.LocalDate.now(java.time.ZoneOffset.UTC).toString()): VsSummary {
            val entries = log.entries.filter { kind == null || it.k == kind.key }
            val matches = entries.filter { !it.isRun && it.a != null && it.b != null }
            val runs = entries.filter { it.isRun }
            data class P(val a: String, val b: String, val an: String?, val bn: String?, var n: Int = 0, var aw: Int = 0, var bw: Int = 0)
            val pairs = LinkedHashMap<String, P>()
            val upsets = ArrayList<Upset>()
            val byDay = HashMap<String, Int>()
            for (m in matches) {
                val p = pairs.getOrPut(Elo.pairKey(m.a!!, m.b!!)) { P(m.a, m.b, m.an, m.bn) }
                p.n++
                val win = when (m.w) { "a" -> m.a; "b" -> m.b; else -> null }
                if (win == p.a) p.aw++ else if (win == p.b) p.bw++
                if (m.w != "d" && m.ra != null && m.rb != null) {
                    val gap = if (m.w == "a") m.rb - m.ra else m.ra - m.rb
                    if (gap > 0) upsets += Upset(m, round1(gap))
                }
                val day = m.t.take(10)
                byDay[day] = (byDay[day] ?: 0) + 1
            }
            return VsSummary(
                total = matches.size,
                today = byDay[todayIso] ?: 0,
                days = byDay.size,
                recent = matches.takeLast(30).reversed(),
                upsets = upsets.sortedByDescending { it.gap }.take(5),
                rivalries = pairs.values.filter { it.n > 1 }.sortedWith(compareByDescending<P> { it.n }.thenBy { abs(it.aw - it.bw) })
                    .take(5).map { Rivalry(it.a, it.b, it.an, it.bn, it.n, it.aw, it.bw) },
                bestRun = runs.filter { it.m == "winner" }.maxByOrNull { it.streak ?: 0 },
                champions = runs.filter { it.m == "bracket" }.takeLast(10).reversed(),
            )
        }
    }
}

// ---------------------------------------------------------------- json helpers

internal fun JsonElement.numOrNull(): Double? = (this as? JsonPrimitive)?.let { p -> p.doubleOrNull ?: p.content.toDoubleOrNull() }?.takeIf { it.isFinite() }
internal fun JsonObject.str(k: String): String? = (this[k] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content
internal fun JsonObject.num(k: String): Double? = this[k]?.numOrNull()
internal fun JsonObject.bool(k: String): Boolean? = (this[k] as? JsonPrimitive)?.booleanOrNull
