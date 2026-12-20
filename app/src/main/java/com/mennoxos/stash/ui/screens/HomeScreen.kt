package com.mennoxos.stash.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mennoxos.stash.StashApp
import com.mennoxos.stash.data.ListQuery
import com.mennoxos.stash.data.Performer
import com.mennoxos.stash.data.Scene
import com.mennoxos.stash.data.Scope
import com.mennoxos.stash.data.Sorts
import com.mennoxos.stash.data.Tag
import com.mennoxos.stash.ui.components.ContinueCard
import com.mennoxos.stash.ui.components.ErrorBox
import com.mennoxos.stash.ui.components.Fmt
import com.mennoxos.stash.ui.components.MatteChip
import com.mennoxos.stash.ui.components.PerformerAvatarTile
import com.mennoxos.stash.ui.components.SceneCardSkeleton
import com.mennoxos.stash.ui.components.SceneRowCard
import com.mennoxos.stash.ui.components.SectionHeader
import com.mennoxos.stash.ui.components.SharedKeys
import com.mennoxos.stash.ui.components.StashImage
import com.mennoxos.stash.ui.components.appear
import com.mennoxos.stash.ui.components.sharedMedia
import com.mennoxos.stash.ui.components.shimmer
import com.mennoxos.stash.ui.nav.Nav
import com.mennoxos.stash.ui.nav.ScrollToTopOnReselect
import com.mennoxos.stash.ui.theme.Matte
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue

