package com.mennoxos.stash.ui.screens

import android.app.Application
import android.content.Intent
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.border
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.PlaylistAddCheck
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.mennoxos.stash.ui.components.ActionButton
import com.mennoxos.stash.ui.components.Badge
import com.mennoxos.stash.ui.components.ChipScroller
import com.mennoxos.stash.ui.components.EntityTile
import com.mennoxos.stash.ui.components.SharedKeys
import com.mennoxos.stash.ui.components.appear
import com.mennoxos.stash.ui.components.pressable
import com.mennoxos.stash.ui.components.sharedMedia
import android.content.pm.ActivityInfo
import android.util.Rational
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material.icons.outlined.Swipe
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mennoxos.stash.MainActivity
import com.mennoxos.stash.StashApp
import com.mennoxos.stash.data.ListQuery
import com.mennoxos.stash.data.Marker
import com.mennoxos.stash.data.Scene
import com.mennoxos.stash.data.Scope
import com.mennoxos.stash.data.Sorts
import com.mennoxos.stash.data.Tag
import com.mennoxos.stash.player.SpriteSheet
import com.mennoxos.stash.player.Sprites
import com.mennoxos.stash.player.StashPlayer
import com.mennoxos.stash.player.StashVideoPlayer
import com.mennoxos.stash.ui.components.ChipFlow
import com.mennoxos.stash.ui.components.EntityPicker
import com.mennoxos.stash.ui.components.ErrorBox
import com.mennoxos.stash.ui.components.Fmt
import com.mennoxos.stash.ui.components.KeyValue
import com.mennoxos.stash.ui.components.LoadingBox
import com.mennoxos.stash.ui.components.MatteCard
import com.mennoxos.stash.ui.components.MatteChip
import com.mennoxos.stash.ui.components.PerformerAvatarTile
import com.mennoxos.stash.ui.components.RatingStars
import com.mennoxos.stash.ui.components.SceneRowCard
import com.mennoxos.stash.ui.components.SectionHeader
import com.mennoxos.stash.ui.components.StashImage
import com.mennoxos.stash.ui.nav.Nav
import com.mennoxos.stash.ratings.RKind
import com.mennoxos.stash.ratings.RatingsPanel
import com.mennoxos.stash.ui.theme.Matte
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class SceneViewModel(app: Application) : AndroidViewModel(app) {
    private val c = StashApp.container
    val scene = MutableStateFlow<Scene?>(null)
    val error = MutableStateFlow<String?>(null)
    val sprites = MutableStateFlow<SpriteSheet?>(null)
    val related = MutableStateFlow<List<Scene>>(emptyList())
    val heat = MutableStateFlow<com.mennoxos.stash.data.HeatMap?>(null)
    val player = StashPlayer(app, source = "player")
    private var loadedId: String? = null

    /** Sleep timer: when it fires the video pauses. [sleepAtEnd] stops after this scene instead. */
    val sleepAt = MutableStateFlow<Long?>(null)
    val sleepAtEnd = MutableStateFlow(false)
    private var sleepJob: kotlinx.coroutines.Job? = null

    fun setSleep(minutes: Int?, endOfScene: Boolean = false) {
        sleepJob?.cancel()
        sleepAtEnd.value = endOfScene
        sleepAt.value = minutes?.let { System.currentTimeMillis() + it * 60_000L }
        if (minutes != null) sleepJob = viewModelScope.launch {
            kotlinx.coroutines.delay(minutes * 60_000L)
            player.pause()
            sleepAt.value = null
        }
    }

    fun load(id: String, startAt: Double?) {
        if (loadedId == id) return
        loadedId = id
        error.value = null
        viewModelScope.launch {
            try {
                val s = c.repo.scene(id) ?: throw IllegalStateException("Scene not found")
                scene.value = s
                // Opening a queued scene takes it off the queue.
                c.queue.remove(s.id)
                val settings = c.settings.value
                val start = startAt ?: if (settings.resumePlayback) (s.resume_time ?: 0.0).let { if (s.duration > 0 && it > s.duration - 5) 0.0 else it } else 0.0
                player.load(s, start, play = settings.autoplay, preferDirect = settings.preferDirect)
                launch { sprites.value = Sprites.load(s.paths.vtt, s.paths.sprite) }
                if (settings.heatBar) launch { heat.value = runCatching { c.heat.load(s.id, s.duration) }.getOrNull() }
                launch {
                    val p = s.performers.firstOrNull()
                    val scope = when {
                        p != null -> Scope("performer", p.id, p.name)
                        s.studio != null -> Scope("studio", s.studio.id, s.studio.name)
                        else -> null
                    }
                    if (scope != null) related.value = runCatching {
                        c.repo.findScenes(ListQuery(scope = scope, sort = Sorts.randomKey()), 1, 13).items.filter { it.id != s.id }.take(12)
                    }.getOrDefault(emptyList())
                }
            } catch (e: Exception) {
                error.value = e.message ?: "Couldn't load the scene"
            }
        }
    }

    fun update(f: (Scene) -> Scene) { scene.value = scene.value?.let(f) }

    /** Re-reads the scene after an edit, without touching the player. */
    fun refresh() {
        val id = loadedId ?: return
        viewModelScope.launch { runCatching { c.repo.scene(id) }.getOrNull()?.let { fresh -> scene.value = fresh } }
    }

    fun rate(r: Int?) {
        val s = scene.value ?: return
        update { it.copy(rating100 = r) }
        viewModelScope.launch { runCatching { c.repo.rateScene(s.id, r) } }
    }

    fun addO(add: Boolean) {
        val s = scene.value ?: return
        viewModelScope.launch {
            runCatching { if (add) c.repo.addO(s.id) else c.repo.removeO(s.id) }.onSuccess { n -> update { it.copy(o_counter = n) } }
            if (add && c.settings.value.heatBar) {
                // An O marks a moment: it warms the heat bar there.
                val at = player.exo.currentPosition / 1000.0
                if (at > 0) runCatching { c.heat.recordO(s.id, at); heat.value = c.heat.load(s.id, s.duration) }
            }
        }
    }

    fun toggleOrganized() {
        val s = scene.value ?: return
        val v = !s.organized
        update { it.copy(organized = v) }
        viewModelScope.launch { runCatching { c.repo.setOrganized(s.id, v) } }
    }

    fun addMarker(title: String, tagId: String, seconds: Double, onDone: () -> Unit) {
        val s = scene.value ?: return
        viewModelScope.launch {
            runCatching { c.repo.createMarker(s.id, seconds, title, tagId) }.onSuccess {
                c.repo.scene(s.id)?.let { fresh -> update { it.copy(scene_markers = fresh.scene_markers) } }
                onDone()
            }
        }
    }

    override fun onCleared() {
        player.release()
    }
}

