package com.mennoxos.stash.ui.screens

import android.Manifest
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.Download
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mennoxos.stash.StashApp
import com.mennoxos.stash.data.AppSettings
import com.mennoxos.stash.data.Scene
import com.mennoxos.stash.data.Scope
import com.mennoxos.stash.player.StashPlayer
import com.mennoxos.stash.player.VideoSurface
import com.mennoxos.stash.shorts.REDGIFS
import com.mennoxos.stash.shorts.RedGifsShort
import com.mennoxos.stash.shorts.STASH_FEEDS
import com.mennoxos.stash.shorts.ShortItem
import com.mennoxos.stash.shorts.ShortsViewModel
import com.mennoxos.stash.shorts.StashShort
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
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/** Every feed in the top bar: Stash feeds, then RedGifs. */
private val SOURCES = STASH_FEEDS + (REDGIFS to "RedGifs")

internal fun setSettings(f: (AppSettings) -> AppSettings) {
    val c = StashApp.container
    c.scope.launch { c.prefs.update(f) }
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
    var search by remember { mutableStateOf(false) }
    var visible by remember { mutableStateOf(true) }
    val download = rememberDownloader()
    val redgifsMode = !scope.isSet && settings.shortsSource == REDGIFS

    LaunchedEffect(pager, items.isNotEmpty()) {
        snapshotFlow { pager.settledPage }.distinctUntilChanged().collect { if (visible && items.isNotEmpty()) vm.onPage(it) }
    }
    // A new feed starts at the top.
    LaunchedEffect(items.firstOrNull()?.key) { if (pager.currentPage != 0 && items.isNotEmpty()) pager.scrollToPage(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { visible = false; vm.pauseAll(); StashApp.container.reporter.stop(); vm.players.forEach { it.reportPlayback = false } }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { visible = true; if (items.isNotEmpty()) vm.onPage(pager.settledPage) }
    DisposableEffect(Unit) { onDispose { vm.pauseAll(); StashApp.container.reporter.stop(); vm.players.forEach { it.reportPlayback = false } } }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        when {
            items.isEmpty() && loading -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = Color.White, strokeWidth = 2.dp)
            items.isEmpty() && error != null -> ErrorBox(error!!, { vm.reshuffle() })
            items.isEmpty() -> Column(Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(emptyText(redgifsMode, settings), color = Color.White)
                TextButton(onClick = { sheet = true }) { Text("Change what's shown", color = Matte.colors.accent) }
            }
            else -> VerticalPager(
                state = pager,
                beyondViewportPageCount = 1,
                key = { items.getOrNull(it)?.key ?: it },
                modifier = Modifier.fillMaxSize(),
            ) { index ->
                val item = items[index]
                val player = vm.playerFor(index)
                val active = pager.settledPage == index
                val onMute = {
                    setSettings { s -> s.copy(shortsMuted = !s.shortsMuted) }
                    vm.setMuted(!settings.shortsMuted)
                }
                val onEnded = {
                    if (!settings.shortsLoop || (item is StashShort && item.end != null)) {
                        StashApp.container.scope.launch { if (index + 1 < items.size) pager.animateScrollToPage(index + 1) }
                    }
                }
                when (item) {
                    is StashShort -> StashShortPage(
                        item = item, player = player, active = active, muted = settings.shortsMuted,
                        onMute = onMute,
                        onOpen = { vm.pauseAll(); nav.scene(item.scene.id, player.exo.currentPosition / 1000.0) },
                        onPerformer = { nav.performer(it) },
                        onStudio = { nav.studio(it) },
                        onTag = { nav.tag(it) },
                        onChanged = vm::update,
                        onDownload = { download(item) },
                        onEnded = onEnded,
                    )
                    is RedGifsShort -> RedGifsShortPage(
                        item = item, player = player, active = active, settings = settings,
                        onMute = onMute,
                        onDownload = { download(item) },
                        onEnded = onEnded,
                    )
                }
            }
        }
        // top bar
        Column(Modifier.fillMaxWidth().statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                if (!isTab) IconButton(onClick = { nav.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White) }
                if (scope.isSet) {
                    Text(scope.name.ifEmpty { "Shorts" }, color = Color.White, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f).padding(start = 8.dp))
                } else {
                    Box(Modifier.weight(1f)) {
                        ChipScroller(contentPadding = PaddingValues(horizontal = 8.dp)) {
                            SOURCES.forEach { (k, l) -> TopChip(l, settings.shortsSource == k) { setSettings { it.copy(shortsSource = k) } } }
                        }
                    }
                }
                IconButton(onClick = { sheet = true }) { Icon(Icons.Filled.Tune, "Shorts settings", tint = Color.White) }
            }
            if (redgifsMode) RedGifsFeedBar(settings, onSearch = { search = true })
        }
    }
    if (sheet) ShortsSettingsSheet(settings, onReshuffle = { vm.reshuffle() }) { sheet = false }
    if (search) RedGifsSearchDialog(settings.redgifsQuery, onDismiss = { search = false }) { q ->
        search = false
        setSettings { it.copy(redgifsFeed = if (q.isBlank()) "trending" else "search", redgifsQuery = q.trim()) }
    }
}

