package com.mennoxos.stash.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

private object Q {
    const val SCENE_CARD = """
        fragment SceneCard on Scene {
          id title date rating100 o_counter organized resume_time play_count play_duration last_played_at created_at
          files { duration width height video_codec size }
          paths { screenshot preview stream webp vtt sprite }
          studio { id name image_path }
          performers { id name image_path }
          tags { id name }
        }"""

    const val SCENE_FULL = """
        fragment SceneFull on Scene {
          id title code details director urls date rating100 o_counter organized resume_time play_count play_duration last_played_at created_at
          files { path basename duration width height video_codec audio_codec frame_rate bit_rate size format }
          paths { screenshot preview stream webp vtt sprite caption }
          studio { id name image_path }
          performers { id name image_path }
          tags { id name }
          scene_markers { id title seconds end_seconds screenshot preview stream primary_tag { id name } tags { id name } }
          galleries { id title image_count paths { cover } }
          groups { group { id name image_path: front_image_path } scene_index }
          sceneStreams { url mime_type label }
        }"""

    const val PERFORMER_CARD = """
        fragment PerformerCard on Performer {
          id name disambiguation gender birthdate country favorite rating100 image_path scene_count image_count gallery_count o_counter
        }"""

    const val PERFORMER_FULL = """
        fragment PerformerFull on Performer {
          id name disambiguation gender birthdate death_date country ethnicity eye_color hair_color height_cm weight measurements
          fake_tits tattoos piercings career_length alias_list urls details favorite rating100 image_path
          scene_count image_count gallery_count group_count o_counter tags { id name }
        }"""

    const val STUDIO = """
        fragment StudioCard on Studio {
          id name details image_path rating100 favorite scene_count image_count gallery_count performer_count
          parent_studio { id name image_path } child_studios { id name image_path } urls tags { id name }
        }"""

    const val TAG = """
        fragment TagCard on Tag {
          id name description aliases image_path favorite scene_count scene_marker_count image_count gallery_count performer_count
          parents { id name } children { id name }
        }"""

    const val GALLERY = """
        fragment GalleryCard on Gallery {
          id title date details rating100 image_count paths { cover preview }
          studio { id name image_path } performers { id name image_path } tags { id name }
          folder { path } files { path }
        }"""

    const val IMAGE = """
        fragment ImageCard on Image {
          id title date rating100 o_counter paths { thumbnail preview image }
          visual_files { ... on ImageFile { width height path } ... on VideoFile { width height path duration } }
          performers { id name image_path } studio { id name image_path } tags { id name }
          galleries { id title image_count paths { cover } }
        }"""

    const val GROUP = """
        fragment GroupCard on Group {
          id name date duration director synopsis rating100 front_image_path back_image_path scene_count
          studio { id name image_path } tags { id name }
        }"""

    const val MARKER = """
        fragment MarkerCard on SceneMarker {
          id title seconds end_seconds screenshot preview stream primary_tag { id name } tags { id name }
          scene { id title files { duration width height } paths { screenshot stream } performers { id name image_path } studio { id name image_path } }
        }"""
}

@Serializable private data class ScenesResult(val count: Int = 0, val scenes: List<Scene> = emptyList())
@Serializable private data class PerformersResult(val count: Int = 0, val performers: List<Performer> = emptyList())
@Serializable private data class StudiosResult(val count: Int = 0, val studios: List<Studio> = emptyList())
@Serializable private data class TagsResult(val count: Int = 0, val tags: List<Tag> = emptyList())
@Serializable private data class GalleriesResult(val count: Int = 0, val galleries: List<Gallery> = emptyList())
@Serializable private data class ImagesResult(val count: Int = 0, val images: List<Image> = emptyList())
@Serializable private data class GroupsResult(val count: Int = 0, val groups: List<Group> = emptyList())
@Serializable private data class MarkersResult(val count: Int = 0, val scene_markers: List<Marker> = emptyList())

