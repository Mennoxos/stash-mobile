package com.mennoxos.stash.data

import kotlinx.serialization.Serializable

// Only the fields the app asks for. Everything is nullable or defaulted so an older or newer
// Stash that drops or adds a field never breaks parsing.

@Serializable
data class Ref(val id: String, val name: String = "", val image_path: String? = null)

@Serializable
data class TagRef(val id: String, val name: String = "")

@Serializable
data class VideoFile(
    val path: String? = null,
    val basename: String? = null,
    val size: Long? = null,
    val duration: Double = 0.0,
    val width: Int = 0,
    val height: Int = 0,
    val video_codec: String? = null,
    val audio_codec: String? = null,
    val frame_rate: Double? = null,
    val bit_rate: Long? = null,
    val format: String? = null,
)

@Serializable
data class ScenePaths(
    val screenshot: String? = null,
    val preview: String? = null,
    val stream: String? = null,
    val webp: String? = null,
    val vtt: String? = null,
    val sprite: String? = null,
    val caption: String? = null,
)

@Serializable
data class StreamEndpoint(val url: String, val mime_type: String? = null, val label: String? = null)

@Serializable
data class Marker(
    val id: String,
    val title: String = "",
    val seconds: Double = 0.0,
    val end_seconds: Double? = null,
    val primary_tag: TagRef? = null,
    val tags: List<TagRef> = emptyList(),
    val screenshot: String? = null,
    val preview: String? = null,
    val stream: String? = null,
    val scene: SceneMini? = null,
)

@Serializable
data class SceneMini(
    val id: String,
    val title: String? = null,
    val files: List<VideoFile> = emptyList(),
    val paths: ScenePaths = ScenePaths(),
    val performers: List<Ref> = emptyList(),
    val studio: Ref? = null,
)

@Serializable
data class GroupRef(val group: Ref? = null, val scene_index: Int? = null)

@Serializable
data class Scene(
    val id: String,
    val title: String? = null,
    val code: String? = null,
    val details: String? = null,
    val director: String? = null,
    val urls: List<String> = emptyList(),
    val date: String? = null,
    val rating100: Int? = null,
    val organized: Boolean = false,
    val o_counter: Int? = null,
    val resume_time: Double? = null,
    val play_count: Int? = null,
    val play_duration: Double? = null,
    val last_played_at: String? = null,
    val created_at: String? = null,
    val files: List<VideoFile> = emptyList(),
    val paths: ScenePaths = ScenePaths(),
    val studio: Ref? = null,
    val performers: List<Ref> = emptyList(),
    val tags: List<TagRef> = emptyList(),
    val scene_markers: List<Marker> = emptyList(),
    val galleries: List<GalleryMini> = emptyList(),
    val groups: List<GroupRef> = emptyList(),
    val sceneStreams: List<StreamEndpoint> = emptyList(),
) {
    val file get() = files.firstOrNull()
    val duration get() = file?.duration ?: 0.0
    val isPortrait get() = (file?.let { it.height > it.width } ?: false)
    val displayTitle: String
        get() = title?.takeIf { it.isNotBlank() } ?: file?.basename ?: file?.path?.substringAfterLast('/') ?: "Scene $id"
}

@Serializable
data class GalleryMini(val id: String, val title: String? = null, val image_count: Int = 0, val paths: GalleryPaths = GalleryPaths())

@Serializable
data class GalleryPaths(val cover: String? = null, val preview: String? = null)

@Serializable
data class Gallery(
    val id: String,
    val title: String? = null,
    val date: String? = null,
    val details: String? = null,
    val rating100: Int? = null,
    val image_count: Int = 0,
    val paths: GalleryPaths = GalleryPaths(),
    val studio: Ref? = null,
    val performers: List<Ref> = emptyList(),
    val tags: List<TagRef> = emptyList(),
    val folder: FolderRef? = null,
    val files: List<FolderRef> = emptyList(),
) {
    val displayTitle: String
        get() = title?.takeIf { it.isNotBlank() }
            ?: (folder?.path ?: files.firstOrNull()?.path)?.substringAfterLast('/')
            ?: "Gallery $id"
}

@Serializable
data class FolderRef(val path: String? = null)

