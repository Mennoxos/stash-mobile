package com.mennoxos.stash.organize

import android.content.Context
import com.mennoxos.stash.StashApp
import com.mennoxos.stash.data.EditRepository
import com.mennoxos.stash.data.NameEntry
import com.mennoxos.stash.data.OrgImageItem
import com.mennoxos.stash.data.OrgScene
import com.mennoxos.stash.data.Ref
import com.mennoxos.stash.data.StashJson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.builtins.ListSerializer

enum class Field(val label: String) { Performers("Performers"), Gallery("Gallery"), Studio("Studio"), Tags("Tags") }

/** Every performer, tag and studio name, loaded once and kept for suggestions and the pickers. */
object Catalog {
    private val lock = Mutex()
    private var performers: List<NameEntry>? = null
    private var tags: List<NameEntry>? = null
    private var studios: List<NameEntry>? = null
    private var server: String? = null

    private fun checkServer() {
        val s = StashApp.container.server.value?.url
        if (s != server) { performers = null; tags = null; studios = null; server = s }
    }

    suspend fun performers(repo: EditRepository) = lock.withLock { checkServer(); performers ?: repo.allPerformers().also { performers = it } }
    suspend fun tags(repo: EditRepository) = lock.withLock { checkServer(); tags ?: repo.allTags().also { tags = it } }
    suspend fun studios(repo: EditRepository) = lock.withLock { checkServer(); studios ?: repo.allStudios().also { studios = it } }

    /** Drops the cached names, so the next look reads them fresh from the server. */
    suspend fun clear() = lock.withLock { performers = null; tags = null; studios = null }

    suspend fun forget(field: Field, ids: Set<String>) = lock.withLock {
        when (field) {
            Field.Performers -> performers = performers?.filter { it.id !in ids }
            Field.Tags -> tags = tags?.filter { it.id !in ids }
            Field.Studio -> studios = studios?.filter { it.id !in ids }
            Field.Gallery -> Unit
        }
    }

    suspend fun add(field: Field, e: NameEntry) = lock.withLock {
        when (field) {
            Field.Performers -> performers = performers?.let { listOf(e) + it }
            Field.Tags -> tags = tags?.let { listOf(e) + it }
            Field.Studio -> studios = studios?.let { listOf(e) + it }
            Field.Gallery -> Unit
        }
    }

    /** Local search over the cached names: starts-with first, then contains, then alias hits. */
    fun search(list: List<NameEntry>, q: String, limit: Int = 40): List<NameEntry> {
        val n = Suggest.normalize(q)
        if (n.isEmpty()) return list.take(limit)
        val starts = mutableListOf<NameEntry>(); val contains = mutableListOf<NameEntry>(); val alias = mutableListOf<NameEntry>()
        for (e in list) {
            val name = Suggest.normalize(e.name)
            when {
                name.startsWith(n) || name.split(' ').any { it.startsWith(n) } -> starts += e
                name.contains(n) || name.replace(" ", "").contains(n.replace(" ", "")) -> contains += e
                e.aliases.any { Suggest.normalize(it).contains(n) } -> alias += e
            }
        }
        return (starts + contains + alias).take(limit)
    }
}

/** Recently used chips per field, remembered on this phone so the next file is one tap away. */
class Recents(context: Context) {
    private val sp = context.getSharedPreferences("organize", Context.MODE_PRIVATE)
    private val ser = ListSerializer(NameEntry.serializer())

    // Ids only mean something on the server they came from.
    private fun key(field: Field) = "recent_${field.name}_" + (StashApp.container.server.value?.url ?: "").hashCode().toUInt().toString(16)

    fun get(field: Field): List<NameEntry> =
        sp.getString(key(field), null)?.let { runCatching { StashJson.decodeFromString(ser, it) }.getOrNull() } ?: emptyList()

    fun push(field: Field, e: NameEntry) {
        val list = (listOf(e.copy(aliases = emptyList())) + get(field).filter { it.id != e.id }).take(16)
        sp.edit().putString(key(field), StashJson.encodeToString(ser, list)).apply()
    }

    fun forget(field: Field, ids: Set<String>) {
        val list = get(field).filter { it.id !in ids }
        sp.edit().putString(key(field), StashJson.encodeToString(ser, list)).apply()
    }

    /** Files organized today, for the little counter in the organizer. */
    fun doneToday(): Int {
        val today = java.time.LocalDate.now().toString()
        return if (sp.getString("done_day", "") == today) sp.getInt("done_count", 0) else 0
    }

