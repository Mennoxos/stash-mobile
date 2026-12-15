package com.mennoxos.stash.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/** A performer, tag, studio or gallery as the editor knows it: enough to show a chip and match names. */
@Serializable
data class NameEntry(
    val id: String,
    val name: String,
    val aliases: List<String> = emptyList(),
    val image: String? = null,
    val count: Int = 0,
    val path: String? = null,
)

/** A scene as the organizer needs it: file path for suggestions, preview for the card. */
@Serializable
data class OrgScene(
    val id: String,
    val title: String? = null,
    val date: String? = null,
    val organized: Boolean = false,
    val files: List<VideoFile> = emptyList(),
    val paths: ScenePaths = ScenePaths(),
    val studio: Ref? = null,
    val performers: List<Ref> = emptyList(),
    val tags: List<TagRef> = emptyList(),
    val galleries: List<GalleryMini> = emptyList(),
) {
    val file get() = files.firstOrNull()
    val path get() = file?.path.orEmpty()
    val duration get() = file?.duration ?: 0.0
    val displayTitle: String
        get() = title?.takeIf { it.isNotBlank() } ?: file?.basename ?: path.substringAfterLast('/').ifEmpty { "Scene $id" }
}

@Serializable
private data class OrgImage(
    val id: String,
    val title: String? = null,
    val organized: Boolean = false,
    val paths: ImagePaths = ImagePaths(),
    val visual_files: List<VisualFile> = emptyList(),
    val performers: List<Ref> = emptyList(),
    val studio: Ref? = null,
    val tags: List<TagRef> = emptyList(),
    val galleries: List<GalleryMini> = emptyList(),
)

/** One image in the organizer, with its file path (images are organized in folder batches). */
data class OrgImageItem(
    val id: String,
    val thumb: String?,
    val path: String,
    val aspect: Float,
    val performers: List<Ref>,
    val studio: Ref?,
    val tags: List<Ref>,
    val galleries: List<Ref>,
)

enum class BulkMode { ADD, REMOVE, SET }

/**
 * Writes for the editor and the organizer: edit a scene's people, tags and studio; bulk-edit images;
 * create performers, tags, studios and galleries; and the name lists suggestions are matched against.
 */
class EditRepository(private val client: StashClient) {

    private fun vars(vararg pairs: Pair<String, JsonElement>) = JsonObject(pairs.toMap())
    private inline fun <reified T> JsonObject.field(name: String): T = StashJson.decodeFromJsonElement(this[name] ?: JsonNull)
    private fun ids(list: Collection<String>) = JsonArray(list.map { JsonPrimitive(it) })

    // ------------------------------------------------------------ queues

    private val orgScene = """
        fragment OrgScene on Scene {
          id title date organized
          files { path basename duration width height }
          paths { screenshot preview }
          studio { id name image_path }
          performers { id name image_path }
          tags { id name }
          galleries { id title image_count paths { cover } }
        }"""

    private val orgImage = """
        fragment OrgImage on Image {
          id title organized paths { thumbnail }
          visual_files { ... on ImageFile { width height path } ... on VideoFile { width height path duration } }
          performers { id name image_path } studio { id name image_path } tags { id name }
          galleries { id title image_count paths { cover } }
        }"""

    @Serializable private data class OrgScenes(val count: Int = 0, val scenes: List<OrgScene> = emptyList())
    @Serializable private data class OrgImages(val count: Int = 0, val images: List<OrgImage> = emptyList())

    fun sceneQueueFilter(queue: OrgQueue): JsonObject = buildJsonObject {
        when (queue) {
            OrgQueue.NoPerformer -> putJsonObject("performer_count") { put("value", 0); put("modifier", "EQUALS") }
            OrgQueue.NoTags -> putJsonObject("tag_count") { put("value", 0); put("modifier", "EQUALS") }
            else -> put("organized", false)
        }
    }

    fun imageQueueFilter(queue: OrgQueue): JsonObject = buildJsonObject {
        when (queue) {
            OrgQueue.NoPerformer -> putJsonObject("performer_count") { put("value", 0); put("modifier", "EQUALS") }
            OrgQueue.NoGallery -> putJsonObject("galleries") { putJsonArray("value") {}; put("modifier", "IS_NULL") }
            OrgQueue.NoTags -> putJsonObject("tag_count") { put("value", 0); put("modifier", "EQUALS") }
            else -> put("organized", false)
        }
    }