@Composable
fun SceneScreen(nav: Nav, activity: MainActivity, id: String, startAt: Double?) {
    val vm: SceneViewModel = viewModel(key = "scene:$id")
    LaunchedEffect(id) { vm.load(id, startAt) }
    val scene by vm.scene.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val sprites by vm.sprites.collectAsStateWithLifecycle()
    val related by vm.related.collectAsStateWithLifecycle()
    val pstate by vm.player.state.collectAsStateWithLifecycle()
    val heatMap by vm.heat.collectAsStateWithLifecycle()
    val settings by StashApp.container.settings.collectAsStateWithLifecycle()
    var fullscreen by rememberSaveable { mutableStateOf(false) }
    val config = LocalConfiguration.current
    val landscape = config.screenWidthDp > config.screenHeightDp
    val view = LocalView.current
    // The card this scene was opened from morphs into the player.
    val sharedKey = remember(id) { SharedKeys.take("scene", id) }

    // Fullscreen: hide system bars, and turn the phone for landscape videos.
    val immersive = fullscreen || landscape || activity.inPip
    DisposableEffect(immersive) {
        val window = activity.window
        val ctl = WindowCompat.getInsetsController(window, view)
        if (immersive) {
            ctl.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            ctl.hide(WindowInsetsCompat.Type.systemBars())
        } else ctl.show(WindowInsetsCompat.Type.systemBars())
        onDispose {
            ctl.show(WindowInsetsCompat.Type.systemBars())
            // Brightness set by the swipe gesture only lasts while watching.
            window.attributes = window.attributes.apply { screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE }
        }
    }
    DisposableEffect(fullscreen, pstate.videoWidth, pstate.videoHeight) {
        if (fullscreen) {
            val portraitVideo = pstate.videoHeight > pstate.videoWidth && pstate.videoWidth > 0
            activity.requestedOrientation = if (portraitVideo) ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
        onDispose { activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }
    }
    // Picture-in-picture when leaving the app mid-video.
    DisposableEffect(pstate.isPlaying, pstate.videoWidth, pstate.videoHeight) {
        activity.pipAspect = if (pstate.isPlaying && pstate.videoWidth > 0) Rational(pstate.videoWidth, pstate.videoHeight.coerceAtLeast(1)) else null
        onDispose { activity.pipAspect = null }
    }
    LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_STOP) {
        if (!activity.inPip && !activity.isInPictureInPictureMode) vm.player.pause()
    }
    BackHandler(enabled = fullscreen) { fullscreen = false }

    val s = scene
    if (s == null) {
        Column(Modifier.fillMaxSize().background(Matte.colors.bg)) {
            // While loading, show the card's picture so the open animation flies a picture, not a spinner.
            val peek = remember(id) { SharedKeys.peek<Scene>("scene", id) }
            Box(Modifier.background(Color.Black).statusBarsPadding()) {
                Box(Modifier.fillMaxWidth().aspectRatio(peek?.file?.let { if (it.width > 0 && it.height > 0) it.width.toFloat() / it.height else null }?.coerceAtLeast(0.5f) ?: (16f / 9f)).sharedMedia(sharedKey)) {
                    if (peek != null) StashImage(peek.paths.screenshot, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                    if (error == null) Box(Modifier.align(Alignment.Center).size(64.dp).clip(CircleShape).background(Color(0x66000000)), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 3.dp, modifier = Modifier.size(32.dp))
                    }
                }
            }
            if (error != null) ErrorBox(error!!, onRetry = null)
        }
        return
    }

    // What plays when this one ends: your queue first, then a "more with" pick. Not when the
    // sleep timer is set to stop after this scene.
    val queued = rememberQueuedScenes()
    val sleepAtEnd by vm.sleepAtEnd.collectAsStateWithLifecycle()
    val next = if (sleepAtEnd) null else queued?.firstOrNull { it.id != s.id } ?: related.firstOrNull()
    val playerView: @Composable (Modifier) -> Unit = { m ->
        Box(m) {
            StashVideoPlayer(
                player = vm.player, title = s.displayTitle, markers = s.scene_markers, sprites = sprites,
                fullscreen = immersive, onFullscreen = { fullscreen = it }, onBack = { if (fullscreen) fullscreen = false else nav.back() },
                seekSeconds = settings.seekSeconds, modifier = Modifier.fillMaxSize(), minimal = activity.inPip,
                upNext = next, onNext = next?.let { n -> { nav.replaceScene(n.id) } },
                heat = heatMap,
            )
            // Poster until the first frame, so the open animation lands on a picture, not black.
            val started = pstate.position > 0 || pstate.isPlaying || pstate.error != null
            AnimatedVisibility(!started, enter = fadeIn(), exit = fadeOut(tween(400)), modifier = Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    StashImage(s.paths.screenshot, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                    if (pstate.buffering || !settings.autoplay) {
                        Box(Modifier.align(Alignment.Center).size(64.dp).clip(CircleShape).background(Color(0x66000000)).clickable { vm.player.togglePlay() }, contentAlignment = Alignment.Center) {
                            if (pstate.buffering) CircularProgressIndicator(color = Color.White, strokeWidth = 3.dp, modifier = Modifier.size(32.dp))
                            else Icon(Icons.Rounded.PlayArrow, "Play", tint = Color.White, modifier = Modifier.size(40.dp))
                        }
                    }
                }
            }
        }
    }

    if (immersive) {
        playerView(Modifier.fillMaxSize())
        return
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(Matte.colors.bg)) {
        val aspect = s.file?.let { if (it.width > 0 && it.height > 0) it.width.toFloat() / it.height else null } ?: (16f / 9f)
        val maxPlayerH = maxHeight * 0.62f
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.background(Color.Black).statusBarsPadding()) {
                playerView(Modifier.fillMaxWidth().aspectRatio(aspect.coerceAtLeast(0.5f)).heightIn(max = maxPlayerH).sharedMedia(sharedKey))
            }
            SceneDetails(s, vm, nav)
        }
    }
}

