package com.mennoxos.stash.player

import android.media.MediaCodecList
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.MimeTypes
import com.mennoxos.stash.data.Scene
import com.mennoxos.stash.data.StreamEndpoint

/** One way to play a scene: the original file or one of Stash's transcodes. */
data class StreamChoice(val url: String, val label: String, val mime: String?, val direct: Boolean)

/**
 * Orders the streams Stash offers so the most efficient one that this device can decode comes first:
 * the original file when its codec and container are supported (no server load, full quality),
 * then HLS (adaptive, seeks well), DASH, MP4 and WebM transcodes. The player walks down the list
 * when a stream fails, so an unsupported file still plays.
 */
@OptIn(UnstableApi::class)
object StreamPicker {

    private val decoderCache = HashMap<String, Boolean>()

    private fun codecMime(codec: String?): String? = when (codec?.lowercase()) {
        "h264", "avc", "avc1" -> MimeTypes.VIDEO_H264
        "hevc", "h265", "hvc1", "hev1" -> MimeTypes.VIDEO_H265
        "vp9" -> MimeTypes.VIDEO_VP9
        "vp8" -> MimeTypes.VIDEO_VP8
        "av1", "av01" -> MimeTypes.VIDEO_AV1
        "mpeg4" -> MimeTypes.VIDEO_MP4V
        "mpeg2video" -> MimeTypes.VIDEO_MPEG2
        "h263" -> MimeTypes.VIDEO_H263
        else -> null
    }

    fun canDecode(codec: String?): Boolean {
        val mime = codecMime(codec) ?: return false
        return decoderCache.getOrPut(mime) {
            runCatching {
                MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.any { info ->
                    !info.isEncoder && info.supportedTypes.any { it.equals(mime, ignoreCase = true) }
                }
            }.getOrDefault(false)
        }
    }

    private val playableContainers = setOf("mp4", "m4v", "mov", "webm", "mkv", "matroska", "ts", "mpegts", "avi", "flv", "3gp", "ogg")

    fun directPlayable(scene: Scene): Boolean {
        val f = scene.file ?: return false
        val container = (f.format ?: f.path?.substringAfterLast('.', ""))?.lowercase().orEmpty()
        val containerOk = container.isEmpty() || playableContainers.any { container.contains(it) }
        return containerOk && canDecode(f.video_codec)
    }

    private fun rank(e: StreamEndpoint): Int {
        val l = (e.label ?: "").lowercase()
        val m = (e.mime_type ?: "").lowercase()
        return when {
            l.contains("direct") -> 0
            m.contains("mpegurl") || l.contains("hls") -> 1
            m.contains("dash") || l.contains("dash") -> 2
            m.contains("mp4") || l.contains("mp4") -> 3
            m.contains("webm") || l.contains("webm") -> 4
            else -> 5
        }
    }

    private fun mimeFor(e: StreamEndpoint): String? {
        val m = (e.mime_type ?: "").lowercase()
        val l = (e.label ?: "").lowercase()
        return when {
            m.contains("mpegurl") || l.contains("hls") -> MimeTypes.APPLICATION_M3U8
            m.contains("dash") || l.contains("dash") -> MimeTypes.APPLICATION_MPD
            else -> null // let ExoPlayer sniff progressive containers
        }
    }

    /**
     * @param preferDirect try the original file first when the device can decode it.
     * @param resolve turns server paths into absolute URLs.
     */
    fun choices(scene: Scene, preferDirect: Boolean, resolve: (String?) -> String?): List<StreamChoice> {
        val endpoints = scene.sceneStreams
        val out = mutableListOf<StreamChoice>()
        val direct = endpoints.firstOrNull { rank(it) == 0 }?.url ?: scene.paths.stream
        val transcodes = endpoints.filter { rank(it) != 0 }
            .sortedWith(compareBy({ rank(it) }, { resolutionOrder(it.label) }))
            .mapNotNull { e -> resolve(e.url)?.let { StreamChoice(it, e.label ?: "Transcode", mimeFor(e), false) } }
        val directChoice = resolve(direct)?.let { StreamChoice(it, "Direct", null, true) }
        val directOk = directPlayable(scene)
        if (directChoice != null && preferDirect && directOk) out += directChoice
        out += transcodes
        // Unknown codec: still try the original file last, ExoPlayer may manage it.
        if (directChoice != null && out.none { it.direct }) {
            if (transcodes.isEmpty() || !preferDirect || !directOk) out += directChoice
        }
        return out.distinctBy { it.url }
    }

    /** HLS/MP4 labels look like "HLS", "MP4 720p": prefer no limit (original size) first, then larger. */
    private fun resolutionOrder(label: String?): Int {
        val n = label?.let { Regex("(\\d{3,4})p").find(it)?.groupValues?.get(1)?.toIntOrNull() } ?: return 0
        return 10_000 - n
    }
}