data class HomeState(
    val loading: Boolean = true,
    val loaded: Boolean = false,
    val error: String? = null,
    val featured: List<Scene> = emptyList(),
    val continueWatching: List<Scene> = emptyList(),
    val recentlyAdded: List<Scene> = emptyList(),
    val recentlyPlayed: List<Scene> = emptyList(),
    val random: List<Scene> = emptyList(),
    val topRated: List<Scene> = emptyList(),
    val unwatched: List<Scene> = emptyList(),
    val favorites: List<Performer> = emptyList(),
    val tags: List<Tag> = emptyList(),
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
                val cont = async { r.findScenes(ListQuery(sort = "last_played_at", inProgress = true), 1, 15).items }
                val added = async { r.findScenes(ListQuery(sort = "created_at"), 1, 15).items }
                val played = async { r.findScenes(ListQuery(sort = "last_played_at"), 1, 15).items.filter { (it.play_count ?: 0) > 0 } }
                val random = async { r.findScenes(ListQuery(sort = Sorts.randomKey()), 1, 15).items }
                val rated = async { r.findScenes(ListQuery(sort = Sorts.randomKey(), minRating = 4), 1, 15).items }
                val unwatched = async { r.findScenes(ListQuery(sort = Sorts.randomKey(), unwatched = true), 1, 15).items }
                val favs = async { r.findPerformers(ListQuery(sort = Sorts.randomKey(), favoritesOnly = true), 1, 20).items }
                val tags = async { runCatching { r.findTags(ListQuery(sort = "scenes_count"), 1, 16).items.filter { it.scene_count > 0 } }.getOrDefault(emptyList()) }
                val top = rated.await()
                val featured = (top.ifEmpty { random.await() }).take(6)
                state.value = HomeState(
                    loading = false, loaded = true, featured = featured, continueWatching = cont.await(), recentlyAdded = added.await(),
                    recentlyPlayed = played.await(), random = random.await(), topRated = top.drop(featured.size).ifEmpty { top },
                    unwatched = unwatched.await(), favorites = favs.await(), tags = tags.await(),
                )
            } catch (e: Exception) {
                state.value = state.value.copy(loading = false, error = e.message ?: "Couldn't load")
            }
        }
    }

    /** New random picks without reloading the whole page. */
    fun reshuffle() {
        viewModelScope.launch {
            runCatching { c.repo.findScenes(ListQuery(sort = Sorts.randomKey()), 1, 15).items }.onSuccess { state.value = state.value.copy(random = it) }
        }
    }

    fun update(scene: Scene) {
        fun List<Scene>.fix() = map { if (it.id == scene.id) scene else it }
        val s = state.value
        state.value = s.copy(
            featured = s.featured.fix(), continueWatching = s.continueWatching.fix().filter { (it.resume_time ?: 0.0) > 0 }, recentlyAdded = s.recentlyAdded.fix(),
            recentlyPlayed = s.recentlyPlayed.fix(), random = s.random.fix(), topRated = s.topRated.fix(), unwatched = s.unwatched.fix(),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(nav: Nav) {
    val vm: HomeViewModel = viewModel()
    val s by vm.state.collectAsStateWithLifecycle()
    val c = Matte.colors
    val scope = rememberCoroutineScope()
    val list = rememberLazyListState()
    var quick by remember { mutableStateOf<Scene?>(null) }
    ScrollToTopOnReselect("home") { list.animateScrollToItem(0) }
    val settings by StashApp.container.settings.collectAsStateWithLifecycle()
    val sections = remember(settings.homeSections) { com.mennoxos.stash.data.HomeSections.parse(settings.homeSections).filter { it.second }.map { it.first } }
    val queued = rememberQueuedScenes()

    // The bar fades in once the hero scrolls away.
    val barAlpha by remember {
        derivedStateOf {
            if (list.firstVisibleItemIndex > 0) 1f else (list.firstVisibleItemScrollOffset / 600f).coerceIn(0f, 1f)
        }
    }
    val heroOffset by remember { derivedStateOf { if (list.firstVisibleItemIndex == 0) list.firstVisibleItemScrollOffset else 0 } }

    Box(Modifier.fillMaxSize().background(c.bg)) {
        when {
            !s.loaded && s.error != null -> ErrorBox(s.error!!, { vm.load() }, Modifier.fillMaxSize().statusBarsPadding())
            !s.loaded -> HomeSkeleton()
            else -> PullToRefreshBox(isRefreshing = s.loading, onRefresh = { vm.load() }, modifier = Modifier.fillMaxSize()) {
                LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(bottom = 28.dp)) {
                    item(key = "hero") {
                        if (s.featured.isNotEmpty()) Hero(s.featured, nav, heroOffset, onInfo = { quick = it })
                        else Spacer(Modifier.statusBarsPadding().height(64.dp))
                    }
                    // Rows in the order set in Settings → Home; hidden ones are skipped.
                    sections.forEach { key ->
                        when (key) {
                            "queue" -> if (!queued.isNullOrEmpty()) {
                                item(key = "h_queue") { SectionHeader("Up next", action = "${queued.size} queued", onAction = { nav.queue() }) }
                                item(key = "r_queue") {
                                    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        itemsIndexed(queued, key = { _, it -> it.id }) { i, sc ->
                                            Box(Modifier.animateItem().appear(i)) { SceneRowCard(sc, { nav.scene(sc.id) }, origin = "queue", onLongClick = { quick = sc }) }
                                        }
                                    }
                                }
                            }
                            "cont" -> if (s.continueWatching.isNotEmpty()) {
                                item(key = "h_cont") { SectionHeader("Continue watching", onAction = { nav.scenes(Scope("progress", "1", "Continue watching")) }) }
                                item(key = "r_cont") {
                                    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        itemsIndexed(s.continueWatching, key = { _, it -> it.id }) { i, sc ->
                                            Box(Modifier.animateItem().appear(i)) { ContinueCard(sc, { nav.scene(sc.id) }, origin = "cont", onLongClick = { quick = sc }) }
                                        }
                                    }
                                }
                            }
                            "added" -> sceneRow("Recently added", "added", s.recentlyAdded, nav, { quick = it }) { nav.tab("scenes_tab") }
                            "fav" -> if (s.favorites.isNotEmpty()) {
                                item(key = "h_fav") { SectionHeader("Favourite performers", onAction = { nav.list("performers") }) }
                                item(key = "r_fav") {
                                    LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        itemsIndexed(s.favorites, key = { _, it -> it.id }) { i, p ->
                                            Box(Modifier.appear(i)) { PerformerAvatarTile(p.name, p.image_path, { nav.performer(p.id) }, size = 76.dp, sub = "${p.scene_count} scenes", highlight = true) }
                                        }
                                    }
                                }
                            }
                            "unwatched" -> sceneRow("Not watched yet", "unwatched", s.unwatched, nav, { quick = it }, onAll = null)
                            "tags" -> if (s.tags.isNotEmpty()) {
                                item(key = "h_tags") { SectionHeader("Browse by tag", onAction = { nav.list("tags") }) }
                                item(key = "r_tags") {
                                    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        itemsIndexed(s.tags, key = { _, it -> it.id }) { i, t -> Box(Modifier.appear(i)) { MatteChip("${t.name}  ${t.scene_count}", onClick = { nav.tag(t.id) }) } }
                                    }
                                }
                            }
                            "top" -> sceneRow("Top rated", "top", s.topRated, nav, { quick = it }, onAll = null)
                            "played" -> sceneRow("Recently played", "played", s.recentlyPlayed, nav, { quick = it }, onAll = null)
                            "random" -> sceneRow("Random picks", "random", s.random, nav, { quick = it }, action = "Shuffle") { vm.reshuffle() }
                        }
                    }
                    item(key = "customize") {
                        androidx.compose.material3.TextButton(onClick = { nav.settings() }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
                            Text("Customize Home in Settings", color = c.muted)
                        }
                    }
                }
            }
        }

        // Floating top bar over the hero.
        Row(
            Modifier.fillMaxWidth()
                .background(c.bg.copy(alpha = barAlpha * 0.96f))
                .statusBarsPadding()
                .height(56.dp)
                .padding(start = 16.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(c.accent))
            Spacer(Modifier.width(8.dp))
            Text("Stash", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
            BarIcon(Icons.Rounded.Search, "Search") { nav.search() }
            BarIcon(Icons.Rounded.Shuffle, "Surprise me") {
                scope.launch { runCatching { StashApp.container.repo.randomScene() }.getOrNull()?.let { nav.scene(it.id) } }
            }
            BarIcon(Icons.Rounded.Settings, "Settings") { nav.settings() }
        }
    }
    quick?.let { q -> SceneQuickSheet(q, nav, onChanged = { vm.update(it); quick = it }) { quick = null } }
}

