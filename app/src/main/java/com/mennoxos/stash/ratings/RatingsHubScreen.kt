package com.mennoxos.stash.ratings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mennoxos.stash.StashApp
import com.mennoxos.stash.ui.components.MatteScaffold
import com.mennoxos.stash.ui.components.StashImage
import com.mennoxos.stash.ui.components.appear
import com.mennoxos.stash.ui.components.pressable
import com.mennoxos.stash.ui.nav.Nav
import com.mennoxos.stash.ui.theme.Matte
import kotlin.math.roundToInt

private enum class HubTab(val label: String) { Elo("VS ranking"), Score("Top rated"), Stats("Stats") }

/** Ratings and VS: rankings by Elo, by category score, and the shared match stats. */
@Composable
fun RatingsHubScreen(nav: Nav, startKind: RKind) {
    val c = Matte.colors
    val repo = StashApp.container.ratings
    var kind by rememberSaveable { mutableStateOf(startKind) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var rows by remember { mutableStateOf<List<VsEntry>?>(null) }
    var summary by remember { mutableStateOf<VsSummary?>(null) }
    var cfg by remember { mutableStateOf(repo.config.value ?: RatingsConfig()) }
    var error by remember { mutableStateOf<String?>(null) }
    val t = HubTab.entries[tab]

    LaunchedEffect(kind, tab) {
        rows = null; summary = null; error = null
        runCatching { cfg = repo.loadConfig() }
        runCatching {
            when (t) {
                HubTab.Elo -> rows = repo.eloBoard(kind)
                HubTab.Score -> rows = repo.scoreBoard(kind)
                HubTab.Stats -> summary = VsSummary.of(repo.loadLog(), kind)
            }
        }.onFailure { error = it.message }
    }

    MatteScaffold("Ratings", onBack = { nav.back() }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp)) {
            item {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
                        .background(Brush.linearGradient(listOf(c.star.copy(alpha = 0.32f), c.accent.copy(alpha = 0.18f), c.surface)))
                        .pressable({ nav.vs(kind.key) }, pressedScale = 0.97f).padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("VS mode", color = c.textStrong, fontSize = 24.sp, fontWeight = FontWeight.Black)
                        Text("Ranked, winner stays or a tournament. Picks sync with the web.", color = c.text, style = MaterialTheme.typography.bodySmall)
                    }
                    Box(Modifier.size(52.dp).clip(CircleShape).background(c.star), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.PlayArrow, "Play VS", tint = Color(0xFF1A1408), modifier = Modifier.size(30.dp))
                    }
                }
            }
            item {
                Column(Modifier.padding(vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Segmented(RKind.entries.map { it.plural }, RKind.entries.indexOf(kind)) { kind = RKind.entries[it] }
                    Segmented(HubTab.entries.map { it.label }, tab) { tab = it }
                }
            }
            error?.let { e -> item { Text(e, color = c.like, modifier = Modifier.padding(vertical = 12.dp)) } }
            when (t) {
                HubTab.Elo, HubTab.Score -> {
                    val list = rows
                    if (list == null && error == null) item { Text("Loading…", color = c.muted, modifier = Modifier.padding(vertical = 24.dp)) }
                    else if (list != null && list.isEmpty()) item {
                        Text(
                            if (t == HubTab.Elo) "Nobody is ranked yet. Play a few VS matches." else "Nothing rated yet. Open a ${kind.label.lowercase()} and rate its categories.",
                            color = c.muted, modifier = Modifier.padding(vertical = 24.dp),
                        )
                    }
                    else if (list != null) itemsIndexed(list, key = { _, e -> e.id }) { i, e ->
                        Box(Modifier.appear(i)) { RankRow(i + 1, e, t, cfg) { if (kind == RKind.Scene) nav.scene(e.id) else nav.performer(e.id) } }
                    }
                }
                HubTab.Stats -> {
                    val s = summary
                    if (s == null && error == null) item { Text("Loading…", color = c.muted, modifier = Modifier.padding(vertical = 24.dp)) }
                    else if (s != null) item { StatsBlock(s, kind, nav) }
                }
            }
        }
    }
}

