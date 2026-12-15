package com.mennoxos.stash.organize

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mennoxos.stash.StashApp
import com.mennoxos.stash.data.EditRepository
import com.mennoxos.stash.data.NameEntry
import com.mennoxos.stash.data.OrgImageItem
import com.mennoxos.stash.data.OrgQueue
import com.mennoxos.stash.player.StashPlayer
import com.mennoxos.stash.player.StreamChoice
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

enum class OrgKind { Scenes, Images }

/** How a card left the deck, for the stamp, the undo and the counters. */
enum class Verdict { Done, Later, Flag }

private const val BATCH_MAX = 48
const val FLAG_TAG = "Marked for deletion"

/**
 * The organizer's queue: unorganized scenes one by one, and unorganized images in folder batches.
 * The top card has an [EditSession]; swiping right saves it and marks it organized, left keeps it
 * for later, up flags it for deletion (a tag, nothing is deleted).
 */
class OrganizeViewModel(app: Application) : AndroidViewModel(app) {
    private val c = StashApp.container
    private val repo: EditRepository = c.edit
    val recents = Recents(app)

    val kind = MutableStateFlow(OrgKind.Scenes)
    val queue = MutableStateFlow(OrgQueue.Unorganized)
    val deck = MutableStateFlow<List<EditTarget>>(emptyList())
    val session = MutableStateFlow<EditSession?>(null)
    val remaining = MutableStateFlow<Int?>(null)
    val doneToday = MutableStateFlow(recents.doneToday())
    val loading = MutableStateFlow(true)
    val error = MutableStateFlow<String?>(null)
    val ended = MutableStateFlow(false)
    /** Short messages: "Add a performer first", "Saved", errors. */
    val toast = MutableSharedFlow<String>(extraBufferCapacity = 4)
    /** Ticks when a card should shake because something is missing. */
    val shake = MutableStateFlow(0)

    private data class Undo(val session: EditSession, val verdict: Verdict, val ids: List<String>) { val target get() = session.target }
    /** Editors of cards sent to the back with "Later", so their chips are still there when they return. */
    private val parked = HashMap<String, EditSession>()
    private val undoStack = ArrayDeque<Undo>()
    val canUndo = MutableStateFlow(false)

    /** Keys already shown this session (done, skipped or flagged): refetches skip them. */
    private val seen = HashSet<String>()
    private val seenImages = HashSet<String>()
    private var nextPage = 1
    private var loadJob: Job? = null

    /** Muted, looping preview of the top scene card. */
    val preview = StashPlayer(app, source = "organize").apply { reportPlayback = false }

    init {
        // Fresh names each time the organizer opens: tags or performers may have been deleted or merged on the web.
        viewModelScope.launch { Catalog.clear() }
        reload()
    }

    fun setKind(k: OrgKind) {
        if (kind.value == k) return
        kind.value = k
        if (k == OrgKind.Scenes && queue.value == OrgQueue.NoGallery) queue.value = OrgQueue.Unorganized
        reload()
    }

    fun setQueue(q: OrgQueue) {
        if (queue.value == q) return
        queue.value = q
        reload()
    }

    fun reload() {
        loadJob?.cancel()
        seen.clear(); seenImages.clear(); nextPage = 1
        deck.value = emptyList(); session.value = null; remaining.value = null; ended.value = false; error.value = null
        undoStack.clear(); canUndo.value = false
        loading.value = true
        loadJob = viewModelScope.launch {
            launch { refreshCount() }
            fill()
            loading.value = false
        }
    }

    /**
     * Picks up changes made outside the app (say, scenes set back to unorganized in Stash's web UI)
     * without losing the card in hand: the queue is read again from the first page, files already
     * shown are skipped, and anything new joins the back of the deck. An empty deck simply reloads.
     */
    fun refresh() {
        if (loadJob?.isActive == true) return
        if (deck.value.isEmpty()) { reload(); return }
        nextPage = 1; ended.value = false; error.value = null
        loadJob = viewModelScope.launch {
            launch { refreshCount() }
            fill()
        }
    }

    private suspend fun refreshCount() {
        remaining.value = runCatching {
            if (kind.value == OrgKind.Scenes) repo.sceneCount(queue.value) else repo.imageCount(queue.value)
        }.getOrNull()
    }

    /** Tops the deck up to a few cards, walking pages and skipping what was already shown. */
    private suspend fun fill() {
        var guard = 0
        while (deck.value.size < 6 && !ended.value && guard++ < 8) {
            try {
                val added = if (kind.value == OrgKind.Scenes) loadScenes() else loadImages()
                if (added == 0 && ended.value) break
            } catch (e: Exception) {
                error.value = e.message ?: "Couldn't load files"
                break
            }
        }
        ensureSession()
    }

    private suspend fun loadScenes(): Int {
        val page = repo.sceneQueue(queue.value, nextPage, 40)
        if (page.items.isEmpty()) { ended.value = true; return 0 }
        nextPage++
        val fresh = page.items.filter { seen.add("scene:${it.id}") }.map { EditTarget.SceneT(it) }
        deck.value = deck.value + fresh
        return fresh.size
    }

