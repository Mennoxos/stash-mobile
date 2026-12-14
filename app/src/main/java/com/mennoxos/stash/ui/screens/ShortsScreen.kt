package com.mennoxos.stash.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.width
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import com.mennoxos.stash.ui.components.pressable
import com.mennoxos.stash.ui.components.rememberHaptics
import com.mennoxos.stash.ui.theme.Motion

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

/** A source tab in the top bar: bold with an accent bar under it when selected; it scrolls itself into view. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun TopChip(label: String, on: Boolean, onClick: () -> Unit) {
    val bring = remember { BringIntoViewRequester() }
    LaunchedEffect(on) { if (on) runCatching { bring.bringIntoView() } }
    val bar by animateDpAsState(if (on) 18.dp else 0.dp, Motion.bouncy(), label = "tabBar")
    val alpha by animateFloatAsState(if (on) 1f else 0.65f, label = "tabAlpha")
    Column(
        Modifier.bringIntoViewRequester(bring).clip(RoundedCornerShape(12.dp)).pressable(onClick, pressedScale = 0.9f).padding(horizontal = 10.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(label, color = Color.White.copy(alpha = alpha), fontWeight = if (on) FontWeight.ExtraBold else FontWeight.Medium, fontSize = 15.sp, style = TextStyle(shadow = OverlayShadow))
        Spacer(Modifier.height(3.dp))
        Box(Modifier.width(bar).height(3.dp).clip(CircleShape).background(Matte.colors.accent))
    }
}

/** Soft shadow that keeps white text readable on bright video. */
internal val OverlayShadow = Shadow(Color(0x99000000), Offset(0f, 2f), 6f)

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
    var holding by remember { mutableStateOf(false) }
    val haptic = rememberHaptics()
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
                onLongPress = {
                    if (state.isPlaying) { holding = true; player.setSpeed(2f); haptic(HapticFeedbackType.LongPress) }
                },
                onPress = {
                    tryAwaitRelease()
                    if (holding) { holding = false; player.setSpeed(1f) }
                },
                onDoubleTap = { o ->
                    heartAt = o
                    haptic(HapticFeedbackType.LongPress)
                    onDoubleTap()
                    scope.launch { heart.snapTo(1f); heart.animateTo(0f, tween(900)) }
                },
            )
        },
    ) {
        // Poster until the first frame, so swiping never shows black.
        StashImage(item.poster, Modifier.fillMaxSize(), contentScale = if (item.portrait) ContentScale.Crop else ContentScale.Fit, crossfade = false)
        if (active || loaded) {
            VideoSurface(player, Modifier.fillMaxSize().graphicsLayer { alpha = if (showVideo) 1f else 0f }, zoom = item.portrait, keepScreenOn = active)
        }
        AnimatedVisibility(paused && active, enter = scaleIn(initialScale = 1.6f) + fadeIn(), exit = scaleOut(targetScale = 0.6f) + fadeOut(), modifier = Modifier.align(Alignment.Center)) {
            Box(Modifier.size(84.dp).clip(CircleShape).background(Color(0x55000000)), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.PlayArrow, null, tint = Color.White, modifier = Modifier.size(56.dp))
            }
        }
        AnimatedVisibility(holding, enter = fadeIn() + slideInVertically { -it }, exit = fadeOut(), modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 64.dp)) {
            Text("2× speed", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0x88000000)).padding(horizontal = 14.dp, vertical = 6.dp))
        }
        if (active && state.buffering) CircularProgressIndicator(Modifier.align(Alignment.Center).size(36.dp), color = Color.White, strokeWidth = 2.dp)
        state.error?.takeIf { active }?.let { Text(it, color = Color.White, modifier = Modifier.align(Alignment.Center).padding(32.dp)) }
        if (heart.value > 0f) {
            val t = 1f - heart.value
            val sizePx = with(LocalDensity.current) { 120.dp.roundToPx() }
            // Main heart pops in, then floats up and fades; small hearts burst outwards.
            Icon(Icons.Filled.Favorite, null, tint = c.like,
                modifier = Modifier.offset { IntOffset(heartAt.x.toInt() - sizePx / 2, heartAt.y.toInt() - sizePx / 2 - (t * 120).toInt()) }.size(120.dp)
                    .graphicsLayer {
                        val pop = if (t < 0.2f) 0.4f + t / 0.2f * 0.8f else 1.2f - (t - 0.2f) * 0.25f
                        scaleX = pop; scaleY = pop; alpha = heart.value.coerceAtMost(1f); rotationZ = -12f + t * 8f
                    })
            for (k in 0 until 6) {
                val ang = Math.toRadians(k * 60.0 - 90.0)
                val dist = t * 160f
                Icon(Icons.Filled.Favorite, null, tint = if (k % 2 == 0) c.like else c.accent,
                    modifier = Modifier.offset { IntOffset((heartAt.x + Math.cos(ang) * dist).toInt() - 24, (heartAt.y + Math.sin(ang) * dist).toInt() - 24) }
                        .size(28.dp).graphicsLayer { alpha = heart.value; scaleX = 0.5f + heart.value * 0.5f; scaleY = scaleX })
            }
        }
        Box(Modifier.fillMaxWidth().height(320.dp).align(Alignment.BottomCenter).background(Brush.verticalGradient(listOf(Color.Transparent, Color(0x66000000), Color(0xDD000000)))))
        Box(Modifier.fillMaxWidth().height(140.dp).align(Alignment.TopCenter).background(Brush.verticalGradient(listOf(Color(0x88000000), Color.Transparent))))
        overlay()
        // progress
        if (active && state.duration > 0) ShortProgress(player, state.position, state.duration, Modifier.align(Alignment.BottomCenter))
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
        Column(Modifier.align(Alignment.BottomEnd).padding(end = 8.dp, bottom = 28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            s.performers.firstOrNull()?.let { p ->
                Box(Modifier.pointerInput(p.id) { detectTapGestures { onPerformer(p.id) } }) { Avatar(p.image_path, 50.dp, gradientRing = true) }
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
                Text(item.label ?: "@${who!!.replace(" ", "").lowercase()}", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, style = TextStyle(shadow = OverlayShadow),
                    modifier = Modifier.pointerInput(s.id) { detectTapGestures { s.studio?.let { onStudio(it.id) } ?: s.performers.firstOrNull()?.let { onPerformer(it.id) } } })
            }
            var more by remember { mutableStateOf(false) }
            Text(s.displayTitle, color = Color.White, fontSize = 14.sp, maxLines = if (more) 6 else 2, overflow = TextOverflow.Ellipsis, style = TextStyle(shadow = OverlayShadow),
                modifier = Modifier.animateContentSize().pointerInput(s.id) { detectTapGestures { more = !more } })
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
    val pop = remember { Animatable(1f) }
    LaunchedEffect(tint) { if (tint != Color.White) { pop.snapTo(0.6f); pop.animateTo(1f, Motion.bouncy()) } }
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.pressable(onClick, pressedScale = 0.85f)) {
        Box(Modifier.size(48.dp).clip(CircleShape).background(Color(0x40000000)), contentAlignment = Alignment.Center) {
            Icon(icon, label, tint = tint, modifier = Modifier.size(28.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value })
        }
        Spacer(Modifier.height(2.dp))
        Text(label, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, style = TextStyle(shadow = OverlayShadow))
    }
}

