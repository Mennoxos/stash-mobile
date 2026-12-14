package com.mennoxos.stash.ui.screens

import android.app.Application
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mennoxos.stash.StashApp
import com.mennoxos.stash.data.AppSettings
import com.mennoxos.stash.data.ListQuery
import com.mennoxos.stash.data.Scene
import com.mennoxos.stash.data.Scope
import com.mennoxos.stash.data.Sorts
import com.mennoxos.stash.player.StashPlayer
import com.mennoxos.stash.player.VideoSurface
import com.mennoxos.stash.ui.components.Avatar
import com.mennoxos.stash.ui.components.ChipFlow
import com.mennoxos.stash.ui.components.ChipScroller
import com.mennoxos.stash.ui.components.EntityPicker
import com.mennoxos.stash.ui.components.ErrorBox
import com.mennoxos.stash.ui.components.Fmt
import com.mennoxos.stash.ui.components.MatteChip
import com.mennoxos.stash.ui.components.StashImage
import com.mennoxos.stash.ui.components.Toggle
import com.mennoxos.stash.ui.nav.Nav
import com.mennoxos.stash.ui.theme.Matte
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.abs

/** One page in the shorts feed: a scene and where to start it (markers start mid-scene). */
data class ShortItem(val key: String, val scene: Scene, val start: Double = 0.0, val label: String? = null, val end: Double? = null)

private val SOURCES = listOf(
    "short" to "Short clips", "portrait" to "Vertical", "all" to "Everything", "markers" to "Markers",
    "unwatched" to "Not seen", "favorites" to "Favourites", "tag" to "Tags", "social" to "Social",
)

class ShortsViewModel(app: Application) : AndroidViewModel(app) {
    private val c = StashApp.container
    val items = MutableStateFlow<List<ShortItem>>(emptyList())
    val loading = MutableStateFlow(false)
    val error = MutableStateFlow<String?>(null)
    val players = List(3) { StashPlayer(app, source = "shorts").apply { reportPlayback = false } }
    private var page = 0
    private var total = Int.MAX_VALUE
    private var seed = Sorts.randomKey()
    private var configKey = ""
    private var scope = Scope()
    private var settings = AppSettings()
    private var current = -1

    fun configure(scope: Scope, s: AppSettings) {
        val key = listOf(scope, s.shortsSource, s.shortsMaxMinutes, s.shortsTagIds, s.shortsSort).joinToString("|")
        if (key == configKey) { settings = s; return }
        configKey = key
        this.scope = scope
        settings = s
        page = 0; total = Int.MAX_VALUE; seed = Sorts.randomKey()
        current = -1
        players.forEach { it.pause() }
        c.reporter.stop()
        items.value = emptyList()
        loadMore()
    }

    fun reshuffle() { configKey = ""; configure(scope, settings) }

    private fun query(): ListQuery {
        val sort = if (settings.shortsSort == "random") seed else settings.shortsSort
        val base = ListQuery(scope = scope, sort = sort, desc = true)
        if (scope.isSet) return base
        return when (settings.shortsSource) {
            "short" -> base.copy(maxMinutes = settings.shortsMaxMinutes.coerceAtLeast(1))
            "portrait" -> base.copy(orientation = "PORTRAIT")
            "unwatched" -> base.copy(unwatched = true)
            "favorites" -> base.copy(favoritesOnly = true)
            "tag" -> base.copy(tagIds = settings.shortsTagIds.split(',').map { it.trim() }.filter { it.isNotEmpty() })
            else -> base
        }
    }