class StashRepository(val client: StashClient) {

    private fun vars(vararg pairs: Pair<String, JsonElement>) = JsonObject(pairs.toMap())
    private inline fun <reified T> JsonObject.field(name: String): T = StashJson.decodeFromJsonElement(this[name] ?: JsonNull)

    suspend fun version(): String {
        val d = client.query("query { version { version } }")
        return d["version"]?.jsonObject?.get("version")?.let { (it as? JsonPrimitive)?.content } ?: "?"
    }

    suspend fun stats(): LibraryStats = client.query(
        "query { stats { scene_count scenes_size scenes_duration image_count images_size gallery_count performer_count studio_count group_count tag_count total_o_count total_play_duration total_play_count scenes_played } }",
    ).field("stats")

    suspend fun plugins(): List<PluginInfo> = try {
        client.query("query { plugins { id name enabled version } }").field<List<PluginInfo>?>("plugins") ?: emptyList()
    } catch (e: Exception) {
        emptyList()
    }

    /** configuration.plugins[id]: the saved settings of one server plugin (Matte, Social, Stats). */
    suspend fun pluginConfig(id: String): JsonObject? {
        val d = client.query("query { configuration { plugins } }")
        val plugins = d["configuration"]?.jsonObject?.get("plugins") as? JsonObject ?: return null
        return plugins[id] as? JsonObject
    }

    suspend fun configurePlugin(id: String, input: JsonObject) {
        client.query(
            "mutation(\$id: ID!, \$input: Map!) { configurePlugin(plugin_id: \$id, input: \$input) }",
            vars("id" to JsonPrimitive(id), "input" to input),
        )
    }

    suspend fun runPluginOperation(id: String, args: JsonObject): JsonElement? {
        val d = client.query(
            "mutation(\$id: ID!, \$a: Map) { runPluginOperation(plugin_id: \$id, args: \$a) }",
            vars("id" to JsonPrimitive(id), "a" to args),
        )
        return d["runPluginOperation"]
    }

    // ---------------------------------------------------------------- scenes

    suspend fun findScenes(query: ListQuery, page: Int, perPage: Int = 40): Page<Scene> {
        val r: ScenesResult = client.query(
            Q.SCENE_CARD + "\nquery(\$f: FindFilterType, \$sf: SceneFilterType) { findScenes(filter: \$f, scene_filter: \$sf) { count scenes { ...SceneCard } } }",
            vars("f" to query.findFilter(page, perPage), "sf" to query.sceneFilter()),
        ).field("findScenes")
        return Page(r.scenes, r.count)
    }

    suspend fun scenesByIds(ids: List<String>): List<Scene> {
        if (ids.isEmpty()) return emptyList()
        val r: ScenesResult = client.query(
            Q.SCENE_CARD + "\nquery(\$ids: [ID!]) { findScenes(ids: \$ids, filter: { per_page: -1 }) { count scenes { ...SceneCard } } }",
            vars("ids" to JsonArray(ids.map { JsonPrimitive(it) })),
        ).field("findScenes")
        val byId = r.scenes.associateBy { it.id }
        return ids.mapNotNull { byId[it] }
    }

    suspend fun scene(id: String): Scene? = client.query(
        Q.SCENE_FULL + "\nquery(\$id: ID!) { findScene(id: \$id) { ...SceneFull } }",
        vars("id" to JsonPrimitive(id)),
    ).field("findScene")

    suspend fun sceneStreams(id: String): List<StreamEndpoint> = client.query(
        "query(\$id: ID) { sceneStreams(id: \$id) { url mime_type label } }",
        vars("id" to JsonPrimitive(id)),
    ).field("sceneStreams")

    suspend fun saveActivity(id: String, resumeTime: Double?, playDuration: Double?) {
        client.query(
            "mutation(\$id: ID!, \$r: Float, \$d: Float) { sceneSaveActivity(id: \$id, resume_time: \$r, playDuration: \$d) }",
            buildJsonObject {
                put("id", id)
                if (resumeTime != null) put("r", resumeTime)
                if (playDuration != null) put("d", playDuration)
            },
        )
    }

