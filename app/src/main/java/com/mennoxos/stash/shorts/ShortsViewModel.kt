package com.mennoxos.stash.shorts

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mennoxos.stash.StashApp
import com.mennoxos.stash.data.AppSettings
import com.mennoxos.stash.data.Scene
import com.mennoxos.stash.data.Scope
import com.mennoxos.stash.data.Sorts
import com.mennoxos.stash.player.StashPlayer
import com.mennoxos.stash.redgifs.RgGif
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/**
 * Feeds the shorts pager from a [ShortsSource] and keeps three players warm around the current
 * page (previous, current, next) so swiping never waits on a load.
 */
class ShortsViewModel(app: Application) : AndroidViewModel(app) {
    private val c = StashApp.container
    val items = MutableStateFlow<List<ShortItem>>(emptyList())
    val loading = MutableStateFlow(false)
    val error = MutableStateFlow<String?>(null)
    val players = List(3) { StashPlayer(app, source = "shorts").apply { reportPlayback = false } }
    private var source: ShortsSource? = null
    private var page = 0
    private var hasMore = true
    private var seed = Sorts.randomKey()
    private var configKey = ""
    private var scope = Scope()
    private var settings = AppSettings()
    private var current = -1
    private var loadJob: Job? = null

    /** What makes the feed start over when it changes. Saving a clip or following someone doesn't. */
    private fun keyOf(scope: Scope, s: AppSettings): String {
        val parts = mutableListOf<Any>(scope, s.shortsSource)
        if (s.shortsSource == REDGIFS && !scope.isSet) {
            parts.addAll(listOf(s.redgifsFeed, s.redgifsQuery, s.redgifsCreator))
            if (s.redgifsFeed == "following") parts.add(s.redgifsFollowing)
        } else {
            parts.addAll(listOf(s.shortsMaxMinutes, s.shortsTagIds, s.shortsSort))
        }
        return parts.joinToString("|")
    }

    fun configure(scope: Scope, s: AppSettings) {
        val key = keyOf(scope, s)
        if (key == configKey) { settings = s; return }
        configKey = key
        this.scope = scope
        settings = s
        page = 0; hasMore = true; seed = Sorts.randomKey()
        current = -1
        players.forEach { it.pause(); it.tag = null }
        c.reporter.stop()
        loadJob?.cancel()
        loading.value = false
        items.value = emptyList()
        source = ShortsSources.from(scope, s, seed, c.repo, c.redgifs)
        loadMore()
    }

    fun reshuffle() { configKey = ""; configure(scope, settings) }

    fun loadMore() {
        val src = source ?: return
        if (loading.value || !hasMore) return
        loading.value = true
        error.value = null
        loadJob = viewModelScope.launch {
            try {
                val next = page + 1
                val fresh = src.load(next)
                if (src !== source) return@launch
                page = next
                val seen = items.value.map { it.key }.toHashSet()
                val added = fresh.items.filter { it.key !in seen }
                items.value = items.value + added
                hasMore = fresh.hasMore && fresh.items.isNotEmpty()
                if (current >= 0) prepareAround(current)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                error.value = e.message ?: "Couldn't load"
            } finally {
                if (src === source) loading.value = false
            }
        }
    }

    fun playerFor(index: Int) = players[index % players.size]

    /** Called when the pager settles on [index]: play it, preload neighbours, pause the rest. */
    fun onPage(index: Int) {
        val list = items.value
        if (index !in list.indices) return
        if (index != current) {
            c.reporter.stop()
            players.forEach { it.reportPlayback = false }
        }
        current = index
        prepareAround(index)
        players.forEachIndexed { i, p -> if (i != index % players.size) p.pause() }
        val active = playerFor(index)
        val item = list[index]
        active.setMuted(settings.shortsMuted)
        active.setLooping(settings.shortsLoop && (item !is StashShort || item.end == null))
        if (item is StashShort && !active.reportPlayback) {
            active.reportPlayback = true
            c.reporter.start(item.scene, active.exo.currentPosition / 1000.0, "shorts")
        }
        active.exo.play()
        if (index >= list.size - 4) loadMore()
    }

    private fun prepareAround(index: Int) {
        val list = items.value
        for (i in (index - 1)..(index + 1)) {
            if (i !in list.indices) continue
            val p = playerFor(i)
            val item = list[i]
            if (p.tag == item.key) continue
            p.tag = item.key
            when (item) {
                is StashShort -> p.load(item.scene, item.start, play = false, preferDirect = settings.preferDirect)
                is RedGifsShort -> {
                    val hd = settings.redgifsHd
                    val id = item.gif.id
                    p.loadClip(item.key, item.streams(hd), item.gif.duration, play = false) {
                        c.redgifs.gif(id)?.let { g -> updateGif(g); RedGifsShort.streamsFor(g, hd) }.orEmpty()
                    }
                }
            }
            p.setMuted(settings.shortsMuted)
        }
    }

    fun setMuted(m: Boolean) = players.forEach { it.setMuted(m) }

    fun pauseAll() = players.forEach { it.pause() }

    fun update(scene: Scene) {
        items.value = items.value.map { if (it is StashShort && it.scene.id == scene.id) it.copy(scene = scene) else it }
    }

    private fun updateGif(g: RgGif) {
        items.value = items.value.map { if (it is RedGifsShort && it.gif.id == g.id) RedGifsShort(g) else it }
    }

    override fun onCleared() {
        c.reporter.stop()
        players.forEach { it.reportPlayback = false; it.release() }
    }
}