    fun loadMore() {
        if (loading.value || items.value.size >= total) return
        loading.value = true
        error.value = null
        viewModelScope.launch {
            try {
                val next = page + 1
                val fresh: List<ShortItem> = when {
                    !scope.isSet && settings.shortsSource == "markers" -> {
                        val p = c.repo.findMarkers(ListQuery(sort = seed), next, 20)
                        total = p.count
                        val scenes = c.repo.scenesByIds(p.items.mapNotNull { it.scene?.id }.distinct()).associateBy { it.id }
                        p.items.mapNotNull { m ->
                            val s = scenes[m.scene?.id] ?: return@mapNotNull null
                            ShortItem("m" + m.id, s, m.seconds, m.title.ifBlank { m.primary_tag?.name }, m.end_seconds ?: (m.seconds + 30))
                        }
                    }
                    !scope.isSet && settings.shortsSource == "social" -> {
                        if (next > 1) { total = 0; emptyList() } else {
                            val feed = c.social.load()
                            val ids = feed?.posts?.flatMap { p -> p.media.filter { it.kind == "scene" }.map { it.id } }?.distinct().orEmpty()
                            total = ids.size
                            val captions = feed?.posts?.flatMap { p -> p.media.filter { it.kind == "scene" }.map { it.id to (feed.account(p.author).handle) } }?.toMap().orEmpty()
                            c.repo.scenesByIds(ids).map { ShortItem("s" + it.id, it, label = captions[it.id]?.let { h -> "@$h" }) }
                        }
                    }
                    else -> {
                        val p = c.repo.findScenes(query(), next, 20)
                        total = p.count
                        p.items.map { ShortItem(it.id, it) }
                    }
                }
                page = next
                val seen = items.value.map { it.key }.toHashSet()
                items.value = items.value + fresh.filter { it.key !in seen }
                if (fresh.isEmpty()) total = items.value.size
                if (current >= 0) prepareAround(current)
            } catch (e: Exception) {
                error.value = e.message ?: "Couldn't load"
            } finally {
                loading.value = false
            }
        }
    }

    fun playerFor(index: Int) = players[index % players.size]

    /** Called when the pager settles on [index]: play it, preload neighbours, pause the rest. */
    fun onPage(index: Int) {
        val list = items.value
        if (index !in list.indices) return
        if (index != current) {
            c.reporter.stop()
            players.forEach { it.reportPlayback = false }
        }
        current = index
        prepareAround(index)
        players.forEachIndexed { i, p -> if (i != index % players.size) p.pause() }
        val active = playerFor(index)
        active.setMuted(settings.shortsMuted)
        active.setLooping(settings.shortsLoop && list[index].end == null)
        if (!active.reportPlayback) {
            active.reportPlayback = true
            c.reporter.start(list[index].scene, active.exo.currentPosition / 1000.0, "shorts")
        }
        active.exo.play()
        if (index >= list.size - 4) loadMore()
    }

    private fun prepareAround(index: Int) {
        val list = items.value
        for (i in (index - 1)..(index + 1)) {
            if (i !in list.indices) continue
            val p = playerFor(i)
            val it = list[i]
            if (p.scene?.id != it.scene.id || p.tag != it.key) {
                p.tag = it.key
                p.load(it.scene, it.start, play = false, preferDirect = settings.preferDirect)
                p.setMuted(settings.shortsMuted)
            }
        }
    }

    fun setMuted(m: Boolean) = players.forEach { it.setMuted(m) }

    fun pauseAll() = players.forEach { it.pause() }

    fun update(scene: Scene) {
        items.value = items.value.map { if (it.scene.id == scene.id) it.copy(scene = scene) else it }
    }