    fun addDone(n: Int): Int {
        val today = java.time.LocalDate.now().toString()
        val v = (doneToday() + n).coerceAtLeast(0)
        sp.edit().putString("done_day", today).putInt("done_count", v).apply()
        return v
    }

    var seenHint: Boolean
        get() = sp.getBoolean("seen_hint", false)
        set(v) { sp.edit().putBoolean("seen_hint", v).apply() }
}

/** What is being edited: one scene, or a batch of images from one folder. */
sealed interface EditTarget {
    val key: String
    val path: String
    val title: String

    data class SceneT(val scene: OrgScene) : EditTarget {
        override val key get() = "scene:${scene.id}"
        override val path get() = scene.path
        override val title get() = scene.displayTitle
    }

    data class Images(val folder: String, val images: List<OrgImageItem>) : EditTarget {
        override val key get() = "images:$folder:${images.first().id}"
        override val path get() = images.first().path
        override val title get() = Suggest.folderTitle(folder)
    }
}

data class Draft(
    val performers: List<NameEntry> = emptyList(),
    val tags: List<NameEntry> = emptyList(),
    val studio: NameEntry? = null,
    val galleries: List<NameEntry> = emptyList(),
) {
    fun list(f: Field): List<NameEntry> = when (f) {
        Field.Performers -> performers
        Field.Tags -> tags
        Field.Gallery -> galleries
        Field.Studio -> listOfNotNull(studio)
    }
}

/** What a file still needs before it counts as organized. */
data class Needs(val performer: Boolean, val gallery: Boolean, val performerSoft: Boolean) {
    val blocking get() = performer || gallery
    val missingLabel: String?
        get() = when {
            performer && gallery -> "Add a performer and a gallery first"
            performer -> "Add a performer first"
            gallery -> "Pick a gallery first"
            else -> null
        }

    companion object {
        /**
         * Images need a gallery. A performer is only a soft hint: many scenes are one-shots with
         * nobody to name, and they still have to be markable as organized.
         */
        fun of(target: EditTarget, d: Draft) = when (target) {
            is EditTarget.SceneT -> Needs(performer = false, gallery = false, performerSoft = d.performers.isEmpty())
            is EditTarget.Images -> Needs(performer = false, gallery = d.galleries.isEmpty(), performerSoft = d.performers.isEmpty())
        }
    }
}

private fun Ref.entry() = NameEntry(id, name, image = image_path)

/**
 * The editor's state for one target: the draft, the suggestions per field, and saving. Used by the
 * organizer for its top card and by the Edit sheet on a scene page.
 */
class EditSession(val target: EditTarget, private val scope: CoroutineScope, private val repo: EditRepository, private val recents: Recents) {

    val initial: Draft = when (target) {
        is EditTarget.SceneT -> Draft(
            performers = target.scene.performers.map { it.entry() },
            tags = target.scene.tags.map { NameEntry(it.id, it.name) },
            studio = target.scene.studio?.entry(),
            galleries = target.scene.galleries.map { NameEntry(it.id, it.title ?: "Gallery", image = it.paths.cover) },
        )
        is EditTarget.Images -> {
            // A batch shows what every image in it already shares.
            val imgs = target.images
            fun common(sel: (OrgImageItem) -> List<Ref>): List<NameEntry> {
                val first = sel(imgs.first())
                return first.filter { r -> imgs.all { im -> sel(im).any { it.id == r.id } } }.map { it.entry() }
            }
            Draft(
                performers = common { it.performers },
                tags = common { it.tags },
                studio = imgs.map { it.studio }.distinct().singleOrNull()?.entry(),
                galleries = common { it.galleries },
            )
        }
    }

    private val _draft = MutableStateFlow(initial)
    val draft: StateFlow<Draft> = _draft

    private val _suggestions = MutableStateFlow<Map<Field, List<Suggestion>>>(emptyMap())
    val suggestions: StateFlow<Map<Field, List<Suggestion>>> = _suggestions

    /** "New gallery from this folder" for image batches without a matching gallery. */
    val newGalleryTitle: String? = (target as? EditTarget.Images)?.let { Suggest.folderTitle(it.folder) }

    val fields: List<Field> = when (target) {
        is EditTarget.SceneT -> listOf(Field.Performers, Field.Studio, Field.Tags)
        is EditTarget.Images -> listOf(Field.Gallery, Field.Performers, Field.Tags)
    }