    /** Drops a scene from Continue watching (its resume point goes back to the start). */
    suspend fun clearResume(id: String) = saveActivity(id, 0.0, null)

    suspend fun addPlay(id: String) {
        client.query("mutation(\$id: ID!) { sceneAddPlay(id: \$id) { count } }", vars("id" to JsonPrimitive(id)))
    }

    suspend fun addO(id: String): Int {
        val d = client.query("mutation(\$id: ID!) { sceneAddO(id: \$id) { count } }", vars("id" to JsonPrimitive(id)))
        return (d["sceneAddO"]?.jsonObject?.get("count") as? JsonPrimitive)?.content?.toIntOrNull() ?: 0
    }

    suspend fun removeO(id: String): Int {
        val d = client.query("mutation(\$id: ID!) { sceneDeleteO(id: \$id) { count } }", vars("id" to JsonPrimitive(id)))
        return (d["sceneDeleteO"]?.jsonObject?.get("count") as? JsonPrimitive)?.content?.toIntOrNull() ?: 0
    }

    suspend fun rateScene(id: String, rating100: Int?) = update("sceneUpdate", "SceneUpdateInput", id) { putNullable("rating100", rating100) }
    suspend fun setOrganized(id: String, organized: Boolean) = update("sceneUpdate", "SceneUpdateInput", id) { put("organized", organized) }
    suspend fun ratePerformer(id: String, rating100: Int?) = update("performerUpdate", "PerformerUpdateInput", id) { putNullable("rating100", rating100) }
    suspend fun favoritePerformer(id: String, fav: Boolean) = update("performerUpdate", "PerformerUpdateInput", id) { put("favorite", fav) }
    suspend fun favoriteStudio(id: String, fav: Boolean) = update("studioUpdate", "StudioUpdateInput", id) { put("favorite", fav) }
    suspend fun favoriteTag(id: String, fav: Boolean) = update("tagUpdate", "TagUpdateInput", id) { put("favorite", fav) }
    suspend fun rateImage(id: String, rating100: Int?) = update("imageUpdate", "ImageUpdateInput", id) { putNullable("rating100", rating100) }
    suspend fun rateGallery(id: String, rating100: Int?) = update("galleryUpdate", "GalleryUpdateInput", id) { putNullable("rating100", rating100) }

    suspend fun imageAddO(id: String) {
        client.query("mutation(\$id: ID!) { imageIncrementO(id: \$id) }", vars("id" to JsonPrimitive(id)))
    }

    suspend fun createMarker(sceneId: String, seconds: Double, title: String, primaryTagId: String) {
        client.query(
            "mutation(\$i: SceneMarkerCreateInput!) { sceneMarkerCreate(input: \$i) { id } }",
            vars("i" to buildJsonObject {
                put("scene_id", sceneId); put("seconds", seconds); put("title", title); put("primary_tag_id", primaryTagId)
            }),
        )
    }

    private fun kotlinx.serialization.json.JsonObjectBuilder.putNullable(key: String, v: Int?) {
        if (v == null) put(key, JsonNull) else put(key, v)
    }

    private suspend fun update(
        mutation: String,
        inputType: String,
        id: String,
        fields: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit,
    ) {
        client.query(
            "mutation(\$i: $inputType!) { $mutation(input: \$i) { id } }",
            vars("i" to buildJsonObject { put("id", id); fields() }),
        )
    }

    // ---------------------------------------------------------------- performers, studios, tags, groups

