package com.mennoxos.stash.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * "Up next": scenes you lined up to watch, in order. Kept on this phone. The player plays the
 * first one when a scene ends (before the "more with" pick), and a scene leaves the queue once
 * you open it.
 */
class WatchQueue(context: Context) {
    private val prefs = context.getSharedPreferences("queue", Context.MODE_PRIVATE)
    private var key = KEY
    private val _ids = MutableStateFlow(read())

    /** Scene ids, first plays next. */
    val ids: StateFlow<List<String>> = _ids

    operator fun contains(id: String) = id in _ids.value

    fun add(id: String) = set(_ids.value.filter { it != id } + id)

    /** Puts [id] at the front, so it plays right after the current scene. */
    fun playNext(id: String) = set(listOf(id) + _ids.value.filter { it != id })

    fun remove(id: String) { if (id in _ids.value) set(_ids.value - id) }

    fun toggle(id: String): Boolean = if (id in this) { remove(id); false } else { add(id); true }

    fun move(id: String, by: Int) {
        val l = _ids.value.toMutableList()
        val i = l.indexOf(id).takeIf { it >= 0 } ?: return
        val j = (i + by).coerceIn(0, l.lastIndex)
        if (i == j) return
        l.removeAt(i); l.add(j, id)
        set(l)
    }

    fun clear() = set(emptyList())

    /** Each server keeps its own queue (scene ids mean nothing on another server). */
    fun useServer(url: String) {
        val k = KEY + ":" + url.trimEnd('/')
        if (k == key) return
        key = k
        _ids.value = read()
    }

    /** The scene to play after [current]: the first queued one that isn't it. */
    fun nextAfter(current: String): String? = _ids.value.firstOrNull { it != current }

    private fun set(l: List<String>) {
        _ids.value = l
        prefs.edit().putString(key, l.joinToString(",")).apply()
    }

    private fun read() = prefs.getString(key, "").orEmpty().split(',').filter { it.isNotBlank() }

    private companion object { const val KEY = "ids" }
}
