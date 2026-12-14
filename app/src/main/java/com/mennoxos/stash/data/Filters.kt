package com.mennoxos.stash.data

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/** Sort keys Stash understands, with labels for the sort sheet. */
data class SortOption(val key: String, val label: String)

object Sorts {
    val scenes = listOf(
        SortOption("date", "Date"),
        SortOption("created_at", "Added"),
        SortOption("updated_at", "Updated"),
        SortOption("title", "Title"),
        SortOption("rating", "Rating"),
        SortOption("duration", "Duration"),
        SortOption("play_count", "Play count"),
        SortOption("last_played_at", "Last played"),
        SortOption("o_counter", "O count"),
        SortOption("filesize", "File size"),
        SortOption("random", "Random"),
    )
    val performers = listOf(
        SortOption("name", "Name"),
        SortOption("scenes_count", "Scenes"),
        SortOption("rating", "Rating"),
        SortOption("created_at", "Added"),
        SortOption("last_played_at", "Last played"),
        SortOption("o_counter", "O count"),
        SortOption("birthdate", "Birthdate"),
        SortOption("random", "Random"),
    )
    val studios = listOf(
        SortOption("name", "Name"), SortOption("scenes_count", "Scenes"), SortOption("rating", "Rating"),
        SortOption("created_at", "Added"), SortOption("random", "Random"),
    )
    val tags = listOf(
        SortOption("name", "Name"), SortOption("scenes_count", "Scenes"), SortOption("performers_count", "Performers"),
        SortOption("created_at", "Added"), SortOption("random", "Random"),
    )
    val galleries = listOf(
        SortOption("date", "Date"), SortOption("created_at", "Added"), SortOption("title", "Title"),
        SortOption("images_count", "Images"), SortOption("rating", "Rating"), SortOption("random", "Random"),
    )
    val images = listOf(
        SortOption("path", "Path"),
        SortOption("created_at", "Added"), SortOption("date", "Date"), SortOption("title", "Title"),
        SortOption("rating", "Rating"), SortOption("o_counter", "O count"), SortOption("random", "Random"),
    )
    val groups = listOf(
        SortOption("name", "Name"), SortOption("date", "Date"), SortOption("scenes_count", "Scenes"),
        SortOption("rating", "Rating"), SortOption("random", "Random"),
    )
    val markers = listOf(
        SortOption("created_at", "Added"), SortOption("title", "Title"), SortOption("seconds", "Time"),
        SortOption("scenes_updated_at", "Scene updated"), SortOption("random", "Random"),
    )

    /** Stash keeps a random order stable per seed: "random_<seed>". */
    fun randomKey(seed: Long = System.currentTimeMillis() % 100_000_000) = "random_$seed"
}

/** What a list is scoped to: a performer's scenes, a tag's images, ... */
data class Scope(val kind: String = "", val id: String = "", val name: String = "") {
    val isSet get() = kind.isNotEmpty() && id.isNotEmpty()
}

