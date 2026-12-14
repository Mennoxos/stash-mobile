package com.mennoxos.stash.ui.screens

import android.app.Application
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
import com.mennoxos.stash.data.StatsEntity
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
import com.mennoxos.stash.ui.theme.Matte
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class SceneViewModel(app: Application) : AndroidViewModel(app) {
    private val c = StashApp.container
    val scene = MutableStateFlow<Scene?>(null)
    val error = MutableStateFlow<String?>(null)
    val sprites = MutableStateFlow<SpriteSheet?>(null)
    val myStats = MutableStateFlow<StatsEntity?>(null)
    val related = MutableStateFlow<List<Scene>>(emptyList())
    val player = StashPlayer(app, source = "player")
    private var loadedId: String? = null

    fun load(id: String, startAt: Double?) {
        if (loadedId == id) return
        loadedId = id
        error.value = null
        viewModelScope.launch {
            try {
                val s = c.repo.scene(id) ?: throw IllegalStateException("Scene not found")
                scene.value = s
                val settings = c.settings.value
                val start = startAt ?: if (settings.resumePlayback) (s.resume_time ?: 0.0).let { if (s.duration > 0 && it > s.duration - 5) 0.0 else it } else 0.0
                player.load(s, start, play = settings.autoplay, preferDirect = settings.preferDirect)
                launch { sprites.value = Sprites.load(s.paths.vtt, s.paths.sprite) }
                launch { if (c.stats.available == true) myStats.value = runCatching { c.stats.entity("scene", s.id) }.getOrNull() }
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

    fun rate(r: Int?) {
        val s = scene.value ?: return
        update { it.copy(rating100 = r) }
        viewModelScope.launch { runCatching { c.repo.rateScene(s.id, r) } }
    }

    fun addO(add: Boolean) {
        val s = scene.value ?: return
        viewModelScope.launch {
            runCatching { if (add) c.repo.addO(s.id) else c.repo.removeO(s.id) }.onSuccess { n -> update { it.copy(o_counter = n) } }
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
    val pstate by vm.player.state.collectAsStateWithLifecycle()
    val settings by StashApp.container.settings.collectAsStateWithLifecycle()
    var fullscreen by rememberSaveable { mutableStateOf(false) }
    val config = LocalConfiguration.current
    val landscape = config.screenWidthDp > config.screenHeightDp
    val view = LocalView.current

    // Fullscreen: hide system bars, and turn the phone for landscape videos.
    val immersive = fullscreen || landscape || activity.inPip
    DisposableEffect(immersive) {
        val window = activity.window
        val ctl = WindowCompat.getInsetsController(window, view)
        if (immersive) {
            ctl.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            ctl.hide(WindowInsetsCompat.Type.systemBars())
        } else ctl.show(WindowInsetsCompat.Type.systemBars())
        onDispose { ctl.show(WindowInsetsCompat.Type.systemBars()) }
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
        Box(Modifier.fillMaxSize().statusBarsPadding()) {
            if (error != null) ErrorBox(error!!, onRetry = null) else LoadingBox()
        }
        return
    }

    val playerView: @Composable (Modifier) -> Unit = { m ->
        StashVideoPlayer(
            player = vm.player, title = s.displayTitle, markers = s.scene_markers, sprites = sprites,
            fullscreen = immersive, onFullscreen = { fullscreen = it }, onBack = { if (fullscreen) fullscreen = false else nav.back() },
            seekSeconds = settings.seekSeconds, modifier = m, minimal = activity.inPip,
        )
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
                playerView(Modifier.fillMaxWidth().aspectRatio(aspect.coerceAtLeast(0.5f)).heightIn(max = maxPlayerH))
            }
            SceneDetails(s, vm, nav)
        }
    }
}

@Composable
private fun SceneDetails(s: Scene, vm: SceneViewModel, nav: Nav) {
    val c = Matte.colors
    val myStats by vm.myStats.collectAsStateWithLifecycle()
    val related by vm.related.collectAsStateWithLifecycle()
    var markerDialog by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
        item {
            Column(Modifier.padding(16.dp)) {
                Text(s.displayTitle, style = MaterialTheme.typography.titleLarge, color = c.textStrong)
                val sub = listOfNotNull(s.studio?.name, Fmt.date(s.date).takeIf { it.isNotEmpty() }, s.code).joinToString(" · ")
                if (sub.isNotEmpty()) Text(sub, color = c.muted, modifier = Modifier.clickable(enabled = s.studio != null) { s.studio?.let { nav.studio(it.id) } })
                Spacer(Modifier.height(4.dp))
                val f = s.file
                Text(
                    listOfNotNull(
                        Fmt.duration(s.duration), f?.let { Fmt.resolution(it.width, it.height) }, f?.video_codec?.uppercase(),
                        (s.play_count ?: 0).takeIf { it > 0 }?.let { "$it plays" }, s.last_played_at?.let { "watched ${Fmt.agoIso(it)} ago" },
                    ).joinToString(" · "),
                    color = c.muted, fontSize = 12.sp,
                )
            }
        }
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                RatingStars(s.rating100, vm::rate, size = 22.dp)
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { vm.addO(false) }, enabled = (s.o_counter ?: 0) > 0) { Icon(Icons.Outlined.RemoveCircleOutline, "Remove O", tint = c.muted) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Favorite, null, tint = c.like, modifier = Modifier.size(18.dp))
                    Text(" ${s.o_counter ?: 0}", color = c.text)
                }
                IconButton(onClick = { vm.addO(true) }) { Icon(Icons.Outlined.AddCircleOutline, "Add O", tint = c.text) }
                IconButton(onClick = vm::toggleOrganized) {
                    Icon(if (s.organized) Icons.Filled.CheckCircle else Icons.Outlined.CheckCircle, "Organized", tint = if (s.organized) c.good else c.muted)
                }
            }
        }
        if (s.performers.isNotEmpty()) {
            item { SectionHeader("Performers") }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 12.dp)) {
                    items(s.performers, key = { it.id }) { p -> PerformerAvatarTile(p.name, p.image_path, { nav.performer(p.id) }, size = 64.dp) }
                }
            }
        }
        if (s.tags.isNotEmpty()) {
            item {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    ChipFlow { s.tags.forEach { t -> MatteChip(t.name, onClick = { nav.tag(t.id) }) } }
                }
            }
        }
        item {
            SectionHeader("Markers", action = "Add at ${Fmt.durationMs(vm.player.exo.currentPosition)}", onAction = { markerDialog = true })
        }
        if (s.scene_markers.isNotEmpty()) {
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(s.scene_markers.sortedBy { it.seconds }, key = { it.id }) { m -> MarkerChip(m) { vm.player.seekTo((m.seconds * 1000).toLong()); vm.player.exo.play() } }
                }
            }
        }
        myStats?.let { st ->
            item {
                SectionHeader("Your stats")
                Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    com.mennoxos.stash.ui.components.StatTile(st.overview.plays.coerceAtLeast(st.overview.sessions).toString() + "×", "Watched", Modifier.weight(1f))
                    com.mennoxos.stash.ui.components.StatTile(Fmt.longDuration(st.overview.secs), "Total time", Modifier.weight(1f))
                    com.mennoxos.stash.ui.components.StatTile(st.overview.avg_coverage?.let { "${(it * 100).toInt()}%" } ?: "–", "Avg watched", Modifier.weight(1f))
                }
            }
        }
        if (!s.details.isNullOrBlank()) {
            item {
                Column(Modifier.padding(16.dp).clickable { expanded = !expanded }) {
                    Text(s.details, color = c.text, maxLines = if (expanded) Int.MAX_VALUE else 4, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        if (s.galleries.isNotEmpty() || s.groups.isNotEmpty()) {
            item { SectionHeader("Galleries and groups") }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(s.galleries, key = { "g" + it.id }) { g ->
                        com.mennoxos.stash.ui.components.EntityTile(g.title ?: "Gallery", g.paths.cover, { nav.gallery(g.id) }, Modifier.width(130.dp), aspect = 4f / 5f, subtitle = "${g.image_count} images")
                    }
                    items(s.groups.mapNotNull { it.group }, key = { "m" + it.id }) { g ->
                        com.mennoxos.stash.ui.components.EntityTile(g.name, g.image_path, { nav.group(g.id) }, Modifier.width(130.dp), aspect = 2f / 3f)
                    }
                }
            }
        }
        if (related.isNotEmpty()) {
            val who = s.performers.firstOrNull()?.name ?: s.studio?.name ?: ""
            item {
                SectionHeader("More with $who", action = "Shorts", onAction = {
                    val p = s.performers.firstOrNull()
                    nav.shorts(if (p != null) Scope("performer", p.id, p.name) else Scope("studio", s.studio!!.id, s.studio.name))
                })
            }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(related, key = { it.id }) { r -> SceneRowCard(r, { nav.scene(r.id) }, width = 220.dp) }
                }
            }
        }
        item { FileInfo(s, vm) }
    }
    if (markerDialog) {
        val at = vm.player.exo.currentPosition / 1000.0
        MarkerDialog(at, onDismiss = { markerDialog = false }) { title, tagId -> vm.addMarker(title, tagId, at) { markerDialog = false } }
    }
}