@Serializable
data class ImagePaths(val thumbnail: String? = null, val preview: String? = null, val image: String? = null)

@Serializable
data class VisualFile(val width: Int = 0, val height: Int = 0, val path: String? = null, val duration: Double? = null)

@Serializable
data class Image(
    val id: String,
    val title: String? = null,
    val date: String? = null,
    val rating100: Int? = null,
    val o_counter: Int? = null,
    val paths: ImagePaths = ImagePaths(),
    val visual_files: List<VisualFile> = emptyList(),
    val performers: List<Ref> = emptyList(),
    val studio: Ref? = null,
    val tags: List<TagRef> = emptyList(),
    val galleries: List<GalleryMini> = emptyList(),
) {
    val isVideo get() = visual_files.firstOrNull()?.duration != null
    val aspect: Float
        get() = visual_files.firstOrNull()?.let { if (it.width > 0 && it.height > 0) it.width.toFloat() / it.height else null } ?: 1f
}

@Serializable
data class Performer(
    val id: String,
    val name: String = "",
    val disambiguation: String? = null,
    val gender: String? = null,
    val birthdate: String? = null,
    val death_date: String? = null,
    val country: String? = null,
    val ethnicity: String? = null,
    val eye_color: String? = null,
    val hair_color: String? = null,
    val height_cm: Int? = null,
    val weight: Int? = null,
    val measurements: String? = null,
    val fake_tits: String? = null,
    val tattoos: String? = null,
    val piercings: String? = null,
    val career_length: String? = null,
    val alias_list: List<String> = emptyList(),
    val urls: List<String> = emptyList(),
    val details: String? = null,
    val favorite: Boolean = false,
    val rating100: Int? = null,
    val image_path: String? = null,
    val scene_count: Int = 0,
    val image_count: Int = 0,
    val gallery_count: Int = 0,
    val group_count: Int = 0,
    val o_counter: Int? = null,
    val tags: List<TagRef> = emptyList(),
)

@Serializable
data class Studio(
    val id: String,
    val name: String = "",
    val details: String? = null,
    val image_path: String? = null,
    val rating100: Int? = null,
    val favorite: Boolean = false,
    val scene_count: Int = 0,
    val image_count: Int = 0,
    val gallery_count: Int = 0,
    val performer_count: Int = 0,
    val parent_studio: Ref? = null,
    val child_studios: List<Ref> = emptyList(),
    val urls: List<String> = emptyList(),
    val tags: List<TagRef> = emptyList(),
)

@Serializable
data class Tag(
    val id: String,
    val name: String = "",
    val description: String? = null,
    val aliases: List<String> = emptyList(),
    val image_path: String? = null,
    val favorite: Boolean = false,
    val scene_count: Int = 0,
    val scene_marker_count: Int = 0,
    val image_count: Int = 0,
    val gallery_count: Int = 0,
    val performer_count: Int = 0,
    val parents: List<TagRef> = emptyList(),
    val children: List<TagRef> = emptyList(),
)

@Serializable
data class Group(
    val id: String,
    val name: String = "",
    val date: String? = null,
    val duration: Int? = null,
    val director: String? = null,
    val synopsis: String? = null,
    val rating100: Int? = null,
    val front_image_path: String? = null,
    val back_image_path: String? = null,
    val scene_count: Int = 0,
    val studio: Ref? = null,
    val tags: List<TagRef> = emptyList(),
)

@Serializable
data class LibraryStats(
    val scene_count: Int = 0,
    val scenes_size: Double = 0.0,
    val scenes_duration: Double = 0.0,
    val image_count: Int = 0,
    val images_size: Double = 0.0,
    val gallery_count: Int = 0,
    val performer_count: Int = 0,
    val studio_count: Int = 0,
    val group_count: Int = 0,
    val tag_count: Int = 0,
    val total_o_count: Int = 0,
    val total_play_duration: Double = 0.0,
    val total_play_count: Int = 0,
    val scenes_played: Int = 0,
)

@Serializable
data class PluginInfo(val id: String, val name: String? = null, val enabled: Boolean = true, val version: String? = null)

/** A page of results plus the total count, for infinite lists. */
data class Page<T>(val items: List<T>, val count: Int)
