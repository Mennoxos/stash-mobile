package com.mennoxos.stash.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mennoxos.stash.StashApp
import com.mennoxos.stash.data.LibraryStats
import com.mennoxos.stash.data.ListQuery
import com.mennoxos.stash.data.Scene
import com.mennoxos.stash.ui.components.Avatar
import com.mennoxos.stash.ui.components.ErrorBox
import com.mennoxos.stash.ui.components.Fmt
import com.mennoxos.stash.ui.components.LoadingBox
import com.mennoxos.stash.ui.components.MatteScaffold
import com.mennoxos.stash.ui.components.SceneRowCard
import com.mennoxos.stash.ui.components.SectionHeader
import com.mennoxos.stash.ui.components.appear
import com.mennoxos.stash.ui.components.pressable
import com.mennoxos.stash.ui.nav.Nav
import com.mennoxos.stash.ui.theme.Matte
import com.mennoxos.stash.ui.theme.Motion
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** One person, studio or tag ranked by how much of it you watched. */
data class Ranked(val id: String, val name: String, val image: String?, val seconds: Double, val plays: Int)

data class Insights(
    val stats: LibraryStats,
    val mostPlayed: List<Scene>,
    val mostO: List<Scene>,
    val performers: List<Ranked>,
    val studios: List<Ranked>,
    val tags: List<Ranked>,
)

/** Ranks what appears in [scenes] by the watch time (and plays) of the scenes it is in. */
internal fun <K> rank(scenes: List<Scene>, keys: (Scene) -> List<K>, id: (K) -> String, name: (K) -> String, image: (K) -> String?): List<Ranked> {
    val acc = linkedMapOf<String, Ranked>()
    scenes.forEach { s ->
        val secs = s.play_duration ?: ((s.play_count ?: 0) * s.duration)
        val plays = s.play_count ?: 0
        if (plays <= 0 && secs <= 0) return@forEach
        keys(s).forEach { k ->
            val prev = acc[id(k)]
            acc[id(k)] = Ranked(id(k), name(k), image(k), (prev?.seconds ?: 0.0) + secs, (prev?.plays ?: 0) + plays)
        }
    }
    return acc.values.sortedWith(compareByDescending<Ranked> { it.seconds }.thenByDescending { it.plays }).take(8)
}

class InsightsViewModel : ViewModel() {
    val state = MutableStateFlow<Insights?>(null)
    val error = MutableStateFlow<String?>(null)
    init { load() }

    fun load() {
        error.value = null
        viewModelScope.launch {
            try {
                val r = StashApp.container.repo
                val stats = async { r.stats() }
                // The most played 200 scenes carry nearly all of the watch time; ranking them is one query.
                val played = async { r.findScenes(ListQuery(sort = "play_count"), 1, 200).items.filter { (it.play_count ?: 0) > 0 } }
                val os = async { r.findScenes(ListQuery(sort = "o_counter"), 1, 15).items.filter { (it.o_counter ?: 0) > 0 } }
                val p = played.await()
                val st = stats.await()
                // Older servers report no total watch time; the most played scenes are a close floor.
                val watched = p.sumOf { it.play_duration ?: ((it.play_count ?: 0) * it.duration) }
                state.value = Insights(
                    stats = if (st.total_play_duration > 0) st else st.copy(total_play_duration = watched),
                    mostPlayed = p.take(15),
                    mostO = os.await(),
                    performers = rank(p, { it.performers }, { it.id }, { it.name }, { it.image_path }),
                    studios = rank(p, { listOfNotNull(it.studio) }, { it.id }, { it.name }, { it.image_path }),
                    tags = rank(p, { it.tags }, { it.id }, { it.name }, { null }),
                )
            } catch (e: Exception) {
                error.value = e.message ?: "Couldn't load your stats"
            }
        }
    }
}

@Composable
fun InsightsScreen(nav: Nav) {
    val vm: InsightsViewModel = viewModel()
    val s by vm.state.collectAsStateWithLifecycle()
    val err by vm.error.collectAsStateWithLifecycle()
    MatteScaffold("Insights", onBack = { nav.back() }, large = true) { pad ->
        val data = s
        when {
            data == null && err != null -> ErrorBox(err!!, { vm.load() }, Modifier.padding(pad))
            data == null -> LoadingBox(Modifier.padding(pad).fillMaxSize())
            else -> LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
                item(key = "hero") { HeroStats(data.stats, Modifier.padding(horizontal = 16.dp).appear(0)) }
                if (data.performers.isNotEmpty()) {
                    item(key = "h_p") { SectionHeader("Most watched performers") }
                    item(key = "b_p") { Bars(data.performers, round = true) { nav.performer(it.id) } }
                }
                if (data.mostPlayed.isNotEmpty()) {
                    item(key = "h_mp") { SectionHeader("On repeat") }
                    item(key = "r_mp") { SceneStrip(data.mostPlayed, "insights_mp", nav) { "${it.play_count ?: 0} plays" } }
                }
                if (data.studios.isNotEmpty()) {
                    item(key = "h_s") { SectionHeader("Studios") }
                    item(key = "b_s") { Bars(data.studios, round = false) { nav.studio(it.id) } }
                }
                if (data.mostO.isNotEmpty()) {
                    item(key = "h_o") { SectionHeader("Most O") }
                    item(key = "r_o") { SceneStrip(data.mostO, "insights_o", nav) { "${it.o_counter ?: 0} O" } }
                }
                if (data.tags.isNotEmpty()) {
                    item(key = "h_t") { SectionHeader("Your tags") }
                    item(key = "b_t") { Bars(data.tags, round = false) { nav.tag(it.id) } }
                }
                if (data.mostPlayed.isEmpty()) item(key = "none") {
                    Text(
                        "Watch a few scenes and this fills up with your favourites.", color = Matte.colors.muted,
                        modifier = Modifier.padding(24.dp),
                    )
                }
            }
        }
    }
}