    private suspend fun loadImages(): Int {
        val page = repo.imageQueue(queue.value, nextPage, 240)
        if (page.items.isEmpty()) { ended.value = true; return 0 }
        nextPage++
        val fresh = page.items.filter { seenImages.add(it.id) }
        if (fresh.isEmpty()) return 0
        val batches = batches(fresh)
        val cur = deck.value.toMutableList()
        // A folder cut by the page boundary joins the batch already waiting (but never the top card).
        val last = cur.lastOrNull() as? EditTarget.Images
        val rest = if (last != null && cur.size > 1 && batches.first().folder == last.folder && last.images.size + batches.first().images.size <= BATCH_MAX) {
            cur[cur.lastIndex] = last.copy(images = last.images + batches.first().images)
            batches.drop(1)
        } else batches
        deck.value = cur + rest
        return rest.size + 1
    }

    private fun batches(images: List<OrgImageItem>): List<EditTarget.Images> =
        images.groupBy { Suggest.folderOf(it.path) }.flatMap { (folder, list) ->
            list.chunked(BATCH_MAX).map { EditTarget.Images(folder, it) }
        }

    private fun ensureSession() {
        val top = deck.value.firstOrNull()
        if (session.value?.target?.key == top?.key) return
        session.value = top?.let { parked.remove(it.key) ?: EditSession(it, viewModelScope, repo, recents) }
        loadPreview(top)
    }

    private fun loadPreview(top: EditTarget?) {
        val s = (top as? EditTarget.SceneT)?.scene
        val url = s?.paths?.preview?.let { c.client.resolve(it) }
        if (url != null) {
            preview.loadClip("preview:${s.id}", listOf(StreamChoice(url, "Preview", "video/mp4", true)), play = true)
            preview.setMuted(true)
            preview.setLooping(true)
        } else preview.pause()
    }

    /**
     * Tries to finish the top card. Returns false (and shakes the card) when it still needs a
     * performer or gallery, so the deck springs it back.
     */
    fun canFinish(verdict: Verdict): Boolean {
        if (verdict != Verdict.Done) return true
        val s = session.value ?: return false
        val need = s.needs()
        if (need.blocking) {
            shake.value++
            need.missingLabel?.let { toast.tryEmit(it) }
            return false
        }
        if (s.target is EditTarget.Images && s.includedIds.isEmpty()) {
            toast.tryEmit("Every image in this batch is unticked")
            return false
        }
        return true
    }

    fun finish(verdict: Verdict) {
        val s = session.value ?: return
        val target = s.target
        val ids = when (target) {
            is EditTarget.SceneT -> listOf(target.scene.id)
            is EditTarget.Images -> s.includedIds
        }
        deck.value = deck.value.drop(1).let { if (verdict == Verdict.Later) it + target else it }
        if (verdict == Verdict.Later) parked[target.key] = s
        session.value = null
        ensureSession()
        undoStack.addLast(Undo(s, verdict, ids)); while (undoStack.size > 20) undoStack.removeFirst()
        canUndo.value = true
        if (verdict == Verdict.Done) {
            doneToday.value = recents.addDone(ids.size)
            remaining.value = remaining.value?.let { (it - ids.size).coerceAtLeast(0) }
        }
        viewModelScope.launch {
            try {
                when (verdict) {
                    Verdict.Done -> skipped(s.save(organized = true))
                    Verdict.Later -> if (s.dirty) skipped(s.save(organized = null))
                    Verdict.Flag -> {
                        if (s.dirty) skipped(s.save(organized = null))
                        flag(target, ids, add = true)
                    }
                }
            } catch (e: Exception) {
                toast.tryEmit("Couldn't save: ${e.message ?: "error"}")
            }
            if (deck.value.size < 4 && !ended.value) fill()
        }
    }

    private fun skipped(names: List<String>) {
        if (names.isNotEmpty()) toast.tryEmit("Saved without " + names.joinToString(", ") { "“$it”" } + ": no longer in Stash")
    }

    private suspend fun flag(target: EditTarget, ids: List<String>, add: Boolean) {
        val tag = repo.ensureTag(FLAG_TAG)
        when (target) {
            // ADD / REMOVE just this tag, so tags picked in the editor (or on the web) are left alone.
            is EditTarget.SceneT -> repo.sceneTag(target.scene.id, tag.id, add)
            is EditTarget.Images -> repo.bulkImages(ids, addTags = if (add) setOf(tag.id) else emptySet(), removeTags = if (add) emptySet() else setOf(tag.id))
        }
        if (add) toast.tryEmit(if (ids.size > 1) "${ids.size} images marked for deletion" else "Marked for deletion")
    }

    fun undo() {
        val u = undoStack.removeLastOrNull() ?: return
        canUndo.value = undoStack.isNotEmpty()
        // Back on top of the deck, with a fresh editor (the server copy is reloaded below).
        deck.value = listOf(u.target) + deck.value.filter { it.key != u.target.key }
        parked.remove(u.target.key)
        session.value = u.session
        loadPreview(u.target)
        if (u.verdict == Verdict.Done) {
            doneToday.value = recents.addDone(-u.ids.size)
            remaining.value = remaining.value?.let { it + u.ids.size }
        }
        viewModelScope.launch {
            runCatching {
                when (u.verdict) {
                    Verdict.Done -> when (val t = u.target) {
                        is EditTarget.SceneT -> repo.setSceneOrganized(t.scene.id, false)
                        is EditTarget.Images -> repo.bulkImages(u.ids, organized = false)
                    }
                    Verdict.Flag -> flag(u.target, u.ids, add = false)
                    Verdict.Later -> Unit
                }
            }.onFailure { toast.tryEmit("Couldn't undo: ${it.message}") }
        }
    }

    fun pickFor(field: Field, e: NameEntry) { session.value?.toggle(field, e) }

    override fun onCleared() {
        preview.release()
    }
}