@Composable
private fun MarkerChip(m: Marker, onClick: () -> Unit) {
    val c = Matte.colors
    MatteCard(Modifier.width(150.dp), onClick = onClick) {
        Column {
            Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f)) {
                StashImage(m.screenshot, Modifier.fillMaxSize())
                com.mennoxos.stash.ui.components.Badge(Fmt.duration(m.seconds), Modifier.align(Alignment.BottomEnd).padding(4.dp))
            }
            Text(m.title.ifBlank { m.primary_tag?.name ?: "" }, color = c.text, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
        }
    }
}

@Composable
private fun FileInfo(s: Scene, vm: SceneViewModel) {
    val c = Matte.colors
    val f = s.file ?: return
    val ps by vm.player.state.collectAsStateWithLifecycle()
    Column(Modifier.padding(16.dp)) {
        HorizontalDivider(color = c.border)
        Spacer(Modifier.height(8.dp))
        Text("File", color = c.muted, style = MaterialTheme.typography.labelLarge)
        f.path?.let { KeyValue("Path", it) }
        KeyValue("Size", Fmt.size(f.size?.toDouble()))
        KeyValue("Video", listOfNotNull(f.video_codec, "${f.width}×${f.height}", f.frame_rate?.let { "%.2f fps".format(it) }).joinToString(" · "))
        KeyValue("Audio", f.audio_codec ?: "–")
        f.bit_rate?.let { KeyValue("Bitrate", "%.1f Mbps".format(it / 1_000_000.0)) }
        KeyValue("Playing", ps.streamLabel.ifEmpty { "–" })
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