@Composable
private fun SceneDetails(s: Scene, vm: SceneViewModel, nav: Nav) {
    val c = Matte.colors
    val context = LocalContext.current
    val related by vm.related.collectAsStateWithLifecycle()
    val ps by vm.player.state.collectAsStateWithLifecycle()
    var markerDialog by remember { mutableStateOf(false) }
    var sleepDialog by remember { mutableStateOf(false) }
    val queueIds by StashApp.container.queue.ids.collectAsStateWithLifecycle()
    val sleepAt by vm.sleepAt.collectAsStateWithLifecycle()
    val sleepAtEnd by vm.sleepAtEnd.collectAsStateWithLifecycle()
    if (sleepDialog) SleepDialog(on = sleepAt != null || sleepAtEnd, onPick = { m, end -> vm.setSleep(m, end); sleepDialog = false }) { sleepDialog = false }
    var editing by remember { mutableStateOf(false) }
    if (editing) SceneEditSheet(s.id, onSaved = { vm.refresh() }, onDismiss = { editing = false })
    var expanded by remember { mutableStateOf(false) }
    var showFile by remember { mutableStateOf(false) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 40.dp)) {
        item {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp).appear(0)) {
                Text(s.displayTitle, style = MaterialTheme.typography.headlineSmall, color = c.textStrong)
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    s.studio?.let { st ->
                        Text(st.name, color = c.accent, fontWeight = FontWeight.SemiBold, modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable { nav.studio(st.id) })
                        Text("  ·  ", color = c.muted)
                    }
                    Text(listOfNotNull(Fmt.date(s.date).takeIf { it.isNotEmpty() }, s.code).joinToString(" · "), color = c.muted, maxLines = 1)
                }
                Spacer(Modifier.height(10.dp))
                val f = s.file
                ChipScroller(contentPadding = PaddingValues(0.dp)) {
                    MetaPill(Fmt.duration(s.duration))
                    f?.let { Fmt.resolution(it.width, it.height).takeIf { r -> r.isNotEmpty() }?.let { r -> MetaPill(r.lowercase().replace("k", "K"), accent = r.contains("K")) } }
                    f?.video_codec?.let { MetaPill(it.uppercase()) }
                    (s.play_count ?: 0).takeIf { it > 0 }?.let { MetaPill("$it plays") }
                    s.last_played_at?.let { MetaPill("watched ${Fmt.agoIso(it)} ago") }
                }
            }
        }
        item {
            // Scrolls sideways once there are more actions than fit; the last one peeks to say so.
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 14.dp).appear(1),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                ActionButton(Icons.Rounded.Favorite, (s.o_counter ?: 0).let { n -> if (n > 0) "$n O" else "Add O" }, tint = c.like, active = (s.o_counter ?: 0) > 0) { vm.addO(true) }
                ActionButton(Icons.Rounded.CheckCircle, if (s.organized) "Organized" else "Organize", tint = c.good, active = s.organized) { vm.toggleOrganized() }
                ActionButton(Icons.Rounded.Edit, "Edit") { editing = true }
                ActionButton(Icons.Rounded.BookmarkAdd, "Marker") { markerDialog = true }
                val queued = s.id in queueIds
                ActionButton(if (queued) Icons.Rounded.PlaylistAddCheck else Icons.Rounded.PlaylistAdd, if (queued) "Queued" else "Queue", tint = c.accent, active = queued) {
                    StashApp.container.queue.toggle(s.id)
                }
                ActionButton(Icons.Rounded.Bedtime, sleepLabel(sleepAt, sleepAtEnd), tint = c.accent, active = sleepAt != null || sleepAtEnd) { sleepDialog = true }
                ActionButton(Icons.Rounded.Bolt, "Shorts") {
                    val p = s.performers.firstOrNull()
                    when {
                        p != null -> nav.shorts(Scope("performer", p.id, p.name))
                        s.studio != null -> nav.shorts(Scope("studio", s.studio.id, s.studio.name))
                        else -> nav.shorts(Scope())
                    }
                }
                ActionButton(Icons.Rounded.Share, "Share") {
                    val url = StashApp.container.server.value?.url?.trimEnd('/')?.let { "$it/scenes/${s.id}" } ?: return@ActionButton
                    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, url), null))
                }
            }
        }
        item { QueueStrip(s.id, nav, Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) }
        item {
            RatingsPanel(
                RKind.Scene, s.id, s.rating100,
                onNativeShown = { r -> vm.update { it.copy(rating100 = r) } },
                onRateNative = vm::rate,
                onPlayVs = { nav.vs("scene", s.id) },
                modifier = Modifier.padding(horizontal = 16.dp),
                trailing = {
                    if ((s.o_counter ?: 0) > 0) {
                        IconButton(onClick = { vm.addO(false) }) { Icon(Icons.Outlined.RemoveCircleOutline, "Remove an O", tint = c.muted) }
                    }
                },
            )
        }
        if (!s.details.isNullOrBlank()) {
            item {
                Column(Modifier.fillMaxWidth().padding(16.dp).animateContentSize().clickable { expanded = !expanded }) {
                    Text(s.details, color = c.text, style = MaterialTheme.typography.bodyMedium, maxLines = if (expanded) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis)
                    Text(if (expanded) "Less" else "More", color = c.accent, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
        if (s.performers.isNotEmpty()) {
            item { SectionHeader("Cast") }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 12.dp)) {
                    itemsIndexed(s.performers, key = { _, it -> it.id }) { i, p -> Box(Modifier.appear(i)) { PerformerAvatarTile(p.name, p.image_path, { nav.performer(p.id) }, size = 68.dp) } }
                }
            }
        }
        if (s.tags.isNotEmpty()) {
            item {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    ChipFlow { s.tags.forEach { t -> MatteChip(t.name, onClick = { nav.tag(t.id) }) } }
                }
            }
        }
        if (s.scene_markers.isNotEmpty()) {
            item { SectionHeader("Markers", action = "Add", onAction = { markerDialog = true }) }
            item {
                val now = ps.position / 1000.0
                val sorted = s.scene_markers.sortedBy { it.seconds }
                val current = sorted.lastOrNull { it.seconds <= now + 0.5 }?.id
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(sorted, key = { it.id }) { m -> MarkerChip(m, active = m.id == current) { vm.player.seekTo((m.seconds * 1000).toLong()); vm.player.exo.play() } }
                }
            }
        }
        if (related.isNotEmpty()) {
            val who = s.performers.firstOrNull()?.name ?: s.studio?.name ?: ""
            item { SectionHeader("More with $who") }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    itemsIndexed(related, key = { _, it -> it.id }) { i, r -> Box(Modifier.appear(i)) { SceneRowCard(r, { nav.scene(r.id) }, width = 230.dp, origin = "related") } }
                }
            }
        }
        if (s.galleries.isNotEmpty() || s.groups.isNotEmpty()) {
            item { SectionHeader("Galleries and groups") }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(s.galleries, key = { "g" + it.id }) { g ->
                        EntityTile(g.title ?: "Gallery", g.paths.cover, { nav.gallery(g.id) }, Modifier.width(140.dp), aspect = 4f / 5f, subtitle = "${g.image_count} images")
                    }
                    items(s.groups.mapNotNull { it.group }, key = { "m" + it.id }) { g ->
                        EntityTile(g.name, g.image_path, { nav.group(g.id) }, Modifier.width(140.dp), aspect = 2f / 3f)
                    }
                }
            }
        }
        item {
            Column(Modifier.padding(16.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.surface).animateContentSize()) {
                Row(Modifier.fillMaxWidth().clickable { showFile = !showFile }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Info, null, tint = c.muted, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text("File and playback", color = c.text, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    val rot by animateFloatAsState(if (showFile) 180f else 0f, label = "chev")
                    Icon(Icons.Rounded.ExpandMore, null, tint = c.muted, modifier = Modifier.graphicsLayer { rotationZ = rot })
                }
                if (showFile) FileInfo(s, ps.streamLabel)
            }
        }
    }
    if (markerDialog) {
        val at = vm.player.exo.currentPosition / 1000.0
        MarkerDialog(at, onDismiss = { markerDialog = false }) { title, tagId -> vm.addMarker(title, tagId, at) { markerDialog = false } }
    }
}