    override fun onCleared() {
        c.reporter.stop()
        players.forEach { it.reportPlayback = false; it.release() }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ShortsScreen(nav: Nav, scope: Scope, isTab: Boolean) {
    val vm: ShortsViewModel = viewModel(key = "shorts:${scope.kind}:${scope.id}")
    val settings by StashApp.container.settings.collectAsStateWithLifecycle()
    LaunchedEffect(scope, settings) { vm.configure(scope, settings) }
    val items by vm.items.collectAsStateWithLifecycle()
    val loading by vm.loading.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val pager = rememberPagerState { items.size }
    var sheet by remember { mutableStateOf(false) }
    var visible by remember { mutableStateOf(true) }

    LaunchedEffect(pager, items.isNotEmpty()) {
        snapshotFlow { pager.settledPage }.distinctUntilChanged().collect { if (visible && items.isNotEmpty()) vm.onPage(it) }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { visible = false; vm.pauseAll(); StashApp.container.reporter.stop(); vm.players.forEach { it.reportPlayback = false } }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { visible = true; if (items.isNotEmpty()) vm.onPage(pager.settledPage) }
    DisposableEffect(Unit) { onDispose { vm.pauseAll(); StashApp.container.reporter.stop(); vm.players.forEach { it.reportPlayback = false } } }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        when {
            items.isEmpty() && loading -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = Color.White, strokeWidth = 2.dp)
            items.isEmpty() && error != null -> ErrorBox(error!!, { vm.reshuffle() })
            items.isEmpty() -> Column(Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Nothing to swipe through here.", color = Color.White)
                TextButton(onClick = { sheet = true }) { Text("Change what's shown", color = Matte.colors.accent) }
            }
            else -> VerticalPager(
                state = pager,
                beyondViewportPageCount = 1,
                key = { items.getOrNull(it)?.key ?: it },
                modifier = Modifier.fillMaxSize(),
            ) { index ->
                val item = items[index]
                ShortPage(
                    item = item, player = vm.playerFor(index), active = pager.settledPage == index, muted = settings.shortsMuted,
                    onMute = { StashApp.container.let { c -> c.scope.launch { c.prefs.update { s -> s.copy(shortsMuted = !s.shortsMuted) } } }; vm.setMuted(!settings.shortsMuted) },
                    onOpen = { vm.pauseAll(); nav.scene(item.scene.id, vm.playerFor(index).exo.currentPosition / 1000.0) },
                    onPerformer = { nav.performer(it) },
                    onStudio = { nav.studio(it) },
                    onTag = { nav.tag(it) },
                    onChanged = vm::update,
                    onEnded = {
                        if (!settings.shortsLoop || item.end != null) {
                            val coroutine = StashApp.container.scope
                            coroutine.launch { if (index + 1 < items.size) pager.animateScrollToPage(index + 1) }
                        }
                    },
                )
            }
        }
        // top bar
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (!isTab) IconButton(onClick = { nav.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White) }
            if (scope.isSet) {
                Text(scope.name.ifEmpty { "Shorts" }, color = Color.White, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f).padding(start = 8.dp))
            } else {
                Box(Modifier.weight(1f)) {
                    ChipScroller(contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp)) {
                        SOURCES.forEach { (k, l) ->
                            val on = settings.shortsSource == k
                            Text(l, color = if (on) Color.White else Color(0xAAFFFFFF), fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                                modifier = Modifier.clip(RoundedCornerShape(50)).then(
                                    Modifier.pointerInput(k) { detectTapGestures { StashApp.container.scope.launch { StashApp.container.prefs.update { it.copy(shortsSource = k) } } } },
                                ).padding(horizontal = 10.dp, vertical = 6.dp))
                        }
                    }
                }
            }
            IconButton(onClick = { sheet = true }) { Icon(Icons.Filled.Tune, "Shorts settings", tint = Color.White) }
        }
    }
    if (sheet) ShortsSettingsSheet(settings, onReshuffle = { vm.reshuffle() }) { sheet = false }
}

