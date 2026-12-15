package com.mennoxos.stash.ratings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mennoxos.stash.StashApp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.random.Random

enum class Phase { Setup, Loading, Playing, Champion, Error }

/** What just happened, shown for a moment before the next pair comes in. */
data class LastPick(val w: Winner, val da: Double? = null, val db: Double? = null)

data class Bracket(val rounds: List<List<Pair<VsEntry, VsEntry>>>, val idx: Int, val winners: List<VsEntry>, val size: Int) {
    val round get() = rounds.last()
    val roundName: String get() {
        val left = round.size * 2
        return when (left) { 2 -> "Final"; 4 -> "Semifinal"; 8 -> "Quarterfinal"; else -> "Round of $left" }
    }
}

data class VsUi(
    val kind: RKind = RKind.Performer,
    val mode: VsMode = VsMode.Ranked,
    val pool: Pool = Pool.All,
    val size: Int = 8,
    val phase: Phase = Phase.Setup,
    val pair: Pair<VsEntry, VsEntry>? = null,
    val round: Int = 0,
    val busy: Boolean = false,
    val last: LastPick? = null,
    val champ: String? = null,
    val streak: Int = 0,
    val best: Pair<String, Int>? = null,
    val matches: Int = 0,
    val bracket: Bracket? = null,
    val champion: VsEntry? = null,
    val error: String? = null,
)

/**
 * One VS session: Ranked, Winner stays or Tournament, with the same rules as the web arena.
 * Every pick is written to Stash right away (Elo and stats in custom fields, the match in the shared log).
 */
class VsViewModel : ViewModel() {
    private val repo = StashApp.container.ratings
    private val rnd = Random(System.nanoTime())
    private val _ui = MutableStateFlow(VsUi())
    val ui: StateFlow<VsUi> = _ui

    private var poolList: MutableList<VsEntry> = mutableListOf()
    private val recent = ArrayList<String>()
    private val faced = ArrayList<String>()
    private var run: String = ""
    private var focus: String? = null
    private var started = false

    /** First open: kind and an optional performer or scene to start with. */
    fun init(kind: RKind, focusId: String?) {
        if (started) return
        started = true
        _ui.update { it.copy(kind = kind) }
        if (focusId != null) { focus = focusId; start() }
    }

    fun setKind(k: RKind) { if (_ui.value.kind != k) { endSession(); _ui.update { it.copy(kind = k, pool = Pool.All) } } }
    fun setMode(m: VsMode) = _ui.update { it.copy(mode = m) }
    fun setPool(p: Pool) = _ui.update { it.copy(pool = p) }
    fun setSize(n: Int) = _ui.update { it.copy(size = n) }

    fun start() {
        val s = _ui.value
        run = java.lang.Long.toString(System.currentTimeMillis(), 36)
        recent.clear(); faced.clear()
        _ui.update { it.copy(phase = Phase.Loading, pair = null, last = null, champ = null, streak = 0, best = null, matches = 0, bracket = null, champion = null, error = null, busy = false) }
        viewModelScope.launch {
            try {
                val list = repo.pool(s.kind, s.pool, if (s.mode == VsMode.Tournament) 200 else 300).toMutableList()
                focus?.let { f ->
                    if (list.none { it.id == f }) runCatching { repo.get(s.kind, f) }.getOrNull()?.let { e ->
                        list += VsEntry(e.id, s.kind, e.name, e.image, stats = e.r.vs, score = e.r.score, rating100 = e.rating100)
                    }
                }
                poolList = list
                begin()
            } catch (e: Exception) {
                _ui.update { it.copy(phase = Phase.Error, error = e.message ?: "Couldn't load the pool") }
            }
        }
    }

    private fun byId(id: String?) = poolList.firstOrNull { it.id == id }

    private fun begin() {
        val s = _ui.value
        val noun = s.kind.plural.lowercase()
        if (poolList.size < 2) { fail("Not enough $noun in this pool. Pick a wider one."); return }
        when (s.mode) {
            VsMode.Tournament -> {
                if (poolList.size < 4) { fail("A tournament needs at least 4 $noun."); return }
                val entrants = poolList.shuffled(rnd).take(minOf(s.size, poolList.size))
                val first = Elo.seedBracket(entrants) { it.stats }
                val br = Bracket(listOf(first), 0, emptyList(), first.size * 2)
                _ui.update { it.copy(phase = Phase.Playing, bracket = br, pair = first[0], round = it.round + 1) }
            }
            VsMode.WinnerStays -> {
                val a = byId(focus) ?: poolList[rnd.nextInt(poolList.size)]
                val b = Elo.pickChallenger(poolList, { it.id }, a.id, emptyList(), rnd)!!
                _ui.update { it.copy(phase = Phase.Playing, pair = a to b, round = it.round + 1) }
            }
            VsMode.Ranked -> { _ui.update { it.copy(phase = Phase.Playing) }; nextRanked() }
        }
        focus = null
    }

    private fun fail(msg: String) = _ui.update { it.copy(phase = Phase.Error, error = msg) }

    private fun nextRanked() {
        val f = byId(focus)
        val pair = if (f != null) {
            val near = poolList.filter { it.id != f.id }.sortedBy { kotlin.math.abs(it.stats.elo - f.stats.elo) }.take(5)
            val o = near[rnd.nextInt(near.size)]
            if (rnd.nextBoolean()) f to o else o to f
        } else Elo.pickRanked(poolList, { it.stats }, { it.id }, recent.takeLast(40), rnd)
        focus = null
        _ui.update { it.copy(pair = pair, round = it.round + 1, last = null) }
    }