/** Thin progress line; drag it to scrub (it thickens and shows the time while dragging). */
@Composable
private fun ShortProgress(player: StashPlayer, position: Long, duration: Long, modifier: Modifier = Modifier) {
    val c = Matte.colors
    var drag by remember { mutableStateOf<Float?>(null) }
    val frac = drag ?: (position.toFloat() / duration).coerceIn(0f, 1f)
    val h by animateDpAsState(if (drag != null) 6.dp else 2.5.dp, label = "progH")
    Box(
        modifier.fillMaxWidth().height(28.dp).pointerInput(duration) {
            detectHorizontalDragGestures(
                onDragStart = { o -> drag = (o.x / size.width).coerceIn(0f, 1f) },
                onDragEnd = { drag?.let { player.seekTo((it * duration).toLong()) }; drag = null },
                onDragCancel = { drag = null },
            ) { change, _ -> change.consume(); drag = (change.position.x / size.width).coerceIn(0f, 1f) }
        },
        contentAlignment = Alignment.BottomStart,
    ) {
        if (drag != null) {
            Text("${Fmt.durationMs((frac * duration).toLong())} / ${Fmt.durationMs(duration)}", color = Color.White, fontWeight = FontWeight.Bold,
                style = TextStyle(shadow = OverlayShadow), modifier = Modifier.align(Alignment.TopCenter).offset(y = (-36).dp))
        }
        Box(Modifier.fillMaxWidth().height(h).background(Color(0x40FFFFFF))) {
            Box(Modifier.fillMaxWidth(frac).height(h).background(if (drag != null) c.accent else Color.White))
        }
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