    private var hints: EditRepository.FolderHints? = null
    private var nameHits: Map<Field, List<NameEntry>> = emptyMap()
    private var folderGalleries: List<NameEntry> = emptyList()
    private var galleryPerformers: List<NameEntry> = emptyList()

    val dirty get() = _draft.value != initial

    /** Images of a batch the user tapped off: they are left out when saving. */
    val excluded = MutableStateFlow<Set<String>>(emptySet())
    fun toggleImage(id: String) { excluded.value = excluded.value.let { if (id in it) it - id else it + id } }
    val includedIds: List<String> get() = (target as? EditTarget.Images)?.images?.map { it.id }?.filter { it !in excluded.value }.orEmpty()

    init {
        scope.launch { loadSuggestions() }
    }

    private suspend fun loadSuggestions() {
        val text = Suggest.haystack(target.path, (target as? EditTarget.SceneT)?.scene?.title)
        val folder = Suggest.folderOf(target.path)
        runCatching {
            val p = Catalog.performers(repo); val t = Catalog.tags(repo); val s = Catalog.studios(repo)
            nameHits = mapOf(
                Field.Performers to Suggest.match(text, p).map { it.entry },
                Field.Tags to Suggest.match(text, t, limit = 6).map { it.entry },
                Field.Studio to Suggest.match(text, s, limit = 3).map { it.entry },
            )
        }
        rebuild()
        if (folder.isNotEmpty()) {
            hints = runCatching {
                when (target) {
                    is EditTarget.SceneT -> repo.sceneFolderHints(folder, target.scene.id)
                    is EditTarget.Images -> repo.imageFolderHints(folder)
                }
            }.getOrNull()
            if (target is EditTarget.Images) {
                folderGalleries = runCatching { repo.galleriesInFolder(folder) }.getOrDefault(emptyList())
                if (folderGalleries.isEmpty()) {
                    // A gallery named like the folder ("ava_lane-beach" -> "Ava Lane Beach").
                    folderGalleries = runCatching { repo.galleries(Suggest.folderTitle(folder), 4) }.getOrDefault(emptyList())
                        .filter { Suggest.normalize(it.name) == Suggest.normalize(Suggest.folderTitle(folder)) }
                }
            }
            rebuild()
        }
    }

    /** Recomputes suggestions; called after every change so picked chips leave the list. */
    private fun rebuild() {
        val d = _draft.value
        val h = hints
        _suggestions.value = buildMap {
            put(Field.Performers, Suggest.merge(
                d.performers.map { it.id }.toSet(), 10,
                Reason.Filename to nameHits[Field.Performers].orEmpty(),
                Reason.Folder to h?.performers.orEmpty().take(5),
                Reason.Gallery to galleryPerformers,
                Reason.Recent to recents.get(Field.Performers),
            ))
            put(Field.Tags, Suggest.merge(
                d.tags.map { it.id }.toSet(), 10,
                Reason.Filename to nameHits[Field.Tags].orEmpty(),
                Reason.Folder to h?.tags.orEmpty().take(5),
                Reason.Recent to recents.get(Field.Tags),
            ))
            put(Field.Studio, Suggest.merge(
                listOfNotNull(d.studio?.id).toSet(), 5,
                Reason.Filename to nameHits[Field.Studio].orEmpty(),
                Reason.Folder to h?.studios.orEmpty().take(3),
                Reason.Recent to recents.get(Field.Studio),
            ))
            put(Field.Gallery, Suggest.merge(
                d.galleries.map { it.id }.toSet(), 6,
                Reason.Folder to folderGalleries + h?.galleries.orEmpty().take(3),
                Reason.Recent to recents.get(Field.Gallery),
            ))
        }
    }

    fun add(field: Field, e: NameEntry) {
        recents.push(field, e)
        _draft.value = _draft.value.let { d ->
            when (field) {
                Field.Performers -> if (d.performers.any { it.id == e.id }) d else d.copy(performers = d.performers + e)
                Field.Tags -> if (d.tags.any { it.id == e.id }) d else d.copy(tags = d.tags + e)
                Field.Studio -> d.copy(studio = e)
                Field.Gallery -> if (d.galleries.any { it.id == e.id }) d else d.copy(galleries = d.galleries + e)
            }
        }
        rebuild()
        if (field == Field.Gallery) scope.launch {
            // The gallery's people are the likely people in its images.
            val g = runCatching { StashApp.container.repo.gallery(e.id) }.getOrNull() ?: return@launch
            galleryPerformers = g.performers.map { it.entry() }
            rebuild()
        }
    }

