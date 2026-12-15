package com.mennoxos.stash.organize

import com.mennoxos.stash.data.NameEntry
import java.text.Normalizer

/** Why a chip is suggested; shown under it in small text. */
enum class Reason(val label: String) {
    Filename("in filename"),
    Folder("same folder"),
    Gallery("from gallery"),
    Recent("recent"),
    Popular("popular"),
}

data class Suggestion(val entry: NameEntry, val reason: Reason, val score: Double)

/**
 * Finds performers, tags and studios named in a file's path. Pure and unit tested.
 *
 * File names spell names in many ways: "Ava Lane", "ava.lane", "AvaLane", "ava_lane-1080p". The
 * path is split into words (also at camelCase), and a name matches when all its words appear next
 * to each other, or when its letters appear glued together. Single short words ("pov", "bts") only
 * match as whole words, so a name like "Ann" doesn't match "annual".
 */
object Suggest {

    private val nonAlnum = Regex("[^a-z0-9]+")
    private val camel = Regex("(?<=[a-z])(?=[A-Z])|(?<=[A-Z])(?=[A-Z][a-z])|(?<=[A-Za-z])(?=[0-9])|(?<=[0-9])(?=[A-Za-z])")

    private fun fold(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")

    /** Lowercase words of [text], with camelCase and letter/digit boundaries split. */
    fun words(text: String): List<String> =
        fold(text).split(Regex("[^A-Za-z0-9]+")).flatMap { it.split(camel) }
            .map { it.lowercase() }.filter { it.isNotEmpty() }

    fun normalize(name: String): String = fold(name).lowercase().replace(nonAlnum, " ").trim()

    /** Path pieces worth reading: the file name and the last two folders, without the extension. */
    fun haystack(path: String, title: String? = null): String {
        val parts = path.replace('\\', '/').split('/').filter { it.isNotBlank() }
        val file = parts.lastOrNull()?.substringBeforeLast('.') ?: ""
        val folders = parts.dropLast(1).takeLast(2)
        return (folders + file + listOfNotNull(title)).joinToString(" ")
    }

    private val noise = setOf(
        "mp4", "mkv", "avi", "mov", "wmv", "webm", "jpg", "jpeg", "png", "gif", "webp",
        "the", "and", "with", "for", "from", "part", "scene", "video", "clip", "full", "hd", "sd", "uhd", "fhd",
        "720p", "1080p", "2160p", "4k", "60fps", "30fps", "x264", "x265", "h264", "hevc", "new", "final", "img", "dsc",
    )

    data class Hit(val entry: NameEntry, val score: Double)

    /**
     * Entries whose name or alias appears in [text], best first. [minScore] drops weak single-word
     * hits when there are many entries.
     */
    fun match(text: String, entries: List<NameEntry>, limit: Int = 8): List<Hit> {
        val w = words(text)
        if (w.isEmpty()) return emptyList()
        val spaced = " " + w.joinToString(" ") + " "
        val glued = w.joinToString("")
        val wordSet = w.toSet()
        val out = HashMap<String, Hit>()
        for (e in entries) {
            var best = 0.0
            for (n in (listOf(e.name) + e.aliases)) {
                val norm = normalize(n)
                if (norm.length < 3) continue
                val nw = norm.split(' ')
                val s = when {
                    nw.size >= 2 && spaced.contains(" $norm ") -> 1.0 + norm.length / 40.0
                    nw.size >= 2 && norm.replace(" ", "").length >= 7 && glued.contains(norm.replace(" ", "")) -> 0.85 + norm.length / 60.0
                    nw.size == 1 && norm.length >= 3 && norm !in noise && norm in wordSet -> 0.55 + norm.length / 50.0
                    nw.size == 1 && norm.length >= 7 && norm !in noise && glued.contains(norm) -> 0.45
                    else -> 0.0
                }
                if (s > best) best = s
            }
            if (best > 0) {
                // Busy names (many scenes) are a slightly safer guess than obscure ones.
                val boost = if (e.count > 0) kotlin.math.ln(1.0 + e.count) / 100.0 else 0.0
                val prev = out[e.id]
                if (prev == null || prev.score < best + boost) out[e.id] = Hit(e, best + boost)
            }
        }
        val hits = out.values.sortedByDescending { it.score }
        // A longer name that contains a shorter one ("Ava Lane" vs "Ava") wins; drop the short one.
        val kept = mutableListOf<Hit>()
        for (h in hits) {
            val hn = normalize(h.entry.name)
            if (kept.any { k -> k.score >= 1.0 && normalize(k.entry.name).split(' ').contains(hn) }) continue
            kept += h
            if (kept.size >= limit) break
        }
        return kept
    }

    /** Folder of a file path, without a trailing slash. */
    fun folderOf(path: String): String = path.replace('\\', '/').substringBeforeLast('/', "")

    /** Last folder name, cleaned up as a title: "/media/sets/ava_lane-beach_2024" -> "Ava Lane Beach 2024". */
    fun folderTitle(folder: String): String {
        val last = folder.replace('\\', '/').substringAfterLast('/')
        return words(last).joinToString(" ") { it.replaceFirstChar { c -> c.uppercase() } }.ifBlank { last }
    }

    /**
     * Merges suggestion sources in order of trust, without duplicates and without what is already
     * assigned.
     */
    fun merge(assigned: Set<String>, limit: Int, vararg sources: Pair<Reason, List<NameEntry>>): List<Suggestion> {
        val seen = assigned.toMutableSet()
        val out = mutableListOf<Suggestion>()
        sources.forEachIndexed { i, (reason, list) ->
            list.forEachIndexed { k, e ->
                if (out.size < limit && seen.add(e.id)) out += Suggestion(e, reason, (sources.size - i) * 100.0 - k)
            }
        }
        return out
    }
}
