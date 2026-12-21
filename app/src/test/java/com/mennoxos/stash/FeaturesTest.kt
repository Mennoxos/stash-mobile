package com.mennoxos.stash

import androidx.test.core.app.ApplicationProvider
import com.mennoxos.stash.data.HomeSections
import com.mennoxos.stash.data.Ref
import com.mennoxos.stash.data.Scene
import com.mennoxos.stash.data.VideoFile
import com.mennoxos.stash.data.WatchQueue
import com.mennoxos.stash.ui.screens.rank
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FeaturesTest {
    @Test fun queueKeepsOrderAndIsPerServer() {
        val q = WatchQueue(ApplicationProvider.getApplicationContext())
        q.useServer("http://a:9999")
        q.clear()
        q.add("1"); q.add("2"); q.add("3")
        q.playNext("3")
        assertEquals(listOf("3", "1", "2"), q.ids.value)
        q.move("3", 5)
        assertEquals(listOf("1", "2", "3"), q.ids.value)
        assertEquals("2", q.nextAfter("1"))
        q.remove("2")
        assertEquals(listOf("1", "3"), q.ids.value)
        q.useServer("http://b:9999/")
        assertEquals(emptyList<String>(), q.ids.value)
        q.useServer("http://a:9999/")
        assertEquals(listOf("1", "3"), q.ids.value)
        val reopened = WatchQueue(ApplicationProvider.getApplicationContext()).also { it.useServer("http://a:9999") }
        assertEquals(listOf("1", "3"), reopened.ids.value)
        q.clear()
        assertNull(q.nextAfter("1"))
    }

    @Test fun homeSectionsKeepOrderAndAddNewOnes() {
        val parsed = HomeSections.parse("top,-cont,added,bogus")
        assertEquals("top" to true, parsed[0])
        assertEquals("cont" to false, parsed[1])
        assertEquals(HomeSections.all.size, parsed.size)
        assertEquals("top,-cont,added", HomeSections.format(parsed).split(',').take(3).joinToString(","))
        assertEquals(HomeSections.all.map { it.first to true }, HomeSections.parse(""))
    }

    @Test fun insightsRankByWatchTime() {
        fun sc(id: String, plays: Int, secs: Double?, vararg who: String) = Scene(
            id = id, play_count = plays, play_duration = secs,
            files = listOf(VideoFile(duration = 600.0)), performers = who.map { Ref(it, "P$it") },
        )
        val r = rank(
            listOf(sc("1", 1, 3000.0, "a"), sc("2", 5, 500.0, "b", "a"), sc("3", 2, null, "c"), sc("4", 0, 0.0, "d")),
            { it.performers }, { it.id }, { it.name }, { it.image_path },
        )
        assertEquals(listOf("a", "c", "b"), r.map { it.id })
        assertEquals(6, r[0].plays)
        assertEquals(1200.0, r[1].seconds, 0.01)
    }
}
