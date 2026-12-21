package com.mennoxos.stash.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "stash")

/** Connection to one Stash server. */
data class ServerConfig(val url: String, val apiKey: String) {
    val isSet get() = url.isNotBlank()
}

/** Look and behaviour, all local to this device. */
data class AppSettings(
    val palette: String = "",          // "" (midnight), oled, graphite, ocean, plum
    val accent: String = "",           // see Accents.names, or #hex
    val density: String = "",          // "", compact, roomy
    val reduceMotion: Boolean = false,
    val blurMedia: Boolean = false,
    val blurStrength: Int = 24,
    val showSceneDate: Boolean = false,
    val showCardDetails: Boolean = false,
    val gridColumns: Int = 0,           // 0 = automatic
    // player
    val autoplay: Boolean = true,
    val resumePlayback: Boolean = true,
    val preferDirect: Boolean = true,   // try the original file first, fall back to transcodes
    val seekSeconds: Int = 10,
    val trackActivity: Boolean = true,  // resume point and play count in Stash
    val heatBar: Boolean = true,        // "most watched" curve on the seek bar
    val shareHeat: Boolean = true,      // send phone sessions to the Stash Stats plugin (when installed)
    val autoNext: Boolean = true,       // play the next scene when one ends
    val gestures: Boolean = true,       // swipe for volume / brightness / seeking in the player
    val holdSpeed: Float = 2f,          // speed while holding the video
    val haptics: Boolean = true,
    // shorts
    val shortsSource: String = "short", // short, portrait, tag, all, markers, redgifs
    val shortsLastStash: String = "short", // the Stash feed to return to when leaving RedGifs
    val shortsMaxMinutes: Int = 3,
    val shortsTagIds: String = "",
    val shortsMuted: Boolean = false,
    val shortsSort: String = "random",
    val shortsLoop: Boolean = true,
    // RedGifs in shorts (shortsSource = "redgifs")
    val redgifsFeed: String = "trending", // trending, top7, top28, latest, following, saved, search, creator
    val redgifsQuery: String = "",
    val redgifsCreator: String = "",
    val redgifsFollowing: String = "",    // comma-separated creator names
    val redgifsSaved: String = "",        // comma-separated gif ids, newest first
    val redgifsHd: Boolean = false,       // stream HD in the feed (downloads are always HD)
    // home and privacy
    val homeSections: String = "",        // HomeSections order; a "-" prefix hides one
    val appLock: Boolean = false,         // ask for the screen lock when opening the app
    val hideInRecents: Boolean = false,   // blank the app in the recents screen, block screenshots
)

class Prefs(private val context: Context) {
    private object K {
        val url = stringPreferencesKey("server_url")
        val apiKey = stringPreferencesKey("api_key")
        val palette = stringPreferencesKey("palette")
        val accent = stringPreferencesKey("accent")
        val density = stringPreferencesKey("density")
        val reduceMotion = booleanPreferencesKey("reduce_motion")
        val blurMedia = booleanPreferencesKey("blur_media")
        val blurStrength = intPreferencesKey("blur_strength")
        val showSceneDate = booleanPreferencesKey("show_scene_date")
        val showCardDetails = booleanPreferencesKey("show_card_details")
        val gridColumns = intPreferencesKey("grid_columns")
        val autoplay = booleanPreferencesKey("autoplay")
        val resumePlayback = booleanPreferencesKey("resume_playback")
        val preferDirect = booleanPreferencesKey("prefer_direct")
        val seekSeconds = intPreferencesKey("seek_seconds")
        val trackActivity = booleanPreferencesKey("track_activity")
        val heatBar = booleanPreferencesKey("heat_bar")
        val shareHeat = booleanPreferencesKey("share_heat")
        val autoNext = booleanPreferencesKey("auto_next")
        val gestures = booleanPreferencesKey("gestures")
        val holdSpeed = floatPreferencesKey("hold_speed")
        val haptics = booleanPreferencesKey("haptics")
        val shortsSource = stringPreferencesKey("shorts_source")
        val shortsLastStash = stringPreferencesKey("shorts_last_stash")
        val shortsMaxMinutes = intPreferencesKey("shorts_max_minutes")
        val shortsTagIds = stringPreferencesKey("shorts_tag_ids")
        val shortsMuted = booleanPreferencesKey("shorts_muted")
        val shortsSort = stringPreferencesKey("shorts_sort")
        val shortsLoop = booleanPreferencesKey("shorts_loop")
        val recentSearches = stringPreferencesKey("recent_searches")
        val redgifsFeed = stringPreferencesKey("redgifs_feed")
        val redgifsQuery = stringPreferencesKey("redgifs_query")
        val redgifsCreator = stringPreferencesKey("redgifs_creator")
        val redgifsFollowing = stringPreferencesKey("redgifs_following")
        val redgifsSaved = stringPreferencesKey("redgifs_saved")
        val redgifsHd = booleanPreferencesKey("redgifs_hd")
        val homeSections = stringPreferencesKey("home_sections")
        val appLock = booleanPreferencesKey("app_lock")
        val hideInRecents = booleanPreferencesKey("hide_in_recents")
    }