@Composable
private fun RankRow(rank: Int, e: VsEntry, tab: HubTab, cfg: RatingsConfig, onClick: () -> Unit) {
    val c = Matte.colors
    val medal = when (rank) { 1 -> c.star; 2 -> Color(0xFFC3C7CF); 3 -> Color(0xFFC49A7A); else -> c.muted }
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(16.dp)).background(c.surface)
            .pressable(onClick, pressedScale = 0.98f).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("$rank", color = medal, fontWeight = FontWeight.Black, fontSize = 18.sp, modifier = Modifier.width(34.dp))
        StashImage(e.image, Modifier.size(if (e.kind == RKind.Scene) 72.dp else 44.dp, 48.dp).clip(RoundedCornerShape(10.dp)))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(e.name, color = c.textStrong, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val st = e.stats
            val sub = if (tab == HubTab.Elo) buildString {
                append("${st.wins}–${st.losses}"); if (st.draws > 0) append("–${st.draws}")
                st.winRate?.let { append(" · ${(it * 100).roundToInt()}%") }
                if (st.bestStreak > 1) append(" · streak ${st.bestStreak}")
            } else (if (st.ranked) "${st.elo.roundToInt()} Elo" else e.sub)
            Text(sub, color = c.muted, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (e.stats.titles > 0 && tab == HubTab.Elo) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 8.dp)) {
                Icon(Icons.Rounded.EmojiEvents, null, tint = c.star, modifier = Modifier.size(16.dp))
                Text("${e.stats.titles}", color = c.star, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
        }
        Text(
            if (tab == HubTab.Elo) "${e.stats.elo.roundToInt()}" else cfg.format(e.score),
            color = if (tab == HubTab.Elo) c.textStrong else tierColor(e.score), fontWeight = FontWeight.Black, fontSize = 18.sp,
        )
    }
}

@Composable
private fun StatsBlock(s: VsSummary, kind: RKind, nav: Nav) {
    val c = Matte.colors
    fun open(id: String?) { if (id == null) return; if (kind == RKind.Scene) nav.scene(id) else nav.performer(id) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Tile("${s.total}", "matches", Modifier.weight(1f))
            Tile("${s.today}", "today", Modifier.weight(1f))
            Tile(s.bestRun?.streak?.toString() ?: "–", "best run", Modifier.weight(1f))
        }
        Card("Recent matches") {
            if (s.recent.isEmpty()) Muted("No matches yet.")
            s.recent.take(12).forEach { m ->
                MatchLine(m.an ?: "#${m.a}", m.bn ?: "#${m.b}", m.w, if (m.src == "app") "phone" else "web", { open(m.a) }, { open(m.b) })
            }
        }
        Card("Biggest upsets") {
            if (s.upsets.isEmpty()) Muted("No upsets yet.")
            s.upsets.forEach { u ->
                val m = u.m
                val (w, l) = if (m.w == "a") (m.an to m.bn) else (m.bn to m.an)
                Line("${w ?: "?"} beat ${l ?: "?"}", "${u.gap.roundToInt()} Elo higher")
            }
        }
        Card("Rivalries") {
            if (s.rivalries.isEmpty()) Muted("Pairs that meet twice or more show up here.")
            s.rivalries.forEach { r -> Line("${r.an} ${r.aw} – ${r.bw} ${r.bn}", "${r.n} meetings") }
        }
        Card("Tournament champions") {
            if (s.champions.isEmpty()) Muted("No tournaments played yet.")
            s.champions.forEach { ch -> Line(ch.cn ?: "#${ch.champ}", "won a ${ch.size}-entry tournament") }
        }
    }
}

@Composable
private fun Tile(value: String, label: String, modifier: Modifier) {
    val c = Matte.colors
    Column(modifier.clip(RoundedCornerShape(18.dp)).background(c.surface).padding(14.dp)) {
        Text(value, color = c.textStrong, fontSize = 24.sp, fontWeight = FontWeight.Black)
        Text(label, color = c.muted, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun Card(title: String, content: @Composable () -> Unit) {
    val c = Matte.colors
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(c.surface).padding(14.dp)) {
        Text(title.uppercase(), color = c.muted, fontSize = 11.sp, letterSpacing = 1.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        content()
    }
}

@Composable private fun Muted(t: String) = Text(t, color = Matte.colors.muted, style = MaterialTheme.typography.bodySmall)

@Composable
private fun Line(main: String, side: String) {
    val c = Matte.colors
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(main, color = c.text, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(side, color = c.muted, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun MatchLine(a: String, b: String, w: String?, src: String, onA: () -> Unit, onB: () -> Unit) {
    val c = Matte.colors
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(a, color = if (w == "a") c.good else c.text, fontWeight = if (w == "a") FontWeight.Bold else FontWeight.Normal,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false).pressable(onA))
        Text(if (w == "d") "  draw  " else "  vs  ", color = c.muted, fontSize = 12.sp)
        Text(b, color = if (w == "b") c.good else c.text, fontWeight = if (w == "b") FontWeight.Bold else FontWeight.Normal,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false).pressable(onB))
        Spacer(Modifier.weight(0.01f))
        Text(src, color = c.muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(start = 8.dp))
    }
}