@Composable
private fun BarIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Box(Modifier.size(38.dp).clip(CircleShape).background(Color(0x33000000)), contentAlignment = Alignment.Center) {
            Icon(icon, label, tint = Color.White, modifier = Modifier.size(22.dp))
        }
    }
}

/** Swipeable featured scenes with parallax, auto-advance and a pill page indicator. */
@Composable
private fun Hero(scenes: List<Scene>, nav: Nav, scrollOffset: Int, onInfo: (Scene) -> Unit) {
    val c = Matte.colors
    val pager = rememberPagerState { scenes.size }
    val reduce = Matte.look.reduceMotion
    LaunchedEffect(pager, scenes.size) {
        if (scenes.size < 2 || reduce) return@LaunchedEffect
        while (true) {
            delay(7000)
            if (!pager.isScrollInProgress) pager.animateScrollToPage((pager.currentPage + 1) % scenes.size)
        }
    }
    Box(Modifier.fillMaxWidth().height(480.dp).clipToBounds()) {
        HorizontalPager(pager, Modifier.fillMaxSize(), key = { scenes[it].id }) { page ->
            val sc = scenes[page]
            val offset = pageOffset(pager, page)
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = lerp(1f, 0.4f, offset.coerceIn(0f, 1f)) }) {
                StashImage(
                    sc.paths.screenshot,
                    Modifier.fillMaxSize().graphicsLayer {
                        translationY = scrollOffset * 0.45f
                        translationX = pageOffsetSigned(pager, page) * size.width * 0.35f
                        val z = 1.08f
                        scaleX = z; scaleY = z
                    }.sharedMedia(SharedKeys.key("scene", sc.id, "hero"), flightCorner = 0.dp),
                )
            }
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0x99000000), 0.25f to Color.Transparent, 0.55f to Color.Transparent, 1f to c.bg)))
        val current = scenes.getOrNull(pager.currentPage) ?: return@Box
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
            AnimatedContent(current, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "heroText") { sc ->
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.clip(RoundedCornerShape(6.dp)).background(c.accent).padding(horizontal = 8.dp, vertical = 3.dp)) {
                            Text("FEATURED", color = c.onAccent, fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                        }
                        sc.rating100?.let {
                            Spacer(Modifier.width(8.dp))
                            Icon(Icons.Filled.Star, null, tint = c.star, modifier = Modifier.size(14.dp))
                            Text(" ${Fmt.stars(it)}", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(sc.displayTitle, color = Color.White, style = MaterialTheme.typography.headlineMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        listOfNotNull(sc.studio?.name, sc.performers.take(2).joinToString(", ") { it.name }.ifEmpty { null }, Fmt.duration(sc.duration)).joinToString("  ·  "),
                        color = Color(0xCCFFFFFF), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = { SharedKeys.open("scene", current.id, "hero", current); nav.scene(current.id) },
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                    contentPadding = PaddingValues(horizontal = 22.dp, vertical = 12.dp),
                ) {
                    Icon(Icons.Filled.PlayArrow, null, Modifier.size(22.dp)); Spacer(Modifier.width(6.dp)); Text("Play", fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(10.dp))
                FilledTonalButton(
                    onClick = { onInfo(current) },
                    colors = ButtonDefaults.filledTonalButtonColors(containerColor = Color(0x33FFFFFF), contentColor = Color.White),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                ) {
                    Icon(Icons.Outlined.Info, null, Modifier.size(20.dp)); Spacer(Modifier.width(6.dp)); Text("Info")
                }
                Spacer(Modifier.weight(1f))
                PageDots(pager, scenes.size)
            }
        }
    }
}

