package com.mennoxos.stash.player

import android.util.Log
import com.mennoxos.stash.StashApp
import com.mennoxos.stash.data.Scene
import com.mennoxos.stash.data.StashRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Sends what was watched back to the server:
 *  - Stash itself: resume point and play duration (sceneSaveActivity), and one play (sceneAddPlay)
 *    once the session counts, so Continue watching and play counts match the web UI.
 *  - The heat bar: watched ranges on the phone, and the session to the Stash Stats plugin when it
 *    is installed (same format and id as its web tracker), so the heat is shared everywhere.
 */
class PlaybackReporter(
    private val repo: StashRepository,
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
            flushHeat(l, final = false)
        }
    }

    fun stop() {
        val l = live ?: return
        live = null
        flushActivity(l, final = true)
        flushHeat(l, final = true)
    }

    /** Current position of the live session, for the heat bar's O bumps. */
    fun positionOf(sceneId: String): Double? = live?.session?.takeIf { it.sceneId == sceneId }?.pos1

    /**
     * Feeds the heat bar: the finished session's ranges are kept on the phone, and while it runs it
     * goes to the Stash Stats plugin (if installed and sharing is on), like the web tracker.
     */
    private fun flushHeat(l: Live, final: Boolean) {
        val s = l.session
        if (!s.counts()) return
        val heat = StashApp.container.heat
        val settings = StashApp.container.settings.value
        val withItem = !l.sentItem
        l.sentItem = true
        scope.launch {
            withContext(NonCancellable) {
                if (final) runCatching { heat.recordLocal(s.sceneId, s.duration, s.ranges()) }
                if (settings.shareHeat) runCatching { heat.sendSession(s, l.scene, l.source, withItem) }
                    .onFailure { Log.w(TAG, "stats record", it); if (withItem) l.sentItem = false }
            }
        }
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

    companion object { private const val TAG = "PlaybackReporter" }
}
