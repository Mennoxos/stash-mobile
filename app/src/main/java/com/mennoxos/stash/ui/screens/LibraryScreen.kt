package com.mennoxos.stash.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.mennoxos.stash.StashApp
import com.mennoxos.stash.ui.components.MatteCard
import com.mennoxos.stash.ui.components.MatteScaffold
import com.mennoxos.stash.ui.components.SectionHeader
import com.mennoxos.stash.ui.nav.Nav
import com.mennoxos.stash.ui.theme.Matte

private data class Entry(val label: String, val icon: ImageVector, val sub: String? = null, val go: () -> Unit)

@Composable
fun LibraryScreen(nav: Nav) {
    val statsOn = StashApp.container.stats.available == true
    val browse = listOf(
        Entry("Performers", Icons.Outlined.Person) { nav.list("performers") },
        Entry("Studios", Icons.Outlined.Videocam) { nav.list("studios") },
        Entry("Tags", Icons.Outlined.LocalOffer) { nav.list("tags") },
        Entry("Groups", Icons.Outlined.Movie) { nav.list("groups") },
        Entry("Galleries", Icons.Outlined.Collections) { nav.list("galleries") },
        Entry("Images", Icons.Outlined.Image) { nav.list("images") },
        Entry("Markers", Icons.Outlined.Bookmarks) { nav.list("markers") },
        Entry("Search", Icons.Outlined.Search) { nav.search() },
    )
    val plugins = listOf(
        Entry("Stats", Icons.Outlined.Insights, if (statsOn) "Stash Stats" else "Needs the Stash Stats plugin") { nav.stats() },
        Entry("Social", Icons.Outlined.Forum, "Stash Social feed") { nav.social() },
        Entry("Settings", Icons.Outlined.Settings, "Matte look, player, shorts") { nav.settings() },
    )
    MatteScaffold("Library") { pad ->
        LazyVerticalGrid(GridCells.Adaptive(160.dp), Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(browse.size) { i -> EntryCard(browse[i]) }
            item(span = { GridItemSpan(maxLineSpan) }) { SectionHeader("More", Modifier.padding(top = 8.dp)) }
            items(plugins.size) { i -> EntryCard(plugins[i]) }
        }
    }
}

@Composable
private fun EntryCard(e: Entry) {
    val c = Matte.colors
    MatteCard(Modifier.fillMaxWidth(), onClick = e.go) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(e.icon, null, tint = c.accent, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(12.dp))
            Column {
                Text(e.label, color = c.textStrong, style = MaterialTheme.typography.titleSmall)
                if (e.sub != null) Text(e.sub, color = c.muted, style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
        }
    }
}
