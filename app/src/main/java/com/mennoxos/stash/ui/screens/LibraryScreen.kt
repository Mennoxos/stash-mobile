package com.mennoxos.stash.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mennoxos.stash.StashApp
import com.mennoxos.stash.data.LibraryStats
import com.mennoxos.stash.ui.components.Fmt
import com.mennoxos.stash.ui.components.MatteScaffold
import com.mennoxos.stash.ui.components.appear
import com.mennoxos.stash.ui.components.SharedKeys
import com.mennoxos.stash.ui.components.menuMorph
import com.mennoxos.stash.ui.theme.Motion
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import com.mennoxos.stash.ui.components.pressable
import com.mennoxos.stash.ui.nav.Nav
import com.mennoxos.stash.ui.nav.ScrollToTopOnReselect
import com.mennoxos.stash.ui.theme.Matte

private data class Entry(val key: String, val label: String, val icon: ImageVector, val tint: Color, val count: (LibraryStats) -> Int?, val go: () -> Unit)

/**
 * Last library stats, kept for the whole session. The stats query can take a second on big
 * libraries; coming back to Library shows these at once and refreshes quietly underneath.
 */
private object StatsCache {
    var server: String? = null
    var last: LibraryStats? = null
}

@Composable
fun LibraryScreen(nav: Nav) {
    val c = Matte.colors
    // Signed in to another server since: its numbers aren't ours.
    val server = StashApp.container.server.value?.url
    if (StatsCache.server != server) { StatsCache.last = null; StatsCache.server = server }
    var stats by remember { mutableStateOf(StatsCache.last) }
    LaunchedEffect(Unit) { runCatching { StashApp.container.repo.stats() }.onSuccess { stats = it; StatsCache.last = it } }
    val queued by StashApp.container.queue.ids.collectAsStateWithLifecycle()
    val grid = rememberLazyGridState()
    ScrollToTopOnReselect("library") { grid.animateScrollToItem(0) }
    val browse = listOf(
        Entry("list/performers", "Performers", Icons.Rounded.Person, Color(0xFFFF6B8B), { it.performer_count }) { nav.list("performers") },
        Entry("list/studios", "Studios", Icons.Rounded.Videocam, Color(0xFF4FA8FF), { it.studio_count }) { nav.list("studios") },
        Entry("list/tags", "Tags", Icons.Rounded.LocalOffer, Color(0xFF3DD6A0), { it.tag_count }) { nav.list("tags") },
        Entry("list/groups", "Groups", Icons.Rounded.Movie, Color(0xFFF5B83D), { it.group_count }) { nav.list("groups") },
        Entry("list/galleries", "Galleries", Icons.Rounded.Collections, Color(0xFF8C7BFF), { it.gallery_count }) { nav.list("galleries") },
        Entry("list/images", "Images", Icons.Rounded.Image, Color(0xFFFF8C5A), { it.image_count }) { nav.list("images") },
        Entry("list/markers", "Markers", Icons.Rounded.Bookmarks, Color(0xFF5AD1E6), { null }) { nav.list("markers") },
        Entry("ratings", "Ratings & VS", Icons.Rounded.EmojiEvents, Color(0xFFFFC24B), { null }) { nav.ratings() },
        Entry("queue", "Up next", Icons.Rounded.PlaylistPlay, Color(0xFF7BE07B), { queued.size }) { nav.queue() },
        Entry("insights", "Insights", Icons.Rounded.Insights, Color(0xFFFF7BD5), { null }) { nav.insights() },
    )
    MatteScaffold("Library", large = true) { pad ->
        LazyVerticalGrid(
            GridCells.Adaptive(160.dp), Modifier.padding(pad).fillMaxSize(), state = grid,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Always there, at its full size: placeholders until the numbers arrive, so nothing below moves.
            item(span = { GridItemSpan(maxLineSpan) }, key = "overview") { Overview(stats) }
            item(span = { GridItemSpan(maxLineSpan) }, key = "organize") { OrganizeBanner { SharedKeys.armMenu(); nav.organize() } }
            items(browse.size) { i -> Box(Modifier.appear(i)) { CategoryCard(browse[i], stats) } }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(Modifier.padding(top = 8.dp).clip(RoundedCornerShape(20.dp)).background(c.surface)) {
                    ListRow(Icons.Rounded.Search, "Search everything", "search") { SharedKeys.armMenu(); nav.search() }
                    ListRow(Icons.Rounded.Settings, "Settings", "settings") { SharedKeys.armMenu(); nav.settings() }
                }
            }
        }
    }
}

@Composable
private fun Overview(st: LibraryStats?) {
    val c = Matte.colors
    val dash = "–"
    val shown by animateFloatAsState(if (st == null) 0.45f else 1f, tween(Motion.MEDIUM), label = "statsIn")
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(listOf(c.accent.copy(alpha = 0.35f), c.surface, c.surface)))
            .padding(20.dp),
    ) {
        Text("Your library", color = c.textStrong, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(2.dp))
        Text(st?.let { "${Fmt.count(it.scene_count)} scenes · ${Fmt.size(it.scenes_size)}" } ?: "Counting…", color = c.muted, style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(16.dp))
        Row(Modifier.graphicsLayer { alpha = shown }, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Big(st?.let { Fmt.longDuration(it.scenes_duration) } ?: dash, "runtime", Modifier.weight(1f))
            Big(st?.let { Fmt.count(it.total_play_count) } ?: dash, "plays", Modifier.weight(1f))
            Big(st?.let { Fmt.longDuration(it.total_play_duration) } ?: dash, "watched", Modifier.weight(1f))
        }
    }
}

@Composable
private fun Big(value: String, label: String, modifier: Modifier) {
    val c = Matte.colors
    Column(modifier) {
        Text(value, color = c.textStrong, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(label, color = c.muted, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun CategoryCard(e: Entry, stats: LibraryStats?) {
    val c = Matte.colors
    Box(
        Modifier.fillMaxWidth().aspectRatio(1.5f).pressable({ SharedKeys.armMenu(); e.go() }, pressedScale = 0.95f)
            .menuMorph(e.key).clip(RoundedCornerShape(20.dp))
            .background(Brush.linearGradient(listOf(e.tint.copy(alpha = 0.28f), c.surface)))
            .padding(16.dp),
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(e.tint.copy(alpha = 0.25f)), contentAlignment = Alignment.Center) {
            Icon(e.icon, null, tint = e.tint, modifier = Modifier.size(22.dp))
        }
        Column(Modifier.align(Alignment.BottomStart)) {
            Text(e.label, color = c.textStrong, style = MaterialTheme.typography.titleMedium)
            // The count line is always laid out, so the label doesn't jump when numbers arrive.
            val n = stats?.let(e.count)
            Text(n?.let { Fmt.count(it) } ?: " ", color = c.muted, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun ListRow(icon: ImageVector, label: String, key: String, onClick: () -> Unit) {
    val c = Matte.colors
    Row(Modifier.fillMaxWidth().pressable(onClick, pressedScale = 0.98f).menuMorph(key, corner = 20.dp).background(c.surface).padding(horizontal = 16.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = c.accent, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(14.dp))
        Text(label, color = c.text, modifier = Modifier.weight(1f))
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = c.muted)
    }
}
