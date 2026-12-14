package com.mennoxos.stash.ui.screens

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mennoxos.stash.StashApp
import com.mennoxos.stash.data.LibraryStats
import com.mennoxos.stash.data.ListQuery
import com.mennoxos.stash.data.Performer
import com.mennoxos.stash.data.Scene
import com.mennoxos.stash.data.Scope
import com.mennoxos.stash.data.Sorts
import com.mennoxos.stash.data.StatsOverview
import com.mennoxos.stash.ui.components.ErrorBox
import com.mennoxos.stash.ui.components.Fmt
import com.mennoxos.stash.ui.components.LoadingBox
import com.mennoxos.stash.ui.components.MatteCard
import com.mennoxos.stash.ui.components.PerformerAvatarTile
import com.mennoxos.stash.ui.components.SceneRowCard
import com.mennoxos.stash.ui.components.SectionHeader
import com.mennoxos.stash.ui.components.StatTile
import com.mennoxos.stash.ui.nav.Nav
import com.mennoxos.stash.ui.theme.Matte
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

data class HomeState(
    val loading: Boolean = true,
    val error: String? = null,
    val stats: LibraryStats? = null,
    val week: StatsOverview? = null,
    val continueWatching: List<Scene> = emptyList(),
    val recentlyAdded: List<Scene> = emptyList(),
    val recentlyPlayed: List<Scene> = emptyList(),
    val random: List<Scene> = emptyList(),
    val topRated: List<Scene> = emptyList(),
    val unwatched: List<Scene> = emptyList(),
    val favorites: List<Performer> = emptyList(),
)

class HomeViewModel : ViewModel() {
    private val c = StashApp.container
    val state = MutableStateFlow(HomeState())

    init { load() }

    fun load() {
        state.value = state.value.copy(loading = true, error = null)
        viewModelScope.launch {
            try {
                val r = c.repo
                val stats = async { runCatching { r.stats() }.getOrNull() }
                val cont = async { r.findScenes(ListQuery(sort = "last_played_at", inProgress = true), 1, 15).items }
                val added = async { r.findScenes(ListQuery(sort = "created_at"), 1, 15).items }
                val played = async { r.findScenes(ListQuery(sort = "last_played_at"), 1, 15).items.filter { (it.play_count ?: 0) > 0 } }
                val random = async { r.findScenes(ListQuery(sort = Sorts.randomKey()), 1, 15).items }
                val rated = async { r.findScenes(ListQuery(sort = Sorts.randomKey(), minRating = 4), 1, 15).items }
                val unwatched = async { r.findScenes(ListQuery(sort = Sorts.randomKey(), unwatched = true), 1, 15).items }
                val favs = async { r.findPerformers(ListQuery(sort = Sorts.randomKey(), favoritesOnly = true), 1, 20).items }
                val week = async {
                    if (c.stats.available == true || c.stats.detect()) runCatching { c.stats.dashboard(7).overview }.getOrNull() else null
                }
                state.value = HomeState(
                    loading = false, stats = stats.await(), continueWatching = cont.await(), recentlyAdded = added.await(),
                    recentlyPlayed = played.await(), random = random.await(), topRated = rated.await(), unwatched = unwatched.await(),
                    favorites = favs.await(), week = week.await(),
                )
            } catch (e: Exception) {
                state.value = state.value.copy(loading = false, error = e.message ?: "Couldn't load")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(nav: Nav) {
    val vm: HomeViewModel = viewModel()
    val s by vm.state.collectAsStateWithLifecycle()
    val c = Matte.colors
    val scope = rememberCoroutineScope()

    Scaffold(
        containerColor = c.bg,
        topBar = {
            TopAppBar(
                title = { Text("Stash", fontWeight = FontWeight.SemiBold) },
                actions = {
                    IconButton(onClick = { nav.search() }) { Icon(Icons.Outlined.Search, "Search") }
                    IconButton(onClick = {
                        scope.launch { runCatching { StashApp.container.repo.randomScene() }.getOrNull()?.let { nav.scene(it.id) } }
                    }) { Icon(Icons.Outlined.Shuffle, "Surprise me") }
                    IconButton(onClick = { nav.settings() }) { Icon(Icons.Outlined.Settings, "Settings") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = c.bg, titleContentColor = c.textStrong, actionIconContentColor = c.text),
            )
        },
    ) { pad ->
        when {
            s.loading && s.stats == null -> LoadingBox(Modifier.padding(pad).fillMaxSize())
            s.error != null && s.stats == null -> ErrorBox(s.error!!, { vm.load() }, Modifier.padding(pad).fillMaxSize())
            else -> PullToRefreshBox(isRefreshing = s.loading, onRefresh = { vm.load() }, modifier = Modifier.padding(pad).fillMaxSize()) {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                    s.stats?.let { st ->
                        item {
                            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                item { StatTile(Fmt.count(st.scene_count), "Scenes", Modifier.width(110.dp)) }
                                item { StatTile(Fmt.longDuration(st.scenes_duration), "Runtime", Modifier.width(110.dp)) }
                                item { StatTile(Fmt.count(st.performer_count), "Performers", Modifier.width(110.dp)) }
                                item { StatTile(Fmt.size(st.scenes_size), "Size", Modifier.width(110.dp)) }
                                item { StatTile(Fmt.count(st.total_play_count), "Plays", Modifier.width(110.dp)) }
                                item { StatTile(Fmt.count(st.image_count), "Images", Modifier.width(110.dp)) }
                            }
                        }
                    }
                    s.week?.let { w ->
                        item {
                            MatteCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), onClick = { nav.stats() }) {
                                Row(Modifier.padding(14.dp)) {
                                    Icon(Icons.Outlined.Insights, null, tint = c.accent)
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text("Your week", color = c.textStrong, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            "${Fmt.longDuration(w.secs)} watched · ${w.sessions} sessions · ${w.scenes} scenes" +
                                                if (w.streak.current > 1) " · ${w.streak.current} day streak" else "",
                                            color = c.muted, style = MaterialTheme.typography.bodySmall,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    sceneRow("Continue watching", s.continueWatching, nav) { nav.scenes(Scope("progress", "1", "Continue watching")) }
                    sceneRow("Recently added", s.recentlyAdded, nav) { nav.tab("scenes_tab") }
                    if (s.favorites.isNotEmpty()) {
                        item { SectionHeader("Favourite performers", action = "All", onAction = { nav.list("performers") }) }
                        item {
                            LazyRow(contentPadding = PaddingValues(horizontal = 12.dp)) {
                                items(s.favorites, key = { it.id }) { p ->
                                    PerformerAvatarTile(p.name, p.image_path, { nav.performer(p.id) }, size = 72.dp, sub = "${p.scene_count}")
                                }
                            }
                        }
                    }
                    sceneRow("Recently played", s.recentlyPlayed, nav, null)
                    sceneRow("Not watched yet", s.unwatched, nav, null)
                    sceneRow("Top rated", s.topRated, nav, null)
                    sceneRow("Random picks", s.random, nav, null)
                    item { Spacer(Modifier.height(8.dp)) }
                }
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.sceneRow(title: String, scenes: List<Scene>, nav: Nav, onAll: (() -> Unit)?) {
    if (scenes.isEmpty()) return
    item(key = "h_$title") { SectionHeader(title, action = if (onAll != null) "All" else null, onAction = onAll) }
    item(key = "r_$title") {
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(scenes, key = { it.id }) { sc -> SceneRowCard(sc, { nav.scene(sc.id) }) }
        }
    }
}
