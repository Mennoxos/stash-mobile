package com.mennoxos.stash.player

import android.os.Build
import android.util.Log
import com.mennoxos.stash.StashApp
import com.mennoxos.stash.data.PlayEvent
import com.mennoxos.stash.data.Scene
import com.mennoxos.stash.data.StashRepository
import com.mennoxos.stash.data.StatsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Sends what was watched back to the server:
 *  - Stash itself: resume point and play duration (sceneSaveActivity), and one play (sceneAddPlay)
 *    once the session counts, so Continue watching and play counts match the web UI.
 *  - The Stash Stats plugin, when installed: the full session (ranges, coverage, loops, device),
 *    in the same format its web tracker records, under the same id while it grows.
 */
class PlaybackReporter(
    private val repo: StashRepository,
    private val stats: StatsRepository,
    private val scope: CoroutineScope,
) {
    private class Live(
        val session: SceneSession,
        val scene: Scene,
        val source: String,
        var savedSecs: Double = 0.0,
        var playAdded: Boolean = false,
        var lastActivity: Long = 0,
        var lastStats: Long = 0,
        var sentItem: Boolean = false,
    )

    private var live: Live? = null

    private fun deviceName(): String {
        val custom = StashApp.container.settings.value.deviceName
        if (custom.isNotBlank()) return custom
        return "Android · ${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}".take(60)
    }

    fun start(scene: Scene, positionSec: Double, source: String) {
        stop()
        live = Live(SceneSession(scene.id, scene.duration.takeIf { it > 0 }, System.currentTimeMillis(), positionSec), scene, source)
    }

    /** Called about once a second by the player. */
    fun tick(sceneId: String, positionSec: Double, playing: Boolean, rate: Float) {
        val l = live ?: return
        if (l.session.sceneId != sceneId) return
        val now = System.currentTimeMillis()
        l.session.tick(positionSec, playing, rate, now)
        val settings = StashApp.container.settings.value
        if (settings.trackActivity && !l.playAdded && l.session.counts()) {
            l.playAdded = true
            scope.launch { runCatching { repo.addPlay(sceneId) }.onFailure { Log.w(TAG, "addPlay", it) } }
        }
        if (now - l.lastActivity > 15_000) {
            l.lastActivity = now
            flushActivity(l, final = false)
        }
        if (now - l.lastStats > 10_000 && l.session.counts()) {
            l.lastStats = now
            flushStats(l)
        }
    }

    fun stop() {
        val l = live ?: return
        live = null
        flushActivity(l, final = true)
        if (l.session.counts()) flushStats(l)
    }

    private fun flushActivity(l: Live, final: Boolean) {
        if (!StashApp.container.settings.value.trackActivity) return
        val s = l.session
        val delta = s.secs - l.savedSecs
        if (delta < 1 && !final) return
        l.savedSecs = s.secs
        val dur = l.scene.duration
        // Near the end means "finished": clear the resume point like the web player does.
        val resume = if (dur > 0 && s.pos1 >= dur * 0.97) 0.0 else s.pos1
        scope.launch {
            withContext(NonCancellable) {
                runCatching { repo.saveActivity(s.sceneId, resume, delta.coerceAtLeast(0.0)) }.onFailure { Log.w(TAG, "saveActivity", it) }
            }
        }
    }

    private fun flushStats(l: Live) {
        val settings = StashApp.container.settings.value
        if (!settings.trackStats || stats.available != true) return
        val s = l.session
        val ev = PlayEvent(
            id = s.id, sceneId = s.sceneId, start = s.start, end = s.end, secs = s.secs, pos0 = s.pos0, pos1 = s.pos1,
            duration = s.duration, ranges = s.ranges(), completed = s.completed(), seeks = s.seeks, plays = 1 + s.loops,
            rate = s.rate, source = l.source, device = deviceName(),
        )
        val items = if (!l.sentItem) listOf(l.scene) else emptyList()
        l.sentItem = true
        scope.launch {
            withContext(NonCancellable) {
                runCatching { stats.record(listOf(ev), items) }.onFailure { Log.w(TAG, "stats record", it); l.sentItem = false }
            }
        }
    }

    companion object { private const val TAG = "PlaybackReporter" }
}
