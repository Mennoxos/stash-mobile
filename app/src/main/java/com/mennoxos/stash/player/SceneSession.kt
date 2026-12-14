package com.mennoxos.stash.player

import java.util.UUID
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Counts how much of a scene was really watched, the same way the Stash Stats web tracker does:
 * time only grows when the position advances no faster than the wall clock allows (times the
 * playback rate), so seeks, buffering and scrubbing don't inflate it. Continuous stretches become
 * ranges; a jump closes one. A wrap from the end back to the start counts as another play (loop).
 *
 * Pure Kotlin: [tick] is fed the player position, and it's unit tested.
 */
class SceneSession(val sceneId: String, val duration: Double?, startedAt: Long, startPos: Double) {
    val id: String = UUID.randomUUID().toString()
    val start: Long = startedAt
    var end: Long = startedAt
        private set
    var secs = 0.0
        private set
    var seeks = 0
        private set
    var loops = 0
        private set
    var rate = 1f
        private set
    val pos0: Double = startPos
    var pos1: Double = startPos
        private set

    private val closed = mutableListOf<Pair<Double, Double>>()
    private var curFrom: Double? = null
    private var lastPos: Double = startPos
    private var lastWall: Long = startedAt

    fun tick(position: Double, playing: Boolean, playbackRate: Float, now: Long) {
        val dtWall = (now - lastWall) / 1000.0
        val dPos = position - lastPos
        rate = playbackRate
        val allowed = dtWall * max(playbackRate, 0.1f) + 1.5
        val dur = duration ?: 0.0
        when {
            // looped: was near the end, now near the start
            playing && dur > 0 && lastPos >= dur * 0.85 && position < min(3.0, dur * 0.2) && dPos < 0 -> {
                closeRange(lastPos)
                loops++
                curFrom = position
                secs += max(0.0, dur - lastPos) + position
                end = now
            }
            playing && dPos >= 0 && dPos <= allowed && dtWall < 10 -> {
                if (curFrom == null) curFrom = lastPos
                secs += dPos
                end = now
            }
            abs(dPos) > 0.5 -> {
                // a seek (or a long stall): close the running stretch
                closeRange(lastPos)
                seeks++
                curFrom = if (playing) position else null
            }
            !playing -> {
                closeRange(lastPos)
                curFrom = null
            }
        }
        lastPos = position
        lastWall = now
        pos1 = position
    }

    private fun closeRange(at: Double) {
        val from = curFrom ?: return
        if (at > from + 0.2) closed += from to at
        curFrom = null
    }

    fun ranges(): List<Pair<Double, Double>> {
        val all = closed.toMutableList()
        curFrom?.let { if (lastPos > it + 0.2) all += it to lastPos }
        return merge(all)
    }

    fun coverage(): Double? {
        val d = duration ?: return null
        if (d <= 0) return null
        return min(1.0, ranges().sumOf { it.second - it.first } / d)
    }

    fun completed(): Boolean {
        val c = coverage()
        val d = duration ?: 0.0
        return loops > 0 || (c != null && c >= 0.9) || (d > 0 && pos1 >= d * 0.97 && secs >= min(120.0, d * 0.25))
    }

    /** Matches stash-stats: min(minSeconds, minPercent of the clip), floor 1.5 s, or finished/looped. */
    fun counts(minSeconds: Double = 10.0, minPercent: Double = 30.0): Boolean {
        val d = duration ?: 0.0
        val need = if (d > 0) max(1.5, min(minSeconds, d * minPercent / 100.0)) else minSeconds
        return secs >= need || completed()
    }

    companion object {
        fun merge(list: List<Pair<Double, Double>>): List<Pair<Double, Double>> {
            if (list.isEmpty()) return list
            val sorted = list.sortedBy { it.first }
            val out = mutableListOf(sorted.first())
            for (r in sorted.drop(1)) {
                val last = out.last()
                if (r.first <= last.second + 1.0) out[out.size - 1] = last.first to max(last.second, r.second) else out += r
            }
            return out.map { (a, b) -> (Math.round(a * 10) / 10.0) to (Math.round(b * 10) / 10.0) }
        }
    }
}
