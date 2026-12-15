package com.mennoxos.stash

import com.mennoxos.stash.ratings.Elo
import com.mennoxos.stash.ratings.EntityRatings
import com.mennoxos.stash.ratings.RKind
import com.mennoxos.stash.ratings.RatingsConfig
import com.mennoxos.stash.ratings.VsLog
import com.mennoxos.stash.ratings.VsLogEntry
import com.mennoxos.stash.ratings.VsStats
import com.mennoxos.stash.ratings.VsSummary
import com.mennoxos.stash.ratings.Winner
import com.mennoxos.stash.ratings.aggregate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * The rating and VS rules must match the Stash Ratings plugin exactly, or the phone and the web
 * would disagree. The fixtures are copied from stash-ratings/tests/fixtures.
 */
class RatingsLogicTest {
    private fun res(name: String) = Json.parseToJsonElement(javaClass.classLoader!!.getResource(name)!!.readText())

    @Test fun aggregateMatchesThePluginFixtures() {
        for (f in res("ratings-aggregate-fixtures.json").jsonArray) {
            val o = f.jsonObject
            val cfg = RatingsConfig.parse(o["config"])
            val ratings = o["ratings"]!!.jsonObject.mapValues { it.value.jsonPrimitive.doubleOrNull!! }
            val r = aggregate(cfg, RKind.Performer, ratings)
            val name = o["name"]!!.jsonPrimitive.content
            assertEquals(name, o["score"]!!.jsonPrimitive.doubleOrNull, r.score)
            assertEquals("$name rated", o["rated"]!!.jsonPrimitive.int, r.rated)
        }
    }

    @Test fun eloMatchesThePluginFixtures() {
        for (f in res("ratings-vs-fixtures.json").jsonObject["elo"]!!.jsonArray) {
            val o = f.jsonObject
            val w = when (o["winner"]!!.jsonPrimitive.content) { "a" -> Winner.A; "b" -> Winner.B; else -> Winner.Draw }
            val (a, b) = Elo.apply(VsStats.parse(o["a"]!!.jsonObject), VsStats.parse(o["b"]!!.jsonObject), w)
            val e = o["expect"]!!.jsonObject
            val name = o["name"]!!.jsonPrimitive.content
            assertEquals("$name a", e["a"]!!.jsonPrimitive.doubleOrNull!!, a.elo, 0.0)
            assertEquals("$name b", e["b"]!!.jsonPrimitive.doubleOrNull!!, b.elo, 0.0)
        }
    }

    @Test fun configParsesThePluginJsonString() {
        val raw = buildJsonObject {
            put("scale", "points10"); put("aggregate", "mean")
            put("categories", Json.parseToJsonElement("""[{"id":"face","name":"Face"},{"name":"Body","enabled":false},{"name":" "}]"""))
        }
        val cfg = RatingsConfig.parse(JsonPrimitive(raw.toString()))
        assertTrue(cfg.fromServer)
        assertEquals(listOf("face"), cfg.categoriesFor(RKind.Performer).map { it.id })
        assertEquals("rewatch", cfg.categoriesFor(RKind.Scene).last().id) // scene default seeded
        assertEquals(73.0, cfg.fromDisplay(7.3), 0.0)
        assertEquals("7.3", cfg.format(73.0))
        val stars = RatingsConfig()
        assertFalse(stars.fromServer)
        assertEquals(70.0, stars.fromDisplay(3.7), 0.0) // snaps to 0.5 stars
        assertEquals("3.5", stars.format(70.0))
        assertEquals(10.0, stars.valueAt(0.05f), 0.0) // first half star
        assertEquals(100.0, stars.valueAt(1f), 0.0)
    }

    @Test fun customFieldsParse() {
        val cf = Json.parseToJsonElement("""{"rating.face":"80","rating.score":75.5,"rating.notes":"hi","rating.preset":"balanced","vs.elo":1612.5,"vs.wins":3,"vs.losses":"1","other":1}""").jsonObject
        val r = EntityRatings.parse(cf)
        assertEquals(mapOf("face" to 80.0), r.ratings)
        assertEquals(75.5, r.score!!, 0.0)
        assertEquals("hi", r.notes)
        assertTrue(r.vs.ranked)
        assertEquals(4, r.vs.matches)
        assertEquals(1500.0, EntityRatings.parse(JsonObject(emptyMap())).vs.elo, 0.0)
    }

    @Test fun matchmakingAndBracket() {
        data class E(val id: String, val s: VsStats)
        val pool = listOf(E("1", VsStats(1500.0, true, wins = 20)), E("2", VsStats()), E("3", VsStats(1510.0, true, wins = 20)), E("4", VsStats(1900.0, true, wins = 20)))
        repeat(30) { seed ->
            val p = Elo.pickRanked(pool, { it.s }, { it.id }, emptyList(), Random(seed))!!
            assertTrue("least played is in", p.first.id == "2" || p.second.id == "2")
        }
        assertNull(Elo.pickRanked(pool.take(1), { it.s }, { it.id }, emptyList(), Random(1)))
        val nine = (1..9).map { E("$it", VsStats(2000.0 - it, true)) }
        val r = Elo.seedBracket(nine) { it.s }
        assertEquals(listOf("1" to "8", "4" to "5", "2" to "7", "3" to "6"), r.map { it.first.id to it.second.id })
        assertEquals(2, Elo.nextRound(r.map { it.first }).size)
        assertTrue(Elo.nextRound(listOf(r[0].first)).isEmpty())
    }

    @Test fun logMergesAndSummarizes() {
        val t = { i: Int -> "2026-01-01T00:0$i:00Z" }
        val a = VsLog(1, listOf(VsLogEntry("x", t(2), a = "1", b = "2", an = "A", bn = "B", w = "b", ra = 1700.0, rb = 1500.0)))
        val b = VsLog(1, listOf(
            a.entries[0],
            VsLogEntry("y", t(1), a = "2", b = "1", an = "B", bn = "A", w = "b", ra = 1520.0, rb = 1680.0),
            VsLogEntry("z", t(3), type = "run", m = "winner", champ = "1", cn = "A", streak = 6),
        ))
        val m = VsLog.merge(a, b)
        assertEquals(listOf("y", "x", "z"), m.entries.map { it.id })
        val back = VsLog.parse(JsonPrimitive(m.encode()))
        assertEquals(3, back.entries.size)
        val s = VsSummary.of(m, RKind.Performer, "2026-01-01")
        assertEquals(2, s.total)
        assertEquals(2, s.today)
        assertEquals(200.0, s.upsets.first().gap, 0.0)
        assertEquals(2, s.rivalries.first().n)
        assertEquals(6, s.bestRun!!.streak)
        val many = VsLog(1, (0 until VsLog.CAP + 3).map { VsLogEntry("e$it", "2026-01-01T00:00:%02d.%03dZ".format(it / 1000, it % 1000)) })
        assertEquals(VsLog.CAP, VsLog.merge(many, VsLog()).entries.size)
    }
}
