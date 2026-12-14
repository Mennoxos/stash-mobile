package com.mennoxos.stash.shorts

import com.mennoxos.stash.data.Scene
import com.mennoxos.stash.player.StreamChoice
import com.mennoxos.stash.redgifs.RgGif

/** One page in the shorts feed. */
sealed interface ShortItem {
    /** Unique in a feed; also what a player is tagged with so it knows what it has loaded. */
    val key: String
    val poster: String?
    val portrait: Boolean
}

/** A Stash scene, and where to play it (markers start mid-scene and stop at [end]). */
data class StashShort(
    val scene: Scene,
    val start: Double = 0.0,
    val label: String? = null,
    val end: Double? = null,
    override val key: String = scene.id,
) : ShortItem {
    override val poster get() = scene.paths.screenshot
    override val portrait get() = scene.isPortrait
}

/** A RedGifs clip. */
data class RedGifsShort(val gif: RgGif) : ShortItem {
    override val key get() = "rg:" + gif.id
    override val poster get() = gif.poster
    override val portrait get() = gif.isPortrait

    /** HD first when asked for, SD as the fallback (or the other way round to save data). */
    fun streams(hd: Boolean): List<StreamChoice> = streamsFor(gif, hd)

    companion object {
        fun streamsFor(g: RgGif, hd: Boolean): List<StreamChoice> {
            val list = listOfNotNull(
                g.urls.hd?.let { StreamChoice(it, "HD", "video/mp4", true) },
                g.urls.sd?.let { StreamChoice(it, "SD", "video/mp4", true) },
            )
            return if (hd) list else list.reversed()
        }
    }
}

/** One page of a feed. */
data class ShortsPage(val items: List<ShortItem>, val hasMore: Boolean)

/** Somewhere shorts come from. [load] is called with page 1, 2, … until a page says there's no more. */
fun interface ShortsSource {
    suspend fun load(page: Int): ShortsPage
}