    suspend fun sceneQueue(queue: OrgQueue, page: Int, perPage: Int = 60): Page<OrgScene> {
        val r: OrgScenes = client.query(
            orgScene + "\nquery(\$f: FindFilterType, \$sf: SceneFilterType) { findScenes(filter: \$f, scene_filter: \$sf) { count scenes { ...OrgScene } } }",
            vars(
                "f" to buildJsonObject { put("page", page); put("per_page", perPage); put("sort", "created_at"); put("direction", "DESC") },
                "sf" to sceneQueueFilter(queue),
            ),
        ).field("findScenes")
        return Page(r.scenes, r.count)
    }

    suspend fun orgScene(id: String): OrgScene? = client.query(
        orgScene + "\nquery(\$id: ID!) { findScene(id: \$id) { ...OrgScene } }",
        vars("id" to JsonPrimitive(id)),
    ).field("findScene")

    /** Images sorted by path, so a page holds whole folders that the organizer turns into batches. */
    suspend fun imageQueue(queue: OrgQueue, page: Int, perPage: Int = 240): Page<OrgImageItem> {
        val r: OrgImages = client.query(
            orgImage + "\nquery(\$f: FindFilterType, \$imf: ImageFilterType) { findImages(filter: \$f, image_filter: \$imf) { count images { ...OrgImage } } }",
            vars(
                "f" to buildJsonObject { put("page", page); put("per_page", perPage); put("sort", "path"); put("direction", "ASC") },
                "imf" to imageQueueFilter(queue),
            ),
        ).field("findImages")
        return Page(r.images.map { im ->
            val f = im.visual_files.firstOrNull()
            OrgImageItem(
                id = im.id, thumb = im.paths.thumbnail, path = f?.path.orEmpty(),
                aspect = f?.let { if (it.width > 0 && it.height > 0) it.width.toFloat() / it.height else null } ?: 1f,
                performers = im.performers, studio = im.studio, tags = im.tags.map { Ref(it.id, it.name) },
                galleries = im.galleries.map { Ref(it.id, it.title ?: "Gallery ${it.id}", it.paths.cover) },
            )
        }, r.count)
    }

    suspend fun sceneCount(queue: OrgQueue): Int = client.query(
        "query(\$sf: SceneFilterType) { findScenes(filter: { per_page: 0 }, scene_filter: \$sf) { count } }",
        vars("sf" to sceneQueueFilter(queue)),
    )["findScenes"]?.jsonObject?.get("count")?.let { (it as? JsonPrimitive)?.content?.toIntOrNull() } ?: 0

    suspend fun imageCount(queue: OrgQueue): Int = client.query(
        "query(\$imf: ImageFilterType) { findImages(filter: { per_page: 0 }, image_filter: \$imf) { count } }",
        vars("imf" to imageQueueFilter(queue)),
    )["findImages"]?.jsonObject?.get("count")?.let { (it as? JsonPrimitive)?.content?.toIntOrNull() } ?: 0

    // ------------------------------------------------------------ name lists

    @Serializable private data class PIdx(val id: String, val name: String = "", val alias_list: List<String> = emptyList(), val image_path: String? = null, val scene_count: Int = 0, val image_count: Int = 0)
    @Serializable private data class TIdx(val id: String, val name: String = "", val aliases: List<String> = emptyList(), val scene_count: Int = 0, val image_count: Int = 0)
    @Serializable private data class SIdx(val id: String, val name: String = "", val aliases: List<String> = emptyList(), val image_path: String? = null, val scene_count: Int = 0)
    @Serializable private data class GIdx(val id: String, val title: String? = null, val image_count: Int = 0, val paths: GalleryPaths = GalleryPaths(), val folder: FolderRef? = null)
    @Serializable private data class PList(val performers: List<PIdx> = emptyList())
    @Serializable private data class TList(val tags: List<TIdx> = emptyList())
    @Serializable private data class SList(val studios: List<SIdx> = emptyList())
    @Serializable private data class GList(val galleries: List<GIdx> = emptyList())