private fun pageOffsetSigned(p: PagerState, page: Int) = (p.currentPage - page) + p.currentPageOffsetFraction
private fun pageOffset(p: PagerState, page: Int) = pageOffsetSigned(p, page).absoluteValue

@Composable
private fun PageDots(pager: PagerState, count: Int) {
    val c = Matte.colors
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(count) { i ->
            val on = pager.currentPage == i
            val w by animateDpAsState(if (on) 18.dp else 6.dp, label = "dot")
            val a by animateFloatAsState(if (on) 1f else 0.4f, label = "dotA")
            Box(Modifier.height(6.dp).width(w).clip(CircleShape).background((if (on) c.accent else Color.White).copy(alpha = a)))
        }
    }
}

private fun LazyListScope.sceneRow(title: String, key: String, scenes: List<Scene>, nav: Nav, onLong: (Scene) -> Unit, action: String? = null, onAll: (() -> Unit)?) {
    if (scenes.isEmpty()) return
    item(key = "h_$key") { SectionHeader(title, action = action, onAction = onAll) }
    item(key = "r_$key") {
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            itemsIndexed(scenes, key = { _, it -> it.id }) { i, sc ->
                Box(Modifier.appear(i)) { SceneRowCard(sc, { nav.scene(sc.id) }, origin = key, onLongClick = { onLong(sc) }) }
            }
        }
    }
}

@Composable
private fun HomeSkeleton() {
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().height(480.dp).shimmer())
        repeat(2) {
            Box(Modifier.padding(start = 16.dp, top = 22.dp, bottom = 12.dp).width(160.dp).height(18.dp).clip(RoundedCornerShape(6.dp)).shimmer())
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                repeat(2) { SceneCardSkeleton(Modifier.width(250.dp)) }
            }
        }
    }
}