    suspend fun findPerformers(query: ListQuery, page: Int, perPage: Int = 40): Page<Performer> {
        val r: PerformersResult = client.query(
            Q.PERFORMER_CARD + "\nquery(\$f: FindFilterType, \$pf: PerformerFilterType) { findPerformers(filter: \$f, performer_filter: \$pf) { count performers { ...PerformerCard } } }",
            vars("f" to query.findFilter(page, perPage), "pf" to query.performerFilter()),
        ).field("findPerformers")
        return Page(r.performers, r.count)
    }

    suspend fun performer(id: String): Performer? = client.query(
        Q.PERFORMER_FULL + "\nquery(\$id: ID!) { findPerformer(id: \$id) { ...PerformerFull } }",
        vars("id" to JsonPrimitive(id)),
    ).field("findPerformer")

    suspend fun findStudios(query: ListQuery, page: Int, perPage: Int = 40): Page<Studio> {
        val r: StudiosResult = client.query(
            Q.STUDIO + "\nquery(\$f: FindFilterType, \$sf: StudioFilterType) { findStudios(filter: \$f, studio_filter: \$sf) { count studios { ...StudioCard } } }",
            vars("f" to query.findFilter(page, perPage), "sf" to query.studioFilter()),
        ).field("findStudios")
        return Page(r.studios, r.count)
    }

    suspend fun studio(id: String): Studio? = client.query(
        Q.STUDIO + "\nquery(\$id: ID!) { findStudio(id: \$id) { ...StudioCard } }",
        vars("id" to JsonPrimitive(id)),
    ).field("findStudio")

    suspend fun findTags(query: ListQuery, page: Int, perPage: Int = 60): Page<Tag> {
        val r: TagsResult = client.query(
            Q.TAG + "\nquery(\$f: FindFilterType, \$tf: TagFilterType) { findTags(filter: \$f, tag_filter: \$tf) { count tags { ...TagCard } } }",
            vars("f" to query.findFilter(page, perPage), "tf" to query.tagFilter()),
        ).field("findTags")
        return Page(r.tags, r.count)
    }

    suspend fun tag(id: String): Tag? = client.query(
        Q.TAG + "\nquery(\$id: ID!) { findTag(id: \$id) { ...TagCard } }",
        vars("id" to JsonPrimitive(id)),
    ).field("findTag")

    suspend fun findGroups(query: ListQuery, page: Int, perPage: Int = 40): Page<Group> {
        val r: GroupsResult = client.query(
            Q.GROUP + "\nquery(\$f: FindFilterType, \$gf: GroupFilterType) { findGroups(filter: \$f, group_filter: \$gf) { count groups { ...GroupCard } } }",
            vars("f" to query.findFilter(page, perPage), "gf" to query.groupFilter()),
        ).field("findGroups")
        return Page(r.groups, r.count)
    }

    suspend fun group(id: String): Group? = client.query(
        Q.GROUP + "\nquery(\$id: ID!) { findGroup(id: \$id) { ...GroupCard } }",
        vars("id" to JsonPrimitive(id)),
    ).field("findGroup")

    // ---------------------------------------------------------------- galleries, images, markers

    suspend fun findGalleries(query: ListQuery, page: Int, perPage: Int = 40): Page<Gallery> {
        val r: GalleriesResult = client.query(
            Q.GALLERY + "\nquery(\$f: FindFilterType, \$gf: GalleryFilterType) { findGalleries(filter: \$f, gallery_filter: \$gf) { count galleries { ...GalleryCard } } }",
            vars("f" to query.findFilter(page, perPage), "gf" to query.galleryFilter()),
        ).field("findGalleries")
        return Page(r.galleries, r.count)
    }

    suspend fun gallery(id: String): Gallery? = client.query(
        Q.GALLERY + "\nquery(\$id: ID!) { findGallery(id: \$id) { ...GalleryCard } }",
        vars("id" to JsonPrimitive(id)),
    ).field("findGallery")

