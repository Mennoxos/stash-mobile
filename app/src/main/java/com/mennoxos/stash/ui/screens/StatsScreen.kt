package com.mennoxos.stash.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mennoxos.stash.StashApp
import com.mennoxos.stash.data.StatsDashboard
import com.mennoxos.stash.data.StatsOverview
import com.mennoxos.stash.data.StatsRow
import com.mennoxos.stash.ui.components.ActivityColumns
import com.mennoxos.stash.ui.components.ChipScroller
import com.mennoxos.stash.ui.components.EmptyBox
import com.mennoxos.stash.ui.components.ErrorBox
import com.mennoxos.stash.ui.components.Fmt
import com.mennoxos.stash.ui.components.LoadingBox
import com.mennoxos.stash.ui.components.MatteCard
import com.mennoxos.stash.ui.components.MatteChip
import com.mennoxos.stash.ui.components.MatteScaffold
import com.mennoxos.stash.ui.components.SectionHeader
import com.mennoxos.stash.ui.components.ShareBar
import com.mennoxos.stash.ui.components.StashImage
import com.mennoxos.stash.ui.components.StatTile
import com.mennoxos.stash.ui.components.WeekHourGrid
import com.mennoxos.stash.ui.nav.Nav
import com.mennoxos.stash.ui.theme.Matte

private val RANGES = listOf(7 to "7 days", 30 to "30 days", 90 to "90 days", 365 to "12 months", 0 to "All time")

/** Stash Stats dashboard: the plugin's overview, activity, heatmap, leaderboards and history. */
@Composable
fun StatsScreen(nav: Nav) {
    val c = Matte.colors
    val stats = StashApp.container.stats
    var days by remember { mutableIntStateOf(30) }
    var data by remember { mutableStateOf<StatsDashboard?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var available by remember { mutableStateOf(stats.available) }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(days, reload) {
        error = null
        if (available != true) available = runCatching { stats.detect() }.getOrDefault(false)
        if (available == true) {
            runCatching { stats.dashboard(days) }.onSuccess { data = it }.onFailure { error = it.message }
        }
    }
    MatteScaffold("Stats", onBack = { nav.back() }) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when {
                available == false -> EmptyBox(
                    "Install the Stash Stats plugin on your server to see what you watch. The app already records your plays for it.",
                    Icons.Outlined.Insights,
                )
                error != null && data == null -> ErrorBox(error!!, { reload++ })
                data == null -> LoadingBox()
                else -> {
                    val d = data!!
                    LazyColumn(contentPadding = PaddingValues(bottom = 32.dp)) {
                        item {
                            ChipScroller(Modifier.padding(vertical = 6.dp)) {
                                RANGES.forEach { (v, l) -> MatteChip(l, selected = days == v, onClick = { days = v }) }
                            }
                        }
                        item { Overview(d.overview, d.previous) }
                        if (d.series.isNotEmpty()) {
                            item { SectionHeader("Activity") }
                            item { ActivityColumns(d.series, Modifier.padding(horizontal = 16.dp)) }
                        }
                        if (d.grid.isNotEmpty()) {
                            item { SectionHeader("When you watch") }
                            item { WeekHourGrid(d.grid, Modifier.padding(horizontal = 16.dp)) }
                        }
                        board("Top performers", d.performers, round = true) { nav.performer(it) }
                        board("Top scenes", d.scenes, wide = true) { nav.scene(it) }
                        board("Top tags", d.tags) { nav.tag(it) }
                        board("Top studios", d.studios) { nav.studio(it) }
                        if (d.history.isNotEmpty()) {
                            item { SectionHeader("Recent sessions") }
                            items(d.history, key = { it.id }) { h ->
                                Row(Modifier.fillMaxWidth().clickable { if (h.kind == "scene") nav.scene(h.item) }.padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.width(96.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(4.dp))) { StashImage(h.image, Modifier.fillMaxSize()) }
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(h.title ?: "#${h.item}", color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 14.sp)
                                        Text(listOfNotNull(Fmt.ago(h.start) + " ago", Fmt.longDuration(h.secs), h.coverage?.let { "${(it * 100).toInt()}%" }, h.device).joinToString(" · "),
                                            color = c.muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    if (h.plays > 1) Text("${h.plays}×", color = c.accent, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun delta(cur: Double, prev: Double?): Pair<String, Boolean>? {
    if (prev == null || prev <= 0) return null
    val pct = ((cur - prev) / prev * 100).toInt()
    return (if (pct >= 0) "+$pct%" else "$pct%") to (pct >= 0)
}

@Composable
private fun Overview(o: StatsOverview, prev: StatsOverview?) {
    val c = Matte.colors
    val tiles = listOf(
        Triple(Fmt.longDuration(o.secs), "Time watched", delta(o.secs, prev?.secs)),
        Triple(o.sessions.toString(), "Sessions", delta(o.sessions.toDouble(), prev?.sessions?.toDouble())),
        Triple(o.scenes.toString(), "Scenes", delta(o.scenes.toDouble(), prev?.scenes?.toDouble())),
        Triple(o.days.toString(), "Active days", null),
        Triple("${o.streak.current}d", "Streak (best ${o.streak.longest})", null),
        Triple(o.avg_coverage?.let { "${(it * 100).toInt()}%" } ?: "–", "Avg watched", null),
        Triple(o.marks.toString(), "O", delta(o.marks.toDouble(), prev?.marks?.toDouble())),
        Triple(o.avg_scene_secs?.let { Fmt.longDuration(it) } ?: "–", "Avg session", null),
    )
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        tiles.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (v, l, d) -> StatTile(v, l, Modifier.weight(1f), sub = d?.first?.let { "$it vs previous" }, subColor = if (d?.second == true) c.good else c.like) }
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.board(title: String, rows: List<StatsRow>, round: Boolean = false, wide: Boolean = false, open: (String) -> Unit) {
    if (rows.isEmpty()) return
    item { SectionHeader(title) }
    item {
        val c = Matte.colors
        val max = rows.maxOf { it.secs }.coerceAtLeast(1.0)
        if (round || wide) {
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(rows, key = { it.id }) { r ->
                    MatteCard(Modifier.width(if (wide) 200.dp else 120.dp), onClick = { open(r.id) }) {
                        Column {
                            Box(Modifier.fillMaxWidth().aspectRatio(if (wide) 16f / 9f else 3f / 4f)) { StashImage(r.image, Modifier.fillMaxSize()) }
                            Column(Modifier.padding(8.dp)) {
                                Text(r.name ?: "#${r.id}", color = c.textStrong, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${Fmt.longDuration(r.secs)} · ${r.sessions}×", color = c.muted, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        } else {
            Column(Modifier.padding(horizontal = 16.dp)) {
                rows.forEach { r ->
                    Column(Modifier.fillMaxWidth().clickable { open(r.id) }.padding(vertical = 6.dp)) {
                        Row {
                            Text(r.name ?: "#${r.id}", color = c.text, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(Fmt.longDuration(r.secs), color = c.muted, fontSize = 12.sp)
                        }
                        Spacer(Modifier.height(4.dp))
                        ShareBar((r.secs / max).toFloat(), Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
}