private fun emptyText(redgifs: Boolean, s: AppSettings) = when {
    !redgifs -> "Nothing to swipe through here."
    s.redgifsFeed == "following" -> "Follow creators from their clips and their newest posts show up here."
    s.redgifsFeed == "saved" -> "Double-tap a clip or tap the heart to save it here."
    else -> "No clips found."
}

/** A source chip in the top bar; the selected one scrolls itself into view. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun TopChip(label: String, on: Boolean, onClick: () -> Unit) {
    val bring = remember { BringIntoViewRequester() }
    LaunchedEffect(on) { if (on) runCatching { bring.bringIntoView() } }
    Text(label, color = if (on) Color.White else Color(0xAAFFFFFF), fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
        modifier = Modifier.bringIntoViewRequester(bring).clip(RoundedCornerShape(50)).then(
            Modifier.pointerInput(label) { detectTapGestures { onClick() } },
        ).padding(horizontal = 10.dp, vertical = 6.dp))
}

/** Returns a function that downloads a short, asking for storage permission first on Android 9 and older. */
@Composable
private fun rememberDownloader(): (ShortItem) -> Unit {
    val context = LocalContext.current
    val downloads = StashApp.container.downloads
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<ShortItem?>(null) }
    fun start(item: ShortItem) {
        scope.launch {
            runCatching {
                when (item) {
                    is RedGifsShort -> downloads.redGifs(item.gif)
                    is StashShort -> downloads.scene(item.scene)
                }
            }.onSuccess { Toast.makeText(context, "Downloading to Movies/Stash", Toast.LENGTH_SHORT).show() }
                .onFailure { Toast.makeText(context, it.message ?: "Couldn't start the download", Toast.LENGTH_LONG).show() }
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val item = pending
        pending = null
        if (granted && item != null) start(item)
        else if (!granted) Toast.makeText(context, "Storage permission is needed to save videos", Toast.LENGTH_LONG).show()
    }
    return { item ->
        if (downloads.needsPermission) {
            pending = item
            permission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            start(item)
        }
    }
}

/**
 * What every short shares: the video over its poster, tap to pause, double-tap to like with a
 * heart burst, the bottom shade and a seekable progress line. [overlay] draws the rail and caption.
 */