/** The find filter plus the criteria the app offers in its filter sheet. */
data class ListQuery(
    val q: String = "",
    val sort: String = "date",
    val desc: Boolean = true,
    val scope: Scope = Scope(),
    val minRating: Int = 0,             // stars 0..5
    val organized: Boolean? = null,
    val favoritesOnly: Boolean = false, // performers / studios / tags: favourite; scenes: favourite performer
    val orientation: String = "",       // LANDSCAPE, PORTRAIT, SQUARE
    val maxMinutes: Int = 0,
    val minMinutes: Int = 0,
    val unwatched: Boolean = false,
    val inProgress: Boolean = false,
    val tagIds: List<String> = emptyList(),
    val performerIds: List<String> = emptyList(),
    val studioIds: List<String> = emptyList(),
    val resolution: String = "",        // e.g. FULL_HD
) {
    val activeFilterCount: Int
        get() = listOf(
            minRating > 0, organized != null, favoritesOnly, orientation.isNotEmpty(), maxMinutes > 0, minMinutes > 0,
            unwatched, inProgress, tagIds.isNotEmpty(), performerIds.isNotEmpty(), studioIds.isNotEmpty(), resolution.isNotEmpty(),
        ).count { it }

    fun findFilter(page: Int, perPage: Int): JsonObject = buildJsonObject {
        if (q.isNotBlank()) put("q", q.trim())
        put("page", page)
        put("per_page", perPage)
        put("sort", sort)
        put("direction", if (desc) "DESC" else "ASC")
    }

    private fun JsonObjectBuilder.multi(name: String, ids: List<String>, hierarchical: Boolean, modifier: String = "INCLUDES_ALL") {
        putJsonObject(name) {
            putJsonArray("value") { ids.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } }
            put("modifier", modifier)
            if (hierarchical) put("depth", 0)
        }
    }

    private fun JsonObjectBuilder.intCrit(name: String, value: Int, modifier: String, value2: Int? = null) {
        putJsonObject(name) {
            put("value", value)
            if (value2 != null) put("value2", value2)
            put("modifier", modifier)
        }
    }

    private fun JsonObjectBuilder.scopeCriteria(target: String) {
        if (!scope.isSet) return
        when (scope.kind) {
            "performer" -> multi("performers", listOf(scope.id), hierarchical = false)
            "studio" -> multi("studios", listOf(scope.id), hierarchical = true, modifier = "INCLUDES")
            "tag" -> multi("tags", listOf(scope.id), hierarchical = true, modifier = "INCLUDES")
            "group" -> if (target == "scene") multi("groups", listOf(scope.id), hierarchical = true, modifier = "INCLUDES")
            "gallery" -> multi("galleries", listOf(scope.id), hierarchical = false, modifier = "INCLUDES")
        }
    }

    fun sceneFilter(): JsonObject = buildJsonObject {
        scopeCriteria("scene")
        if (minRating > 0) intCrit("rating100", minRating * 20 - 1, "GREATER_THAN")
        organized?.let { put("organized", it) }
        if (favoritesOnly) put("performer_favorite", true)
        if (orientation.isNotEmpty()) putJsonObject("orientation") { putJsonArray("value") { add(kotlinx.serialization.json.JsonPrimitive(orientation)) } }
        when {
            maxMinutes > 0 && minMinutes > 0 -> intCrit("duration", minMinutes * 60, "BETWEEN", maxMinutes * 60)
            maxMinutes > 0 -> intCrit("duration", maxMinutes * 60 + 1, "LESS_THAN")
            minMinutes > 0 -> intCrit("duration", minMinutes * 60 - 1, "GREATER_THAN")
        }
        if (unwatched) intCrit("play_count", 0, "EQUALS")
        if (inProgress) intCrit("resume_time", 0, "GREATER_THAN")
        if (tagIds.isNotEmpty() && scope.kind != "tag") multi("tags", tagIds, hierarchical = true)
        if (performerIds.isNotEmpty() && scope.kind != "performer") multi("performers", performerIds, hierarchical = false)
        if (studioIds.isNotEmpty() && scope.kind != "studio") multi("studios", studioIds, hierarchical = true, modifier = "INCLUDES")
        // resolution holds the level just below the wanted one, so GREATER_THAN includes it
        if (resolution.isNotEmpty()) putJsonObject("resolution") { put("value", resolution); put("modifier", "GREATER_THAN") }
    }

    fun performerFilter(): JsonObject = buildJsonObject {
        if (scope.kind == "tag") multi("tags", listOf(scope.id), hierarchical = true, modifier = "INCLUDES")
        if (scope.kind == "studio") multi("studios", listOf(scope.id), hierarchical = true, modifier = "INCLUDES")
        if (minRating > 0) intCrit("rating100", minRating * 20 - 1, "GREATER_THAN")
        if (favoritesOnly) put("filter_favorites", true)
        if (tagIds.isNotEmpty()) multi("tags", tagIds, hierarchical = true)
    }

    fun studioFilter(): JsonObject = buildJsonObject {
        if (minRating > 0) intCrit("rating100", minRating * 20 - 1, "GREATER_THAN")
        if (favoritesOnly) put("favorite", true)
        if (scope.kind == "studio") multi("parents", listOf(scope.id), hierarchical = false, modifier = "INCLUDES")
    }

    fun tagFilter(): JsonObject = buildJsonObject {
        if (favoritesOnly) put("favorite", true)
        if (scope.kind == "tag") multi("parents", listOf(scope.id), hierarchical = true, modifier = "INCLUDES")
    }

    fun galleryFilter(): JsonObject = buildJsonObject {
        scopeCriteria("gallery")
        if (minRating > 0) intCrit("rating100", minRating * 20 - 1, "GREATER_THAN")
        organized?.let { put("organized", it) }
        if (tagIds.isNotEmpty()) multi("tags", tagIds, hierarchical = true)
    }

    fun imageFilter(): JsonObject = buildJsonObject {
        scopeCriteria("image")
        if (minRating > 0) intCrit("rating100", minRating * 20 - 1, "GREATER_THAN")
        organized?.let { put("organized", it) }
        if (tagIds.isNotEmpty() && scope.kind != "tag") multi("tags", tagIds, hierarchical = true)
    }

    fun groupFilter(): JsonObject = buildJsonObject {
        if (scope.kind == "studio") multi("studios", listOf(scope.id), hierarchical = true, modifier = "INCLUDES")
        if (scope.kind == "tag") multi("tags", listOf(scope.id), hierarchical = true, modifier = "INCLUDES")
        if (scope.kind == "performer") multi("performers", listOf(scope.id), hierarchical = false, modifier = "INCLUDES")
        if (minRating > 0) intCrit("rating100", minRating * 20 - 1, "GREATER_THAN")
    }

    fun markerFilter(): JsonObject = buildJsonObject {
        if (scope.kind == "tag") multi("tags", listOf(scope.id), hierarchical = true, modifier = "INCLUDES")
        if (scope.kind == "performer") multi("performers", listOf(scope.id), hierarchical = false, modifier = "INCLUDES")
        if (scope.kind == "scene") multi("scenes", listOf(scope.id), hierarchical = false, modifier = "INCLUDES")
        if (tagIds.isNotEmpty()) multi("tags", tagIds, hierarchical = true, modifier = "INCLUDES")
    }
}
