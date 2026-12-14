package com.mennoxos.stash.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mennoxos.stash.StashApp
import com.mennoxos.stash.data.ListQuery
import com.mennoxos.stash.data.Sorts
import com.mennoxos.stash.data.StashRepository
import com.mennoxos.stash.ui.components.EmptyBox
import com.mennoxos.stash.ui.components.GalleryTile
import com.mennoxos.stash.ui.components.GroupTile
import com.mennoxos.stash.ui.components.LoadingBox
import com.mennoxos.stash.ui.components.MatteChip
import com.mennoxos.stash.ui.components.PerformerAvatarTile
import com.mennoxos.stash.ui.components.SceneRowCard
import com.mennoxos.stash.ui.components.SectionHeader
import com.mennoxos.stash.ui.components.StudioTile
import com.mennoxos.stash.ui.components.TagTile
import com.mennoxos.stash.ui.nav.Nav
import com.mennoxos.stash.ui.theme.Matte
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Search everything at once, like Matte's command palette: scenes, people, studios, tags, galleries, groups. */
@Composable
fun SearchScreen(nav: Nav) {
    val c = Matte.colors
    val container = StashApp.container
    val scope = rememberCoroutineScope()
    var q by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<StashRepository.SearchResults?>(null) }
    var busy by remember { mutableStateOf(false) }
    val recent by container.prefs.recentSearches.collectAsStateWithLifecycle(emptyList())
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    LaunchedEffect(q) {
        if (q.isBlank()) { results = null; return@LaunchedEffect }
        delay(300)
        busy = true
        results = runCatching { container.repo.searchAll(q.trim()) }.getOrNull()
        busy = false
    }
    fun remember() { scope.launch { container.prefs.addRecentSearch(q) } }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { nav.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
            OutlinedTextField(q, { q = it }, placeholder = { Text("Search scenes, people, tags…") }, singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { remember() }),
                modifier = Modifier.weight(1f).focusRequester(focus))
        }
        val r = results
        when {
            q.isBlank() -> LazyColumn {
                item {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MatteChip("Surprise me: scene", leading = { Icon(Icons.Outlined.Shuffle, null, tint = c.accent) }, onClick = {
                            scope.launch { runCatching { container.repo.randomScene() }.getOrNull()?.let { nav.scene(it.id) } }
                        })
                        MatteChip("Performer", leading = { Icon(Icons.Outlined.Shuffle, null, tint = c.accent) }, onClick = {
                            scope.launch { runCatching { container.repo.findPerformers(ListQuery(sort = Sorts.randomKey()), 1, 1).items.firstOrNull() }.getOrNull()?.let { nav.performer(it.id) } }
                        })
                    }
                }
                if (recent.isNotEmpty()) {
                    item { SectionHeader("Recent", action = "Clear", onAction = { scope.launch { container.prefs.clearRecentSearches() } }) }
                    items(recent) { s ->
                        Row(Modifier.fillMaxWidth().clickable { q = s }.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.History, null, tint = c.muted)
                            Text(s, color = c.text, modifier = Modifier.padding(start = 12.dp))
                        }
                    }
                }
            }
            r == null && busy -> LoadingBox()
            r == null || r.isEmpty -> EmptyBox("Nothing found for \"$q\"")
            else -> LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                if (r.performers.isNotEmpty()) {
                    item { SectionHeader("Performers") }
                    item { LazyRow(contentPadding = PaddingValues(horizontal = 12.dp)) { items(r.performers, key = { it.id }) { p -> PerformerAvatarTile(p.name, p.image_path, { remember(); nav.performer(p.id) }, sub = "${p.scene_count}") } } }
                }
                if (r.scenes.isNotEmpty()) {
                    item { SectionHeader("Scenes", action = "All", onAction = { remember(); nav.tab("scenes_tab") }) }
                    item { LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) { items(r.scenes, key = { it.id }) { s -> SceneRowCard(s, { remember(); nav.scene(s.id) }) } } }
                }
                if (r.studios.isNotEmpty()) {
                    item { SectionHeader("Studios") }
                    item { LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) { items(r.studios, key = { it.id }) { s -> StudioTile(s, { remember(); nav.studio(s.id) }, Modifier.width(170.dp)) } } }
                }
                if (r.tags.isNotEmpty()) {
                    item { SectionHeader("Tags") }
                    item { LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) { items(r.tags, key = { it.id }) { t -> TagTile(t, { remember(); nav.tag(t.id) }, Modifier.width(150.dp)) } } }
                }
                if (r.galleries.isNotEmpty()) {
                    item { SectionHeader("Galleries") }
                    item { LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) { items(r.galleries, key = { it.id }) { g -> GalleryTile(g, { remember(); nav.gallery(g.id) }, Modifier.width(140.dp)) } } }
                }
                if (r.groups.isNotEmpty()) {
                    item { SectionHeader("Groups") }
                    item { LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) { items(r.groups, key = { it.id }) { g -> GroupTile(g, { remember(); nav.group(g.id) }, Modifier.width(130.dp)) } } }
                }
            }
        }
    }
}