@Composable
private fun ShortPage(
    item: ShortItem,
    player: StashPlayer,
    active: Boolean,
    muted: Boolean,
    onMute: () -> Unit,
    onOpen: () -> Unit,
    onPerformer: (String) -> Unit,
    onStudio: (String) -> Unit,
    onTag: (String) -> Unit,
    onChanged: (Scene) -> Unit,
    onEnded: () -> Unit,
) {
    val c = Matte.colors
    val s = item.scene
    val state by player.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val repo = StashApp.container.repo
    var paused by remember { mutableStateOf(false) }
    val heart = remember { Animatable(0f) }
    var heartAt by remember { mutableStateOf(Offset.Zero) }
    val liked = (s.rating100 ?: 0) >= 100
    val showVideo = active && player.scene?.id == s.id && (state.position > 0 || state.isPlaying)

    fun like(on: Boolean) {
        val r = if (on) 100 else null
        onChanged(s.copy(rating100 = r))
        scope.launch { runCatching { repo.rateScene(s.id, r) } }
    }

    LaunchedEffect(active, state.ended) { if (active && state.ended) onEnded() }
    // Marker clips stop at their end and move on.
    LaunchedEffect(active, state.position) {
        val end = item.end
        if (active && end != null && state.position / 1000.0 >= end) { player.pause(); onEnded() }
    }

    Box(
        Modifier.fillMaxSize().background(Color.Black).pointerInput(s.id) {
            detectTapGestures(
                onTap = { player.togglePlay(); paused = !player.exo.playWhenReady },
                onDoubleTap = { o ->
                    heartAt = o
                    if (!liked) like(true)
                    scope.launch { heart.snapTo(1f); heart.animateTo(0f, tween(700)) }
                },
            )
        },
    ) {
        // Screenshot until the first frame, so swiping never shows black.
        StashImage(s.paths.screenshot, Modifier.fillMaxSize(), contentScale = if (s.isPortrait) ContentScale.Crop else ContentScale.Fit, crossfade = false)
        if (active || player.scene?.id == s.id) {
            VideoSurface(player, Modifier.fillMaxSize().graphicsLayer { alpha = if (showVideo) 1f else 0f }, zoom = s.isPortrait, keepScreenOn = active)
        }
        if (paused && active) Icon(Icons.Filled.PlayArrow, null, tint = Color(0xCCFFFFFF), modifier = Modifier.align(Alignment.Center).size(72.dp))
        if (active && state.buffering) CircularProgressIndicator(Modifier.align(Alignment.Center).size(36.dp), color = Color.White, strokeWidth = 2.dp)
        state.error?.takeIf { active }?.let { Text(it, color = Color.White, modifier = Modifier.align(Alignment.Center).padding(32.dp)) }
        if (heart.value > 0f) {
            Icon(Icons.Filled.Favorite, null, tint = c.like,
                modifier = Modifier.offset { IntOffset(heartAt.x.toInt() - 60, heartAt.y.toInt() - 60) }.size(120.dp)
                    .scale(1.4f - heart.value * 0.4f).graphicsLayer { alpha = heart.value })
        }
        Box(Modifier.fillMaxWidth().height(260.dp).align(Alignment.BottomCenter).background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000)))))

        // right rail
        Column(Modifier.align(Alignment.BottomEnd).padding(end = 8.dp, bottom = 28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            s.performers.firstOrNull()?.let { p ->
                Box(Modifier.pointerInput(p.id) { detectTapGestures { onPerformer(p.id) } }) { Avatar(p.image_path, 46.dp, ring = Color.White) }
            }
            RailButton(if (liked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, if (liked) "Liked" else "Like", if (liked) c.like else Color.White) { like(!liked) }
            RailButton(Icons.Outlined.LocalFireDepartment, (s.o_counter ?: 0).toString(), Color.White) {
                scope.launch { runCatching { repo.addO(s.id) }.onSuccess { onChanged(s.copy(o_counter = it)) } }
            }
            s.rating100?.takeIf { it < 100 }?.let { RailButton(Icons.Filled.Star, Fmt.stars(it), c.star) {} }
            RailButton(if (muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp, if (muted) "Muted" else "Sound", Color.White, onMute)
            RailButton(Icons.Filled.OpenInFull, "Full", Color.White, onOpen)
        }
        // caption
        Column(Modifier.align(Alignment.BottomStart).padding(start = 14.dp, end = 80.dp, bottom = 22.dp).widthIn(max = 520.dp)) {
            val who = s.studio?.name ?: s.performers.firstOrNull()?.name
            if (item.label != null || who != null) {
                Text(item.label ?: "@${who!!.replace(" ", "").lowercase()}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp,
                    modifier = Modifier.pointerInput(s.id) { detectTapGestures { s.studio?.let { onStudio(it.id) } ?: s.performers.firstOrNull()?.let { onPerformer(it.id) } } })
            }
            Text(s.displayTitle, color = Color.White, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (s.performers.isNotEmpty()) Text(s.performers.joinToString(", ") { it.name }, color = Color(0xDDFFFFFF), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (s.tags.isNotEmpty()) {
                Text(s.tags.take(5).joinToString("  ") { "#" + it.name.replace(" ", "") }, color = Color(0xBBFFFFFF), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.pointerInput(s.id) { detectTapGestures { s.tags.firstOrNull()?.let { onTag(it.id) } } })
            }
        }
        // progress
        if (active && state.duration > 0) {
            var drag by remember { mutableStateOf<Float?>(null) }
            val frac = drag ?: (state.position.toFloat() / state.duration).coerceIn(0f, 1f)
            Slider(
                value = frac, onValueChange = { drag = it }, onValueChangeFinished = { drag?.let { player.seekTo((it * state.duration).toLong()) }; drag = null },
                colors = androidx.compose.material3.SliderDefaults.colors(thumbColor = if (drag != null) Color.White else Color.Transparent, activeTrackColor = Color.White, inactiveTrackColor = Color(0x44FFFFFF)),
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(20.dp).padding(horizontal = 4.dp),
            )
        }
    }
}

@Composable
private fun RailButton(icon: ImageVector, label: String, tint: Color, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.pointerInput(label) { detectTapGestures { onClick() } }) {
        Icon(icon, label, tint = tint, modifier = Modifier.size(32.dp))
        Text(label, color = Color.White, fontSize = 11.sp)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ShortsSettingsSheet(s: AppSettings, onReshuffle: () -> Unit, onDismiss: () -> Unit) {
    val c = Matte.colors
    val container = StashApp.container
    fun set(f: (AppSettings) -> AppSettings) { container.scope.launch { container.prefs.update(f) } }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = c.surface) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
            Text("Shorts", style = MaterialTheme.typography.titleLarge, color = c.textStrong)
            Spacer(Modifier.height(10.dp))
            Text("Show", color = c.muted)
            Spacer(Modifier.height(6.dp))
            ChipFlow { SOURCES.forEach { (k, l) -> MatteChip(l, selected = s.shortsSource == k, onClick = { set { it.copy(shortsSource = k) } }) } }
            if (s.shortsSource == "short") {
                Spacer(Modifier.height(10.dp))
                Text("Clips up to ${s.shortsMaxMinutes} min", color = c.muted)
                Slider(s.shortsMaxMinutes.toFloat(), { v -> set { it.copy(shortsMaxMinutes = v.toInt()) } }, valueRange = 1f..20f, steps = 18)
            }
            if (s.shortsSource == "tag") {
                Spacer(Modifier.height(10.dp))
                Text("Scenes with all of these tags", color = c.muted)
                EntityPicker(s.shortsTagIds.split(',').filter { it.isNotBlank() }, { ids -> set { it.copy(shortsTagIds = ids.joinToString(",")) } }) { q ->
                    container.repo.tagsByName(q).map { it.id to it.name }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text("Order", color = c.muted)
            Spacer(Modifier.height(6.dp))
            ChipFlow {
                listOf("random" to "Shuffle", "created_at" to "Newest", "rating" to "Top rated", "play_count" to "Most played", "last_played_at" to "Recently played").forEach { (k, l) ->
                    MatteChip(l, selected = s.shortsSort == k, onClick = { set { it.copy(shortsSort = k) } })
                }
            }
            Toggle("Loop each clip", s.shortsLoop, "Off: move to the next one when a clip ends") { v -> set { it.copy(shortsLoop = v) } }
            Toggle("Start muted", s.shortsMuted) { v -> set { it.copy(shortsMuted = v) } }
            TextButton(onClick = { onReshuffle(); onDismiss() }) { Text("Reshuffle now") }
            Spacer(Modifier.height(24.dp))
        }
    }
}
