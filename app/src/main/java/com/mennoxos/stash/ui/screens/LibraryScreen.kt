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
import com.mennoxos.stash.ui.components.pressable
import com.mennoxos.stash.ui.nav.Nav
import com.mennoxos.stash.ui.nav.ScrollToTopOnReselect
import com.mennoxos.stash.ui.theme.Matte

private data class Entry(val label: String, val icon: ImageVector, val tint: Color, val count: (LibraryStats) -> Int?, val go: () -> Unit)

@Composable
fun LibraryScreen(nav: Nav) {
    val c = Matte.colors
    var stats by remember { mutableStateOf<LibraryStats?>(null) }
    LaunchedEffect(Unit) { runCatching { StashApp.container.repo.stats() }.onSuccess { stats = it } }
    val grid = rememberLazyGridState()
    ScrollToTopOnReselect("library") { grid.animateScrollToItem(0) }
    val browse = listOf(
        Entry("Performers", Icons.Rounded.Person, Color(0xFFFF6B8B), { it.performer_count }) { nav.list("performers") },
        Entry("Studios", Icons.Rounded.Videocam, Color(0xFF4FA8FF), { it.studio_count }) { nav.list("studios") },
        Entry("Tags", Icons.Rounded.LocalOffer, Color(0xFF3DD6A0), { it.tag_count }) { nav.list("tags") },
        Entry("Groups", Icons.Rounded.Movie, Color(0xFFF5B83D), { it.group_count }) { nav.list("groups") },
        Entry("Galleries", Icons.Rounded.Collections, Color(0xFF8C7BFF), { it.gallery_count }) { nav.list("galleries") },
        Entry("Images", Icons.Rounded.Image, Color(0xFFFF8C5A), { it.image_count }) { nav.list("images") },
        Entry("Markers", Icons.Rounded.Bookmarks, Color(0xFF5AD1E6), { null }) { nav.list("markers") },
        Entry("Ratings & VS", Icons.Rounded.EmojiEvents, Color(0xFFFFC24B), { null }) { nav.ratings() },
    )
    MatteScaffold("Library", large = true) { pad ->
        LazyVerticalGrid(
            GridCells.Adaptive(160.dp), Modifier.padding(pad).fillMaxSize(), state = grid,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            stats?.let { st ->
                item(span = { GridItemSpan(maxLineSpan) }) { Overview(st) }
            }
            items(browse.size) { i -> Box(Modifier.appear(i)) { CategoryCard(browse[i], stats) } }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(Modifier.padding(top = 8.dp).clip(RoundedCornerShape(20.dp)).background(c.surface)) {
                    ListRow(Icons.Rounded.Search, "Search everything") { nav.search() }
                    ListRow(Icons.Rounded.Settings, "Settings") { nav.settings() }
                }
            }
        }
    }
}

@Composable
private fun Overview(st: LibraryStats) {
    val c = Matte.colors
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(listOf(c.accent.copy(alpha = 0.35f), c.surface, c.surface)))
            .padding(20.dp),
    ) {
        Text("Your library", color = c.textStrong, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(2.dp))
        Text("${Fmt.count(st.scene_count)} scenes · ${Fmt.size(st.scenes_size)}", color = c.muted, style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Big(Fmt.longDuration(st.scenes_duration), "runtime", Modifier.weight(1f))
            Big(Fmt.count(st.total_play_count), "plays", Modifier.weight(1f))
            Big(Fmt.longDuration(st.total_play_duration), "watched", Modifier.weight(1f))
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
        Modifier.fillMaxWidth().aspectRatio(1.5f).pressable(e.go, pressedScale = 0.95f).clip(RoundedCornerShape(20.dp))
            .background(Brush.linearGradient(listOf(e.tint.copy(alpha = 0.28f), c.surface)))
            .padding(16.dp),
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(e.tint.copy(alpha = 0.25f)), contentAlignment = Alignment.Center) {
            Icon(e.icon, null, tint = e.tint, modifier = Modifier.size(22.dp))
        }
        Column(Modifier.align(Alignment.BottomStart)) {
            Text(e.label, color = c.textStrong, style = MaterialTheme.typography.titleMedium)
            val n = stats?.let(e.count)
            if (n != null) Text(Fmt.count(n), color = c.muted, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun ListRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    val c = Matte.colors
    Row(Modifier.fillMaxWidth().pressable(onClick, pressedScale = 0.98f).padding(horizontal = 16.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = c.accent, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(14.dp))
        Text(label, color = c.text, modifier = Modifier.weight(1f))
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = c.muted)
    }
}