@Composable
internal fun ShortFrame(
    item: ShortItem,
    player: StashPlayer,
    active: Boolean,
    onDoubleTap: () -> Unit,
    onEnded: () -> Unit,
    end: Double? = null,
    overlay: @Composable BoxScope.() -> Unit,
) {
    val c = Matte.colors
    val state by player.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var paused by remember { mutableStateOf(false) }
    val heart = remember { Animatable(0f) }
    var heartAt by remember { mutableStateOf(Offset.Zero) }
    val loaded = player.tag == item.key
    val showVideo = active && loaded && (state.position > 0 || state.isPlaying)

    LaunchedEffect(active, state.ended) { if (active && state.ended) onEnded() }
    // Marker clips stop at their end and move on.
    LaunchedEffect(active, state.position) {
        if (active && end != null && state.position / 1000.0 >= end) { player.pause(); onEnded() }
    }

    Box(
        Modifier.fillMaxSize().background(Color.Black).pointerInput(item.key) {
            detectTapGestures(
                onTap = { if (state.error != null) player.retry() else { player.togglePlay(); paused = !player.exo.playWhenReady } },
                onDoubleTap = { o ->
                    heartAt = o
                    onDoubleTap()
                    scope.launch { heart.snapTo(1f); heart.animateTo(0f, tween(700)) }
                },
            )
        },
    ) {
        // Poster until the first frame, so swiping never shows black.
        StashImage(item.poster, Modifier.fillMaxSize(), contentScale = if (item.portrait) ContentScale.Crop else ContentScale.Fit, crossfade = false)
        if (active || loaded) {
            VideoSurface(player, Modifier.fillMaxSize().graphicsLayer { alpha = if (showVideo) 1f else 0f }, zoom = item.portrait, keepScreenOn = active)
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
        overlay()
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
private fun StashShortPage(
    item: StashShort,
    player: StashPlayer,
    active: Boolean,
    muted: Boolean,
    onMute: () -> Unit,
    onOpen: () -> Unit,
    onPerformer: (String) -> Unit,
    onStudio: (String) -> Unit,
    onTag: (String) -> Unit,
    onChanged: (Scene) -> Unit,
    onDownload: () -> Unit,
    onEnded: () -> Unit,
) {
    val c = Matte.colors
    val s = item.scene
    val scope = rememberCoroutineScope()
    val repo = StashApp.container.repo
    val downloaded by StashApp.container.downloads.downloaded.collectAsStateWithLifecycle()
    val liked = (s.rating100 ?: 0) >= 100

    fun like(on: Boolean) {
        val r = if (on) 100 else null
        onChanged(s.copy(rating100 = r))
        scope.launch { runCatching { repo.rateScene(s.id, r) } }
    }

    ShortFrame(item, player, active, onDoubleTap = { if (!liked) like(true) }, onEnded = onEnded, end = item.end) {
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
            val saved = "scene:" + s.id in downloaded
            RailButton(if (saved) Icons.Filled.DownloadDone else Icons.Outlined.Download, if (saved) "Saved" else "Save", Color.White, onDownload)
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
    }
}

@Composable
internal fun RailButton(icon: ImageVector, label: String, tint: Color, onClick: () -> Unit) {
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
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = c.surface) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
            Text("Shorts", style = MaterialTheme.typography.titleLarge, color = c.textStrong)
            Spacer(Modifier.height(10.dp))
            Text("Show", color = c.muted)
            Spacer(Modifier.height(6.dp))
            ChipFlow { SOURCES.forEach { (k, l) -> MatteChip(l, selected = s.shortsSource == k, onClick = { setSettings { it.copy(shortsSource = k) } }) } }
            if (s.shortsSource == REDGIFS) {
                RedGifsSettings(s)
            } else {
                if (s.shortsSource == "short") {
                    Spacer(Modifier.height(10.dp))
                    Text("Clips up to ${s.shortsMaxMinutes} min", color = c.muted)
                    Slider(s.shortsMaxMinutes.toFloat(), { v -> setSettings { it.copy(shortsMaxMinutes = v.toInt()) } }, valueRange = 1f..20f, steps = 18)
                }
                if (s.shortsSource == "tag") {
                    Spacer(Modifier.height(10.dp))
                    Text("Scenes with all of these tags", color = c.muted)
                    EntityPicker(s.shortsTagIds.split(',').filter { it.isNotBlank() }, { ids -> setSettings { it.copy(shortsTagIds = ids.joinToString(",")) } }) { q ->
                        container.repo.tagsByName(q).map { it.id to it.name }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text("Order", color = c.muted)
                Spacer(Modifier.height(6.dp))
                ChipFlow {
                    listOf("random" to "Shuffle", "created_at" to "Newest", "rating" to "Top rated", "play_count" to "Most played", "last_played_at" to "Recently played").forEach { (k, l) ->
                        MatteChip(l, selected = s.shortsSort == k, onClick = { setSettings { it.copy(shortsSort = k) } })
                    }
                }
            }
            Toggle("Loop each clip", s.shortsLoop, "Off: move to the next one when a clip ends") { v -> setSettings { it.copy(shortsLoop = v) } }
            Toggle("Start muted", s.shortsMuted) { v -> setSettings { it.copy(shortsMuted = v) } }
            TextButton(onClick = { onReshuffle(); onDismiss() }) { Text(if (s.shortsSource == REDGIFS) "Reload now" else "Reshuffle now") }
            Spacer(Modifier.height(24.dp))
        }
    }
}
