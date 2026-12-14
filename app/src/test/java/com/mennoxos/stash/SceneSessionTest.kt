package com.mennoxos.stash

import com.mennoxos.stash.player.SceneSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SceneSessionTest {
    private fun play(s: SceneSession, from: Double, to: Double, t0: Long): Long {
        var t = t0
        var p = from
        while (p < to) { p += 1.0; t += 1000; s.tick(p, true, 1f, t) }
        return t
    }

    @Test fun countsOnlyRealPlayback() {
        val s = SceneSession("1", 600.0, 0, 0.0)
        var t = play(s, 0.0, 30.0, 0)
        // seek forward 200 s: not counted
        t += 1000; s.tick(230.0, true, 1f, t)
        t = play(s, 230.0, 240.0, t)
        assertEquals(40.0, s.secs, 1.5)
        assertEquals(1, s.seeks)
        assertEquals(2, s.ranges().size)
    }

    @Test fun shortClipCountsAfterPercent() {
        val s = SceneSession("2", 12.0, 0, 0.0)
        play(s, 0.0, 4.0, 0)
        assertTrue(s.counts()) // 30% of 12 s = 3.6 s
        val longOne = SceneSession("3", 600.0, 0, 0.0)
        play(longOne, 0.0, 5.0, 0)
        assertFalse(longOne.counts())
    }

    @Test fun loopAddsPlay() {
        val s = SceneSession("4", 10.0, 0, 0.0)
        var t = play(s, 0.0, 9.5, 0)
        t += 1000; s.tick(0.5, true, 1f, t)
        assertEquals(1, s.loops)
        assertTrue(s.completed())
    }

    @Test fun pausedTimeDoesNotCount() {
        val s = SceneSession("5", 100.0, 0, 10.0)
        s.tick(10.0, false, 1f, 60_000)
        assertEquals(0.0, s.secs, 0.01)
    }

    @Test fun mergeRanges() {
        val m = SceneSession.merge(listOf(0.0 to 10.0, 10.5 to 20.0, 40.0 to 50.0))
        assertEquals(listOf(0.0 to 20.0, 40.0 to 50.0), m)
    }
}