/** Big numbers that count up, and a ring for how much of the library you've seen. */
@Composable
private fun HeroStats(st: LibraryStats, modifier: Modifier) {
    val c = Matte.colors
    val reduce = Matte.look.reduceMotion
    val t = remember { Animatable(if (reduce) 1f else 0f) }
    LaunchedEffect(Unit) { t.animateTo(1f, tween(if (reduce) 0 else 1400, easing = Motion.emphasizedDecel)) }
    val seen = if (st.scene_count > 0) st.scenes_played.toFloat() / st.scene_count else 0f
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp))
            .background(Brush.linearGradient(listOf(c.accent.copy(alpha = 0.45f), c.surface, c.surface)))
            .padding(22.dp),
    ) {
        Text("TIME WATCHED", color = c.accent, fontSize = 11.sp, fontWeight = FontWeight.Black, letterSpacing = 1.5.sp)
        Spacer(Modifier.height(4.dp))
        Text(Fmt.longDuration(st.total_play_duration * t.value), color = c.textStrong, fontSize = 40.sp, fontWeight = FontWeight.Black, maxLines = 1)
        Spacer(Modifier.height(18.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(96.dp), contentAlignment = Alignment.Center) {
                val track = c.surface3
                val arc = c.accent
                Canvas(Modifier.fillMaxSize()) {
                    val w = 10.dp.toPx()
                    val r = Size(size.width - w, size.height - w)
                    val o = Offset(w / 2, w / 2)
                    drawArc(track, 0f, 360f, false, o, r, style = Stroke(w))
                    drawArc(arc, -90f, 360f * seen * t.value, false, o, r, style = Stroke(w, cap = StrokeCap.Round))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${(seen * 100 * t.value).toInt()}%", color = c.textStrong, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text("seen", color = c.muted, fontSize = 11.sp)
                }
            }
            Spacer(Modifier.width(20.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Mini(Fmt.count((st.total_play_count * t.value).toInt()), "plays")
                Mini(Fmt.count((st.total_o_count * t.value).toInt()), "O total")
                Mini(Fmt.count(((st.scene_count - st.scenes_played).coerceAtLeast(0) * t.value).toInt()), "scenes still unseen")
            }
        }
    }
}

@Composable
private fun Mini(value: String, label: String) {
    val c = Matte.colors
    Row(verticalAlignment = Alignment.Bottom) {
        Text(value, color = c.textStrong, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(6.dp))
        Text(label, color = c.muted, fontSize = 13.sp, modifier = Modifier.padding(bottom = 2.dp))
    }
}

/** Horizontal bars that grow in one after another; the longest fills the row. */
@Composable
private fun Bars(items: List<Ranked>, round: Boolean, onClick: (Ranked) -> Unit) {
    val c = Matte.colors
    val max = items.maxOf { it.seconds }.coerceAtLeast(1.0)
    val reduce = Matte.look.reduceMotion
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEachIndexed { i, r ->
            val grow = remember(r.id) { Animatable(if (reduce) 1f else 0f) }
            LaunchedEffect(r.id) { grow.animateTo(1f, tween(if (reduce) 0 else 900, delayMillis = if (reduce) 0 else 80 * i, easing = Motion.emphasizedDecel)) }
            val frac = (r.seconds / max).toFloat().coerceIn(0.06f, 1f) * grow.value
            Row(
                Modifier.fillMaxWidth().pressable({ onClick(r) }, pressedScale = 0.98f).clip(RoundedCornerShape(14.dp)).background(c.surface).height(52.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f).fillMaxSize()) {
                    Box(
                        Modifier.fillMaxWidth(frac).fillMaxSize()
                            .background(Brush.horizontalGradient(listOf(c.accent.copy(alpha = 0.10f), c.accent.copy(alpha = if (i == 0) 0.45f else 0.28f)))),
                    )
                    Row(Modifier.fillMaxSize().padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${i + 1}", color = if (i == 0) c.accent else c.muted, fontWeight = FontWeight.Black, fontSize = 14.sp, modifier = Modifier.width(22.dp))
                        if (round || r.image != null) {
                            if (round) Avatar(r.image, 34.dp) else Thumb(r.image, 34.dp)
                            Spacer(Modifier.width(10.dp))
                        }
                        Text(r.name, color = c.textStrong, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Column(horizontalAlignment = Alignment.End) {
                            Text(Fmt.longDuration(r.seconds), color = c.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text("${r.plays} plays", color = c.muted, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Thumb(url: String?, size: Dp) {
    Box(Modifier.size(size).clip(RoundedCornerShape(8.dp)).background(Matte.colors.surface2)) {
        com.mennoxos.stash.ui.components.StashImage(url, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Fit)
    }
}

@Composable
private fun SceneStrip(scenes: List<Scene>, origin: String, nav: Nav, badge: (Scene) -> String) {
    val c = Matte.colors
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        itemsIndexed(scenes, key = { _, it -> it.id }) { i, sc ->
            Box(Modifier.appear(i)) {
                SceneRowCard(sc, { nav.scene(sc.id) }, width = 220.dp, origin = origin)
                Box(
                    Modifier.padding(8.dp).clip(CircleShape).background(c.accent).padding(horizontal = 8.dp, vertical = 3.dp),
                ) { Text(badge(sc), color = c.onAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
            }
        }
    }
}
