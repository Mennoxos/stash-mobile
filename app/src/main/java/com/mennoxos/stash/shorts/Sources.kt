package com.mennoxos.stash.shorts

import com.mennoxos.stash.data.AppSettings
import com.mennoxos.stash.data.ListQuery
import com.mennoxos.stash.data.Scope
import com.mennoxos.stash.data.StashRepository
import com.mennoxos.stash.redgifs.RedGifsClient
import com.mennoxos.stash.redgifs.RgOrder
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/** The feeds the shorts tab can show, as (setting value, label). */
val STASH_FEEDS = listOf(
    "short" to "Short clips", "portrait" to "Vertical", "all" to "Everything", "markers" to "Markers",
    "unwatched" to "Not seen", "favorites" to "Favourites", "tag" to "Tags",
)
const val REDGIFS = "redgifs"

/** RedGifs feeds, as (setting value, label). "search" and "creator" use the saved query / creator. */
val REDGIFS_FEEDS = listOf(
    "trending" to "Trending", "top7" to "Top week", "top28" to "Top month", "latest" to "New",
    "following" to "Following", "saved" to "Saved",
)

fun csv(s: String) = s.split(',').map { it.trim() }.filter { it.isNotEmpty() }

object ShortsSources {
    /** Builds the source for the current scope and settings. [seed] is the random sort key for shuffles. */
    fun from(scope: Scope, s: AppSettings, seed: String, repo: StashRepository, redgifs: RedGifsClient): ShortsSource {
        if (!scope.isSet && s.shortsSource == REDGIFS) return redGifs(s, redgifs)
        if (!scope.isSet && s.shortsSource == "markers") return markers(repo, seed)
        return scenes(repo, stashQuery(scope, s, seed))
    }

    fun stashQuery(scope: Scope, s: AppSettings, seed: String): ListQuery {
        val sort = if (s.shortsSort == "random") seed else s.shortsSort
        val base = ListQuery(scope = scope, sort = sort, desc = true)
        if (scope.isSet) return base
        return when (s.shortsSource) {
            "short" -> base.copy(maxMinutes = s.shortsMaxMinutes.coerceAtLeast(1))
            "portrait" -> base.copy(orientation = "PORTRAIT")
            "unwatched" -> base.copy(unwatched = true)
            "favorites" -> base.copy(favoritesOnly = true)
            "tag" -> base.copy(tagIds = csv(s.shortsTagIds))
            else -> base
        }
    }

    fun scenes(repo: StashRepository, query: ListQuery, perPage: Int = 20) = ShortsSource { page ->
        val p = repo.findScenes(query, page, perPage)
        ShortsPage(p.items.map { StashShort(it) }, hasMore = page * perPage < p.count)
    }

    fun markers(repo: StashRepository, seed: String, perPage: Int = 20) = ShortsSource { page ->
        val p = repo.findMarkers(ListQuery(sort = seed), page, perPage)
        val scenes = repo.scenesByIds(p.items.mapNotNull { it.scene?.id }.distinct()).associateBy { it.id }
        val items = p.items.mapNotNull { m ->
            val s = scenes[m.scene?.id] ?: return@mapNotNull null
            StashShort(s, m.seconds, m.title.ifBlank { m.primary_tag?.name }, m.end_seconds ?: (m.seconds + 30), key = "m" + m.id)
        }
        ShortsPage(items, hasMore = page * perPage < p.count)
    }

    fun redGifs(s: AppSettings, client: RedGifsClient): ShortsSource = when (s.redgifsFeed) {
        "following" -> following(client, csv(s.redgifsFollowing))
        "saved" -> saved(client, csv(s.redgifsSaved))
        "creator" -> if (s.redgifsCreator.isBlank()) search(client, null, RgOrder.TRENDING) else creator(client, s.redgifsCreator)
        "search" -> search(client, s.redgifsQuery, RgOrder.TRENDING)
        else -> search(client, null, RgOrder.entries.firstOrNull { it.api == s.redgifsFeed } ?: RgOrder.TRENDING)
    }

    fun search(client: RedGifsClient, text: String?, order: RgOrder) = ShortsSource { page ->
        val p = client.search(text, order, page)
        ShortsPage(p.gifs.map { RedGifsShort(it) }, p.hasMore && p.gifs.isNotEmpty())
    }

    fun creator(client: RedGifsClient, user: String) = ShortsSource { page ->
        val p = client.creator(user, page)
        ShortsPage(p.gifs.map { RedGifsShort(it) }, p.hasMore && p.gifs.isNotEmpty())
    }

    /** Newest clips from every followed creator, merged by date. A creator that fails is skipped. */
    fun following(client: RedGifsClient, users: List<String>, perCreator: Int = 12) = ShortsSource { page ->
        if (users.isEmpty()) return@ShortsSource ShortsPage(emptyList(), false)
        val results = coroutineScope {
            users.map { u -> async { runCatching { client.creator(u, page, perCreator) } } }.map { it.await() }
        }
        val ok = results.mapNotNull { it.getOrNull() }
        if (ok.isEmpty()) throw results.first().exceptionOrNull()!!
        val gifs = ok.flatMap { it.gifs }.distinctBy { it.id }.sortedByDescending { it.createDate }
        ShortsPage(gifs.map { RedGifsShort(it) }, hasMore = ok.any { it.hasMore })
    }

    /** Clips saved on this phone, newest saved first. */
    fun saved(client: RedGifsClient, ids: List<String>, perPage: Int = 40) = ShortsSource { page ->
        val slice = ids.drop((page - 1) * perPage).take(perPage)
        ShortsPage(client.gifs(slice).map { RedGifsShort(it) }, hasMore = page * perPage < ids.size)
    }
}
