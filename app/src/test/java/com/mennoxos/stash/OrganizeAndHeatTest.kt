package com.mennoxos.stash

import com.mennoxos.stash.data.HeatMath
import com.mennoxos.stash.data.NameEntry
import com.mennoxos.stash.organize.Catalog
import com.mennoxos.stash.organize.Reason
import com.mennoxos.stash.organize.Suggest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OrganizeAndHeatTest {
    private val people = listOf(
        NameEntry("1", "Ava Lane", aliases = listOf("Ava L")),
        NameEntry("2", "Mia Stone"),
        NameEntry("3", "Ann"),
        NameEntry("4", "Sky Bri", count = 40),
        NameEntry("5", "Lexi Marvel", aliases = listOf("Alexis Marvel")),
        NameEntry("6", "Ava"),
        NameEntry("7", "Zoë Kravitz"),
    )

    private fun names(text: String) = Suggest.match(text, people).map { it.entry.name }

    @Test fun wordsSplitCamelCaseDigitsAndSeparators() {
        assertEquals(listOf("ava", "lane", "beach", "day", "1080", "p"), Suggest.words("AvaLane_beach-day.1080p"))
        assertEquals(listOf("zoe", "kravitz"), Suggest.words("Zoë.Kravitz"))
    }

    @Test fun matchesNamesSpelledManyWays() {
        assertEquals("Ava Lane", names("/media/clips/ava.lane-golden_hour_1080p.mp4").first())
        assertEquals("Ava Lane", names("/media/AvaLane/clip01.mp4").first())
        assertEquals("Mia Stone", names("/media/x/MIA_STONE - rooftop.mkv").first())
        assertTrue("Lexi Marvel" in names("/sets/alexis marvel/IMG_0001.jpg"))
        assertTrue("Zoë Kravitz" in names("/media/zoe kravitz/a.mp4"))
    }

    @Test fun shortSingleNamesOnlyMatchWholeWords() {
        assertTrue("Ann" !in names("/media/annual_review.mp4"))
        assertTrue("Ann" in names("/media/ann - beach.mp4"))
    }

    @Test fun longerNameWinsOverItsFirstWord() {
        val n = names("/media/ava lane/clip.mp4")
        assertEquals("Ava Lane", n.first())
        assertTrue("Ava" !in n)
    }

    @Test fun haystackUsesFileAndLastTwoFolders() {
        assertEquals("Sky Bri summer clip", Suggest.haystack("/root/deep/Sky Bri/summer/clip.mp4").let { it.split(' ').takeLast(4).joinToString(" ") })
        assertEquals("Ava Lane Beach Day", Suggest.folderTitle("/media/sets/ava_lane-beach_day"))
        assertEquals("/media/sets", Suggest.folderOf("/media/sets/img.jpg"))
    }

    @Test fun mergeKeepsOrderDropsAssignedAndDuplicates() {
        val m = Suggest.merge(setOf("2"), 10, Reason.Filename to listOf(people[0], people[1]), Reason.Recent to listOf(people[0], people[3]))
        assertEquals(listOf("Ava Lane", "Sky Bri"), m.map { it.entry.name })
        assertEquals(listOf(Reason.Filename, Reason.Recent), m.map { it.reason })
    }

    @Test fun catalogSearchPrefersPrefixThenContainsThenAlias() {
        val r = Catalog.search(people, "mar")
        assertEquals("Lexi Marvel", r.first().name)
        assertEquals("Ava Lane", Catalog.search(people, "ava l").first().name)
        assertTrue(Catalog.search(people, "alexis").any { it.name == "Lexi Marvel" })
    }

    @Test fun heatFromRangesAndPeak() {
        // 100 s scene: everyone watches 0-100 once, and 60-70 five more times.
        val ranges = listOf(0.0 to 100.0) + List(5) { 60.0 to 70.0 }
        val raw = HeatMath.fromRanges(ranges, 100.0)
        assertEquals(1.0, raw[10], 1e-6)
        assertEquals(6.0, raw[65], 1e-6)
        val smooth = HeatMath.smooth(raw)
        val peak = HeatMath.peak(smooth, 100.0)
        assertNotNull(peak)
        assertTrue("peak at $peak", peak!! in 55.0..62.0)
        val norm = HeatMath.normalize(smooth)
        assertEquals(1f, norm.maxOrNull()!!, 1e-6f)
    }

    @Test fun flatHeatHasNoBestPart() {
        val raw = HeatMath.fromRanges(listOf(0.0 to 300.0, 0.0 to 300.0), 300.0)
        assertNull(HeatMath.peak(HeatMath.smooth(raw), 300.0))
    }

    @Test fun oBumpCreatesAPeak() {
        val raw = HeatMath.fromRanges(listOf(0.0 to 200.0), 200.0)
        HeatMath.bump(raw, 150.0, 200.0, 1.0)
        val peak = HeatMath.peak(HeatMath.smooth(raw), 200.0)
        assertNotNull(peak)
        assertTrue("peak at $peak", peak!! in 132.0..152.0)
    }
}