@Composable
private fun MetaPill(text: String, accent: Boolean = false) {
    val c = Matte.colors
    Text(
        text, color = if (accent) c.onAccent else c.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(if (accent) c.accent else c.surface2).padding(horizontal = 10.dp, vertical = 5.dp),
    )
}

@Composable
private fun MarkerChip(m: Marker, active: Boolean, onClick: () -> Unit) {
    val c = Matte.colors
    val border by animateColorAsState(if (active) c.accent else Color.Transparent, label = "markerBorder")
    Column(Modifier.width(160.dp).pressable(onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(12.dp)).border(2.dp, border, RoundedCornerShape(12.dp))) {
            StashImage(m.screenshot, Modifier.fillMaxSize())
            Badge(Fmt.duration(m.seconds), Modifier.align(Alignment.BottomEnd).padding(6.dp))
        }
        Text(m.title.ifBlank { m.primary_tag?.name ?: "" }, color = if (active) c.accent else c.text, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp, vertical = 6.dp))
    }
}

@Composable
private fun FileInfo(s: Scene, playing: String) {
    val f = s.file ?: return
    Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) {
        f.path?.let { KeyValue("Path", it) }
        KeyValue("Size", Fmt.size(f.size?.toDouble()))
        KeyValue("Video", listOfNotNull(f.video_codec, "${f.width}×${f.height}", f.frame_rate?.let { "%.2f fps".format(it) }).joinToString(" · "))
        KeyValue("Audio", f.audio_codec ?: "–")
        f.bit_rate?.let { KeyValue("Bitrate", "%.1f Mbps".format(it / 1_000_000.0)) }
        KeyValue("Playing", playing.ifEmpty { "–" })
    }
}