    fun remove(field: Field, id: String) {
        _draft.value = _draft.value.let { d ->
            when (field) {
                Field.Performers -> d.copy(performers = d.performers.filter { it.id != id })
                Field.Tags -> d.copy(tags = d.tags.filter { it.id != id })
                Field.Studio -> d.copy(studio = null)
                Field.Gallery -> d.copy(galleries = d.galleries.filter { it.id != id })
            }
        }
        rebuild()
    }

    fun toggle(field: Field, e: NameEntry) {
        if (_draft.value.list(field).any { it.id == e.id }) remove(field, e.id) else add(field, e)
    }

    /** Creates a performer, tag, studio or gallery and adds it. */
    suspend fun create(field: Field, name: String): NameEntry {
        val d = _draft.value
        val e = when (field) {
            Field.Performers -> repo.createPerformer(name)
            Field.Tags -> repo.createTag(name)
            Field.Studio -> repo.createStudio(name)
            Field.Gallery -> repo.createGallery(name, d.performers.map { it.id }, d.studio?.id)
        }
        Catalog.add(field, e)
        add(field, e)
        return e
    }

    fun needs(): Needs = Needs.of(target, _draft.value)

    /** Writes the draft; [organized] true also marks the file(s) as organized. */
    /**
     * Writes the draft; [organized] true also marks the file(s) as organized. Returns the names of
     * picks that were skipped because they no longer exist in Stash (deleted or merged since they
     * were remembered); they are also dropped from the draft, the recent chips and the name cache.
     */
    suspend fun save(organized: Boolean?): List<String> {
        val dropped = dropMissing()
        write(organized)
        return dropped
    }

    private suspend fun dropMissing(): List<String> {
        val d = _draft.value
        val i = initial
        fun added(l: List<NameEntry>, base: List<NameEntry>) = l.map { it.id }.toSet() - base.map { it.id }.toSet()
        val missing = runCatching {
            repo.missingIds(
                tags = added(d.tags, i.tags), performers = added(d.performers, i.performers),
                studios = setOfNotNull(d.studio?.id?.takeIf { it != i.studio?.id }), galleries = added(d.galleries, i.galleries),
            )
        }.getOrElse { return emptyList() } // Can't check (old Stash?): save as before.
        if (missing.isEmpty()) return emptyList()
        val byField = mapOf(Field.Tags to "tags", Field.Performers to "performers", Field.Studio to "studios", Field.Gallery to "galleries")
        val names = mutableListOf<String>()
        for ((field, key) in byField) {
            val gone = missing[key] ?: continue
            names += d.list(field).filter { it.id in gone }.map { it.name }
            recents.forget(field, gone)
            Catalog.forget(field, gone)
            gone.forEach { remove(field, it) }
        }
        return names
    }

    private suspend fun write(organized: Boolean?) {
        val d = _draft.value
        val i = initial
        when (target) {
            is EditTarget.SceneT -> {
                val changed = d != i
                if (!changed && organized == null) return
                repo.updateScene(
                    target.scene.id,
                    performerIds = d.performers.map { it.id }.takeIf { d.performers != i.performers },
                    tagIds = d.tags.map { it.id }.takeIf { d.tags != i.tags },
                    studioId = d.studio?.id, setStudio = d.studio?.id != i.studio?.id,
                    galleryIds = d.galleries.map { it.id }.takeIf { d.galleries != i.galleries },
                    organized = organized,
                )
            }
            is EditTarget.Images -> {
                fun ids(l: List<NameEntry>) = l.map { it.id }.toSet()
                repo.bulkImages(
                    includedIds,
                    addPerformers = ids(d.performers) - ids(i.performers), removePerformers = ids(i.performers) - ids(d.performers),
                    addTags = ids(d.tags) - ids(i.tags), removeTags = ids(i.tags) - ids(d.tags),
                    addGalleries = ids(d.galleries) - ids(i.galleries), removeGalleries = ids(i.galleries) - ids(d.galleries),
                    studioId = d.studio?.id, setStudio = d.studio?.id != i.studio?.id,
                    organized = organized,
                )
            }
        }
    }
}