    suspend fun allPerformers(): List<NameEntry> = client.query(
        "query { findPerformers(filter: { per_page: -1, sort: \"scenes_count\", direction: DESC }) { performers { id name alias_list image_path scene_count image_count } } }",
    ).field<PList>("findPerformers").performers.map { NameEntry(it.id, it.name, it.alias_list, it.image_path, it.scene_count + it.image_count) }

    suspend fun allTags(): List<NameEntry> = client.query(
        "query { findTags(filter: { per_page: -1, sort: \"scenes_count\", direction: DESC }) { tags { id name aliases scene_count image_count } } }",
    ).field<TList>("findTags").tags.map { NameEntry(it.id, it.name, it.aliases, null, it.scene_count + it.image_count) }

    suspend fun allStudios(): List<NameEntry> = runCatching {
        client.query(
            "query { findStudios(filter: { per_page: -1, sort: \"scenes_count\", direction: DESC }) { studios { id name aliases image_path scene_count } } }",
        ).field<SList>("findStudios").studios
    }.getOrElse {
        // Stash before 0.25 has no studio aliases.
        client.query(
            "query { findStudios(filter: { per_page: -1, sort: \"scenes_count\", direction: DESC }) { studios { id name image_path scene_count } } }",
        ).field<SList>("findStudios").studios
    }.map { NameEntry(it.id, it.name, it.aliases, it.image_path, it.scene_count) }

    /** Galleries by search text (title, path), newest first when [q] is empty. */
    suspend fun galleries(q: String, limit: Int = 30): List<NameEntry> = client.query(
        "query(\$f: FindFilterType) { findGalleries(filter: \$f) { galleries { id title image_count paths { cover } folder { path } } } }",
        vars("f" to buildJsonObject {
            if (q.isNotBlank()) put("q", q.trim())
            put("per_page", limit); put("sort", if (q.isBlank()) "created_at" else "title"); put("direction", if (q.isBlank()) "DESC" else "ASC")
        }),
    ).field<GList>("findGalleries").galleries.map { galleryEntry(it) }

    /** Galleries whose folder is [folder] or inside it. */
    suspend fun galleriesInFolder(folder: String, limit: Int = 10): List<NameEntry> = client.query(
        "query(\$gf: GalleryFilterType) { findGalleries(filter: { per_page: $limit }, gallery_filter: \$gf) { galleries { id title image_count paths { cover } folder { path } } } }",
        vars("gf" to buildJsonObject { putJsonObject("path") { put("value", folder); put("modifier", "INCLUDES") } }),
    ).field<GList>("findGalleries").galleries.map { galleryEntry(it) }

    private fun galleryEntry(g: GIdx) = NameEntry(
        g.id, g.title?.takeIf { it.isNotBlank() } ?: g.folder?.path?.substringAfterLast('/') ?: "Gallery ${g.id}",
        image = g.paths.cover, count = g.image_count, path = g.folder?.path,
    )

    /** Who and what is in the other files of a folder: the best guess for the file you're looking at. */
    data class FolderHints(val performers: List<NameEntry>, val tags: List<NameEntry>, val studios: List<NameEntry>, val galleries: List<NameEntry>)

    suspend fun sceneFolderHints(folder: String, exceptId: String): FolderHints {
        val r: OrgScenes = client.query(
            orgScene + "\nquery(\$sf: SceneFilterType) { findScenes(filter: { per_page: 40 }, scene_filter: \$sf) { count scenes { ...OrgScene } } }",
            vars("sf" to buildJsonObject { putJsonObject("path") { put("value", "$folder/"); put("modifier", "INCLUDES") } }),
        ).field("findScenes")
        val others = r.scenes.filter { it.id != exceptId && it.path.substringBeforeLast('/') == folder }
        return FolderHints(
            performers = rank(others.flatMap { s -> s.performers.map { NameEntry(it.id, it.name, image = it.image_path) } }),
            tags = rank(others.flatMap { s -> s.tags.map { NameEntry(it.id, it.name) } }),
            studios = rank(others.mapNotNull { s -> s.studio?.let { NameEntry(it.id, it.name, image = it.image_path) } }),
            galleries = rank(others.flatMap { s -> s.galleries.map { NameEntry(it.id, it.title ?: "Gallery", image = it.paths.cover) } }),
        )
    }