    fun pick(w: Winner) {
        val s = _ui.value
        val (a, b) = s.pair ?: return
        if (s.busy || (w == Winner.Draw && s.mode == VsMode.Tournament)) return
        val winner = when (w) { Winner.A -> a; Winner.B -> b; Winner.Draw -> null }
        val streak = if (s.mode == VsMode.WinnerStays && winner != null) (if (s.champ == winner.id) s.streak + 1 else 1) else 0
        _ui.update { it.copy(busy = true, last = LastPick(w)) }
        viewModelScope.launch {
            try {
                val res = repo.recordMatch(s.kind, a.id, b.id, w, s.mode, run, streak)
                val na = a.copy(stats = res.a); val nb = b.copy(stats = res.b)
                replace(na); replace(nb)
                recent += Elo.pairKey(a.id, b.id)
                _ui.update { it.copy(pair = na to nb, matches = it.matches + 1, last = LastPick(w, res.a.elo - a.stats.elo, res.b.elo - b.stats.elo)) }
                // let the result show for a moment (wall-clock pause off the main thread)
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { delay(820) }
                advance(w, streak, na, nb)
            } catch (e: Exception) {
                _ui.update { it.copy(last = null, error = "Couldn't save the match: ${e.message}") }
            } finally {
                _ui.update { it.copy(busy = false) }
            }
        }
    }

    private fun replace(e: VsEntry) {
        val i = poolList.indexOfFirst { it.id == e.id }
        if (i >= 0) poolList[i] = e
    }

    private fun advance(w: Winner, streak: Int, a: VsEntry, b: VsEntry) {
        val s = _ui.value
        when (s.mode) {
            VsMode.Ranked -> nextRanked()
            VsMode.WinnerStays -> {
                val winner = when (w) { Winner.A -> a; Winner.B -> b; Winner.Draw -> null }
                if (winner != null && s.champ != null && winner.id != s.champ) endReign()
                val champ = winner ?: byId(s.champ) ?: a
                val newStreak = if (winner != null) streak else s.streak
                val best = if (s.best == null || newStreak > s.best.second) champ.name to newStreak else s.best
                faced += if (a.id == champ.id) b.id else a.id
                val ch = Elo.pickChallenger(poolList, { it.id }, champ.id, faced, rnd) ?: return
                // the champion keeps its place on screen, the challenger takes the other
                val pair = if (a.id == champ.id) champ to ch else ch to champ
                _ui.update { it.copy(champ = champ.id, streak = newStreak, best = best, pair = pair, round = it.round + 1, last = null) }
            }
            VsMode.Tournament -> {
                val br = s.bracket ?: return
                val winner = if (w == Winner.A) a else b
                val winners = br.winners + winner
                val idx = br.idx + 1
                if (idx < br.round.size) {
                    _ui.update { it.copy(bracket = br.copy(idx = idx, winners = winners), pair = br.round[idx], round = it.round + 1, last = null) }
                    return
                }
                val next = Elo.nextRound(winners)
                if (next.isEmpty()) {
                    val champ = winners[0]
                    _ui.update { it.copy(phase = Phase.Champion, champion = champ.copy(stats = champ.stats.copy(titles = champ.stats.titles + 1)), pair = null, last = null) }
                    viewModelScope.launch { runCatching { repo.recordRun(s.kind, VsMode.Tournament, run, champ, size = br.size, matches = s.matches + 1) } }
                    return
                }
                _ui.update { it.copy(bracket = br.copy(rounds = br.rounds + listOf(next), idx = 0, winners = emptyList()), pair = next[0], round = it.round + 1, last = null) }
            }
        }
    }

    fun skip() {
        val s = _ui.value
        val (a, b) = s.pair ?: return
        if (s.busy) return
        when (s.mode) {
            VsMode.Ranked -> { recent += Elo.pairKey(a.id, b.id); nextRanked() }
            VsMode.WinnerStays -> {
                val champ = byId(s.champ)
                if (champ != null) {
                    val other = if (a.id == champ.id) b else a
                    faced += other.id
                    val ch = Elo.pickChallenger(poolList, { it.id }, champ.id, faced, rnd) ?: return
                    _ui.update { it.copy(pair = if (a.id == champ.id) champ to ch else ch to champ, round = it.round + 1, last = null) }
                } else {
                    val ch = Elo.pickChallenger(poolList, { it.id }, a.id, listOf(b.id), rnd) ?: return
                    _ui.update { it.copy(pair = a to ch, round = it.round + 1, last = null) }
                }
            }
            VsMode.Tournament -> {}
        }
    }

    private fun endReign() {
        val s = _ui.value
        val champ = byId(s.champ) ?: return
        if (s.mode == VsMode.WinnerStays && s.streak >= 2) {
            viewModelScope.launch { runCatching { repo.recordRun(s.kind, VsMode.WinnerStays, run, champ, streak = s.streak) } }
        }
    }

    fun endSession() {
        endReign()
        _ui.update { it.copy(phase = Phase.Setup, pair = null, last = null, champ = null, streak = 0, bracket = null, champion = null, error = null, busy = false) }
        viewModelScope.launch { runCatching { repo.flushLog() } }
    }

    fun dismissError() = _ui.update { it.copy(error = null) }

    override fun onCleared() {
        endReign()
        StashApp.container.scope.launch { runCatching { repo.flushLog() } }
    }
}