    val server: Flow<ServerConfig> = context.dataStore.data.map {
        ServerConfig(it[K.url] ?: "", it[K.apiKey] ?: "")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { it.toSettings() }

    val recentSearches: Flow<List<String>> = context.dataStore.data.map { p ->
        (p[K.recentSearches] ?: "").split('\n').filter { it.isNotBlank() }
    }

    suspend fun currentServer() = server.first()
    suspend fun currentSettings() = settings.first()

    suspend fun saveServer(cfg: ServerConfig) {
        context.dataStore.edit {
            it[K.url] = cfg.url
            it[K.apiKey] = cfg.apiKey
        }
    }

    suspend fun logout() {
        context.dataStore.edit {
            it.remove(K.url)
            it.remove(K.apiKey)
        }
    }

    suspend fun addRecentSearch(q: String) {
        val t = q.trim()
        if (t.isEmpty()) return
        context.dataStore.edit { p ->
            val list = (p[K.recentSearches] ?: "").split('\n').filter { it.isNotBlank() && it != t }
            p[K.recentSearches] = (listOf(t) + list).take(12).joinToString("\n")
        }
    }

    suspend fun clearRecentSearches() {
        context.dataStore.edit { it.remove(K.recentSearches) }
    }

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        context.dataStore.edit { p ->
            val s = transform(p.toSettings())
            p[K.palette] = s.palette
            p[K.accent] = s.accent
            p[K.density] = s.density
            p[K.reduceMotion] = s.reduceMotion
            p[K.blurMedia] = s.blurMedia
            p[K.blurStrength] = s.blurStrength
            p[K.showSceneDate] = s.showSceneDate
            p[K.showCardDetails] = s.showCardDetails
            p[K.gridColumns] = s.gridColumns
            p[K.autoplay] = s.autoplay
            p[K.resumePlayback] = s.resumePlayback
            p[K.preferDirect] = s.preferDirect
            p[K.seekSeconds] = s.seekSeconds
            p[K.trackActivity] = s.trackActivity
            p[K.heatBar] = s.heatBar
            p[K.shareHeat] = s.shareHeat
            p[K.autoNext] = s.autoNext
            p[K.gestures] = s.gestures
            p[K.holdSpeed] = s.holdSpeed
            p[K.haptics] = s.haptics
            p[K.shortsSource] = s.shortsSource
            p[K.shortsLastStash] = s.shortsLastStash
            p[K.shortsMaxMinutes] = s.shortsMaxMinutes
            p[K.shortsTagIds] = s.shortsTagIds
            p[K.shortsMuted] = s.shortsMuted
            p[K.shortsSort] = s.shortsSort
            p[K.shortsLoop] = s.shortsLoop
            p[K.redgifsFeed] = s.redgifsFeed
            p[K.redgifsQuery] = s.redgifsQuery
            p[K.redgifsCreator] = s.redgifsCreator
            p[K.redgifsFollowing] = s.redgifsFollowing
            p[K.redgifsSaved] = s.redgifsSaved
            p[K.redgifsHd] = s.redgifsHd
            p[K.homeSections] = s.homeSections
            p[K.appLock] = s.appLock
            p[K.hideInRecents] = s.hideInRecents
        }
    }