    suspend fun imageFolderHints(folder: String): FolderHints {
        val r: OrgImages = client.query(
            orgImage + "\nquery(\$imf: ImageFilterType) { findImages(filter: { per_page: 60 }, image_filter: \$imf) { count images { ...OrgImage } } }",
            vars("imf" to buildJsonObject {
                putJsonObject("path") { put("value", "$folder/"); put("modifier", "INCLUDES") }
                put("organized", true)
            }),
        ).field("findImages")
        val others = r.images
        return FolderHints(
            performers = rank(others.flatMap { s -> s.performers.map { NameEntry(it.id, it.name, image = it.image_path) } }),
            tags = rank(others.flatMap { s -> s.tags.map { NameEntry(it.id, it.name) } }),
            studios = rank(others.mapNotNull { s -> s.studio?.let { NameEntry(it.id, it.name, image = it.image_path) } }),
            galleries = rank(others.flatMap { s -> s.galleries.map { NameEntry(it.id, it.title ?: "Gallery", image = it.paths.cover) } }),
        )
    }

    private fun rank(list: List<NameEntry>): List<NameEntry> =
        list.groupBy { it.id }.map { (_, v) -> v.first().copy(count = v.size) }.sortedByDescending { it.count }

    /**
     * Of the given ids, those that no longer exist on the server (deleted or merged since they were
     * remembered). One query; a part is only asked for when it has ids, since an empty id list means
     * "everything" to Stash.
     */
    suspend fun missingIds(tags: Set<String>, performers: Set<String>, studios: Set<String>, galleries: Set<String>): Map<String, Set<String>> {
        val parts = listOf(
            Triple("tags", tags, "findTags"), Triple("performers", performers, "findPerformers"),
            Triple("studios", studios, "findStudios"), Triple("galleries", galleries, "findGalleries"),
        ).filter { it.second.isNotEmpty() }
        if (parts.isEmpty()) return emptyMap()
        val q = "query(" + parts.joinToString(", ") { "\$${it.first}: [ID!]" } + ") { " +
            parts.joinToString(" ") { "${it.third}(ids: \$${it.first}, filter: { per_page: -1 }) { ${it.first} { id } }" } + " }"
        val d = client.query(q, JsonObject(parts.associate { it.first to ids(it.second) }))
        return parts.associate { (key, wanted, field) ->
            val found = (d[field] as? JsonObject)?.get(key)?.let { el ->
                (el as? JsonArray)?.mapNotNull { (it as? JsonObject)?.get("id")?.let { id -> (id as? JsonPrimitive)?.content } }
            }.orEmpty().toSet()
            key to (wanted - found)
        }.filterValues { it.isNotEmpty() }
    }

    // ------------------------------------------------------------ writes

    suspend fun updateScene(id: String, performerIds: List<String>?, tagIds: List<String>?, studioId: String?, setStudio: Boolean, galleryIds: List<String>?, organized: Boolean?) {
        client.query(
            "mutation(\$i: SceneUpdateInput!) { sceneUpdate(input: \$i) { id } }",
            vars("i" to buildJsonObject {
                put("id", id)
                performerIds?.let { put("performer_ids", ids(it)) }
                tagIds?.let { put("tag_ids", ids(it)) }
                galleryIds?.let { put("gallery_ids", ids(it)) }
                if (setStudio) { if (studioId == null) put("studio_id", JsonNull) else put("studio_id", studioId) }
                organized?.let { put("organized", it) }
            }),
        )
    }

    suspend fun setSceneOrganized(id: String, organized: Boolean) = updateScene(id, null, null, null, false, null, organized)

    private fun JsonObjectBuilder.bulk(key: String, list: Collection<String>, mode: BulkMode) {
        putJsonObject(key) { put("ids", ids(list)); put("mode", mode.name) }
    }