@Composable
private fun MarkerDialog(at: Double, onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
    var title by remember { mutableStateOf("") }
    var tags by remember { mutableStateOf<List<String>>(emptyList()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Matte.colors.surface,
        title = { Text("Marker at ${Fmt.duration(at)}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text("Title (optional)") }, singleLine = true)
                Text("Primary tag", color = Matte.colors.muted)
                EntityPicker(tags, { tags = it.takeLast(1) }) { q -> StashApp.container.repo.tagsByName(q).map { it.id to it.name } }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(title, tags.first()) }, enabled = tags.isNotEmpty()) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

private fun sleepLabel(at: Long?, end: Boolean): String = when {
    end -> "After this"
    at != null -> "${((at - System.currentTimeMillis()) / 60_000L + 1).coerceAtLeast(1)} min"
    else -> "Sleep"
}

/** Sleep timer choices: pause after a while, or stop when this scene ends (no up next). */
@Composable
private fun SleepDialog(on: Boolean, onPick: (Int?, Boolean) -> Unit, onDismiss: () -> Unit) {
    val c = Matte.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        title = { Text("Sleep timer", color = c.textStrong) },
        text = {
            ChipFlow {
                listOf(5, 15, 30, 45, 60, 90).forEach { m -> MatteChip("$m min", onClick = { onPick(m, false) }) }
                MatteChip("End of this scene", onClick = { onPick(null, true) })
            }
        },
        confirmButton = { if (on) TextButton(onClick = { onPick(null, false) }) { Text("Turn off") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