    suspend fun findImages(query: ListQuery, page: Int, perPage: Int = 60): Page<Image> {
        val r: ImagesResult = client.query(
            Q.IMAGE + "\nquery(\$f: FindFilterType, \$imf: ImageFilterType) { findImages(filter: \$f, image_filter: \$imf) { count images { ...ImageCard } } }",
            vars("f" to query.findFilter(page, perPage), "imf" to query.imageFilter()),
        ).field("findImages")
        return Page(r.images, r.count)
    }

    suspend fun findMarkers(query: ListQuery, page: Int, perPage: Int = 40): Page<Marker> {
        val r: MarkersResult = client.query(
            Q.MARKER + "\nquery(\$f: FindFilterType, \$mf: SceneMarkerFilterType) { findSceneMarkers(filter: \$f, scene_marker_filter: \$mf) { count scene_markers { ...MarkerCard } } }",
            vars("f" to query.findFilter(page, perPage), "mf" to query.markerFilter()),
        ).field("findSceneMarkers")
        return Page(r.scene_markers, r.count)
    }

    // ---------------------------------------------------------------- search everything

    data class SearchResults(
        val scenes: List<Scene> = emptyList(),
        val performers: List<Performer> = emptyList(),
        val studios: List<Studio> = emptyList(),
        val tags: List<Tag> = emptyList(),
        val galleries: List<Gallery> = emptyList(),
        val groups: List<Group> = emptyList(),
    ) {
        val isEmpty get() = scenes.isEmpty() && performers.isEmpty() && studios.isEmpty() && tags.isEmpty() && galleries.isEmpty() && groups.isEmpty()
    }

    suspend fun searchAll(q: String): SearchResults {
        val f = buildJsonObject { put("q", q); put("per_page", 12); put("sort", "random_1"); }
        val fs = buildJsonObject { put("q", q); put("per_page", 20) }
        val d = client.query(
            Q.SCENE_CARD + Q.PERFORMER_CARD + Q.STUDIO + Q.TAG + Q.GALLERY + Q.GROUP + """
            query(${'$'}f: FindFilterType, ${'$'}fs: FindFilterType) {
              findScenes(filter: ${'$'}fs) { scenes { ...SceneCard } }
              findPerformers(filter: ${'$'}f) { performers { ...PerformerCard } }
              findStudios(filter: ${'$'}f) { studios { ...StudioCard } }
              findTags(filter: ${'$'}f) { tags { ...TagCard } }
              findGalleries(filter: ${'$'}f) { galleries { ...GalleryCard } }
              findGroups(filter: ${'$'}f) { groups { ...GroupCard } }
            }""",
            vars("f" to f.withoutSort(), "fs" to fs),
        )
        return SearchResults(
            scenes = d.field<ScenesResult>("findScenes").scenes,
            performers = d.field<PerformersResult>("findPerformers").performers,
            studios = d.field<StudiosResult>("findStudios").studios,
            tags = d.field<TagsResult>("findTags").tags,
            galleries = d.field<GalleriesResult>("findGalleries").galleries,
            groups = d.field<GroupsResult>("findGroups").groups,
        )
    }

    private fun JsonObject.withoutSort() = JsonObject(this - "sort")

    /** One random item, for "Surprise me". */
    suspend fun randomScene(): Scene? = findScenes(ListQuery(sort = Sorts.randomKey()), 1, 1).items.firstOrNull()

    suspend fun tagsByName(q: String, limit: Int = 30): List<Tag> =
        findTags(ListQuery(q = q, sort = if (q.isBlank()) "scenes_count" else "name", desc = q.isBlank()), 1, limit).items

    suspend fun performersByName(q: String, limit: Int = 30): List<Performer> =
        findPerformers(ListQuery(q = q, sort = if (q.isBlank()) "scenes_count" else "name", desc = q.isBlank()), 1, limit).items

    suspend fun studiosByName(q: String, limit: Int = 30): List<Studio> =
        findStudios(ListQuery(q = q, sort = if (q.isBlank()) "scenes_count" else "name", desc = q.isBlank()), 1, limit).items
}