    /** One bulk write per mode: ADD what was added, REMOVE what was taken off. */
    suspend fun bulkImages(
        imageIds: List<String>,
        addPerformers: Set<String> = emptySet(), removePerformers: Set<String> = emptySet(),
        addTags: Set<String> = emptySet(), removeTags: Set<String> = emptySet(),
        addGalleries: Set<String> = emptySet(), removeGalleries: Set<String> = emptySet(),
        studioId: String? = null, setStudio: Boolean = false,
        organized: Boolean? = null,
    ) {
        if (imageIds.isEmpty()) return
        suspend fun send(fields: JsonObjectBuilder.() -> Unit) {
            client.query(
                "mutation(\$i: BulkImageUpdateInput!) { bulkImageUpdate(input: \$i) { id } }",
                vars("i" to buildJsonObject { put("ids", ids(imageIds)); fields() }),
            )
        }
        val anyAdd = addPerformers.isNotEmpty() || addTags.isNotEmpty() || addGalleries.isNotEmpty() || setStudio || organized != null
        if (anyAdd) send {
            if (addPerformers.isNotEmpty()) bulk("performer_ids", addPerformers, BulkMode.ADD)
            if (addTags.isNotEmpty()) bulk("tag_ids", addTags, BulkMode.ADD)
            if (addGalleries.isNotEmpty()) bulk("gallery_ids", addGalleries, BulkMode.ADD)
            if (setStudio) { if (studioId == null) put("studio_id", JsonNull) else put("studio_id", studioId) }
            organized?.let { put("organized", it) }
        }
        if (removePerformers.isNotEmpty() || removeTags.isNotEmpty() || removeGalleries.isNotEmpty()) send {
            if (removePerformers.isNotEmpty()) bulk("performer_ids", removePerformers, BulkMode.REMOVE)
            if (removeTags.isNotEmpty()) bulk("tag_ids", removeTags, BulkMode.REMOVE)
            if (removeGalleries.isNotEmpty()) bulk("gallery_ids", removeGalleries, BulkMode.REMOVE)
        }
    }

    private suspend fun create(mutation: String, inputType: String, fields: JsonObjectBuilder.() -> Unit): String {
        val d = client.query(
            "mutation(\$i: $inputType!) { $mutation(input: \$i) { id } }",
            vars("i" to buildJsonObject(fields)),
        )
        return (d[mutation]?.jsonObject?.get("id") as? JsonPrimitive)?.content ?: throw StashException("Stash didn't return an id")
    }

    suspend fun createPerformer(name: String) = NameEntry(create("performerCreate", "PerformerCreateInput") { put("name", name.trim()) }, name.trim())
    suspend fun createTag(name: String) = NameEntry(create("tagCreate", "TagCreateInput") { put("name", name.trim()) }, name.trim())
    suspend fun createStudio(name: String) = NameEntry(create("studioCreate", "StudioCreateInput") { put("name", name.trim()) }, name.trim())
    suspend fun createGallery(title: String, performerIds: List<String>, studioId: String?) = NameEntry(
        create("galleryCreate", "GalleryCreateInput") {
            put("title", title.trim())
            if (performerIds.isNotEmpty()) put("performer_ids", ids(performerIds))
            studioId?.let { put("studio_id", it) }
        },
        title.trim(),
    )

    /** The tag the organizer puts on files you flag for deletion; created the first time. */
    suspend fun ensureTag(name: String): NameEntry {
        val found = client.query(
            "query(\$tf: TagFilterType) { findTags(filter: { per_page: 5 }, tag_filter: \$tf) { tags { id name } } }",
            vars("tf" to buildJsonObject { putJsonObject("name") { put("value", name); put("modifier", "EQUALS") } }),
        ).field<TList>("findTags").tags.firstOrNull()
        return found?.let { NameEntry(it.id, it.name) } ?: createTag(name)
    }

    /** Adds or removes one tag on a scene without touching its other tags. */
    suspend fun sceneTag(sceneId: String, tagId: String, add: Boolean) {
        client.query(
            "mutation(\$i: BulkSceneUpdateInput!) { bulkSceneUpdate(input: \$i) { id } }",
            vars("i" to buildJsonObject {
                put("ids", ids(listOf(sceneId)))
                bulk("tag_ids", listOf(tagId), if (add) BulkMode.ADD else BulkMode.REMOVE)
            }),
        )
    }
}

/** Which files the organizer shows. */
enum class OrgQueue(val label: String, val forScenes: Boolean, val forImages: Boolean) {
    Unorganized("Not organized", true, true),
    NoPerformer("No performer", true, true),
    NoGallery("No gallery", false, true),
    NoTags("No tags", true, true),
}