    private fun Preferences.toSettings(): AppSettings {
        val d = AppSettings()
        return AppSettings(
            palette = this[K.palette] ?: d.palette,
            accent = this[K.accent] ?: d.accent,
            density = this[K.density] ?: d.density,
            reduceMotion = this[K.reduceMotion] ?: d.reduceMotion,
            blurMedia = this[K.blurMedia] ?: d.blurMedia,
            blurStrength = this[K.blurStrength] ?: d.blurStrength,
            showSceneDate = this[K.showSceneDate] ?: d.showSceneDate,
            showCardDetails = this[K.showCardDetails] ?: d.showCardDetails,
            gridColumns = this[K.gridColumns] ?: d.gridColumns,
            autoplay = this[K.autoplay] ?: d.autoplay,
            resumePlayback = this[K.resumePlayback] ?: d.resumePlayback,
            preferDirect = this[K.preferDirect] ?: d.preferDirect,
            seekSeconds = this[K.seekSeconds] ?: d.seekSeconds,
            trackActivity = this[K.trackActivity] ?: d.trackActivity,
            heatBar = this[K.heatBar] ?: d.heatBar,
            shareHeat = this[K.shareHeat] ?: d.shareHeat,
            autoNext = this[K.autoNext] ?: d.autoNext,
            gestures = this[K.gestures] ?: d.gestures,
            holdSpeed = this[K.holdSpeed] ?: d.holdSpeed,
            haptics = this[K.haptics] ?: d.haptics,
            shortsSource = this[K.shortsSource] ?: d.shortsSource,
            shortsLastStash = this[K.shortsLastStash] ?: d.shortsLastStash,
            shortsMaxMinutes = this[K.shortsMaxMinutes] ?: d.shortsMaxMinutes,
            shortsTagIds = this[K.shortsTagIds] ?: d.shortsTagIds,
            shortsMuted = this[K.shortsMuted] ?: d.shortsMuted,
            shortsSort = this[K.shortsSort] ?: d.shortsSort,
            shortsLoop = this[K.shortsLoop] ?: d.shortsLoop,
            redgifsFeed = this[K.redgifsFeed] ?: d.redgifsFeed,
            redgifsQuery = this[K.redgifsQuery] ?: d.redgifsQuery,
            redgifsCreator = this[K.redgifsCreator] ?: d.redgifsCreator,
            redgifsFollowing = this[K.redgifsFollowing] ?: d.redgifsFollowing,
            redgifsSaved = this[K.redgifsSaved] ?: d.redgifsSaved,
            redgifsHd = this[K.redgifsHd] ?: d.redgifsHd,
            homeSections = this[K.homeSections] ?: d.homeSections,
            appLock = this[K.appLock] ?: d.appLock,
            hideInRecents = this[K.hideInRecents] ?: d.hideInRecents,
        )
    }
}

/** Rows on Home, in the order you set; any not saved yet (new in an update) go at the end. */
object HomeSections {
    val all = listOf(
        "queue" to "Up next queue",
        "cont" to "Continue watching",
        "added" to "Recently added",
        "fav" to "Favourite performers",
        "unwatched" to "Not watched yet",
        "tags" to "Browse by tag",
        "top" to "Top rated",
        "played" to "Recently played",
        "random" to "Random picks",
    )
    fun label(key: String) = all.firstOrNull { it.first == key }?.second ?: key

    /** Every section in order, with whether it's shown. */
    fun parse(saved: String): List<Pair<String, Boolean>> {
        val known = all.map { it.first }.toSet()
        val listed = saved.split(',').filter { it.isNotBlank() }
            .map { if (it.startsWith("-")) it.drop(1) to false else it to true }
            .filter { it.first in known }.distinctBy { it.first }
        return listed + all.map { it.first }.filter { k -> listed.none { it.first == k } }.map { it to true }
    }

    fun format(list: List<Pair<String, Boolean>>) = list.joinToString(",") { (k, on) -> if (on) k else "-$k" }
}
