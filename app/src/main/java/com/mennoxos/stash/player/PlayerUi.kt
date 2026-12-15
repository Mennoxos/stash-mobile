package com.mennoxos.stash.player

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.drawable.BitmapDrawable
import android.media.AudioManager
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.mennoxos.stash.StashApp
import com.mennoxos.stash.data.Marker
import com.mennoxos.stash.data.Scene
import com.mennoxos.stash.ui.components.Fmt
import com.mennoxos.stash.ui.components.StashImage
import com.mennoxos.stash.ui.components.mediaBlur
import com.mennoxos.stash.ui.components.rememberHaptics
import com.mennoxos.stash.ui.theme.Matte
import com.mennoxos.stash.ui.theme.Motion
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Bare video surface (no Media3 controller); controls are drawn in Compose. [texture] draws into a
 * TextureView, which takes part in Compose animations (shared element flights, fades, rounded
 * clips); the default SurfaceView is cheaper but punches a hole that can't move with the UI.
 */
@OptIn(UnstableApi::class)
@Composable
fun VideoSurface(player: StashPlayer, modifier: Modifier = Modifier, zoom: Boolean = false, keepScreenOn: Boolean = true, texture: Boolean = false) {
    AndroidView(
        factory = { ctx ->
            val view = if (texture) android.view.LayoutInflater.from(ctx).inflate(com.mennoxos.stash.R.layout.player_texture, null) as PlayerView else PlayerView(ctx)
            view.apply {
                useController = false
                setShutterBackgroundColor(android.graphics.Color.BLACK)
                setKeepContentOnPlayerReset(true)
                layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                this.player = player.exo
            }
        },
        update = { v ->
            if (v.player !== player.exo) v.player = player.exo
            v.resizeMode = if (zoom) AspectRatioFrameLayout.RESIZE_MODE_ZOOM else AspectRatioFrameLayout.RESIZE_MODE_FIT
            v.keepScreenOn = keepScreenOn
        },
        onRelease = { it.player = null },
        modifier = modifier.mediaBlur(),
    )
}

private val speeds = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f, 3f)

private tailrec fun Context.activity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.activity()
    else -> null
}

/** What a vertical / horizontal swipe is currently changing, for the centre readout. */
private sealed interface GestureHud {
    data class Seek(val targetMs: Long, val deltaMs: Long) : GestureHud
    data class Level(val icon: ImageVector, val value: Float) : GestureHud
}

/**
 * Full player: tap for controls, double-tap the sides to skip (taps add up), press and hold for
 * fast playback, swipe sideways to scrub, swipe up/down on the left for brightness and on the
 * right for volume (fullscreen), marker chapters with skip buttons, a lock, and an up-next
 * countdown when the scene ends.
 */
@Composable
fun StashVideoPlayer(
    player: StashPlayer,
    title: String,
    markers: List<Marker>,
    sprites: SpriteSheet?,
    fullscreen: Boolean,
    onFullscreen: (Boolean) -> Unit,
    onBack: () -> Unit,
    seekSeconds: Int,
    modifier: Modifier = Modifier,
    minimal: Boolean = false,
    upNext: Scene? = null,
    onNext: (() -> Unit)? = null,
    heat: com.mennoxos.stash.data.HeatMap? = null,
) {
    val state by player.state.collectAsStateWithLifecycle()
    val settings by StashApp.container.settings.collectAsStateWithLifecycle()
    val c = Matte.colors
    val context = LocalContext.current
    val haptic = rememberHaptics()
    val scope = rememberCoroutineScope()
    var controls by remember { mutableStateOf(true) }
    var lastInteraction by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var scrubbing by remember { mutableStateOf<Float?>(null) }
    var zoom by remember { mutableStateOf(false) }
    var loop by remember { mutableStateOf(false) }
    var locked by remember { mutableStateOf(false) }
    var holding by remember { mutableStateOf(false) }
    var hud by remember { mutableStateOf<GestureHud?>(null) }
    // Double-tap seeking adds up: three quick taps on the right = 3 × seekSeconds.
    var seekSide by remember { mutableIntStateOf(0) }
    var seekTotal by remember { mutableIntStateOf(0) }
    var seekKey by remember { mutableIntStateOf(0) }
    var nextCancelled by remember(upNext?.id) { mutableStateOf(false) }
    fun touch() { lastInteraction = System.currentTimeMillis() }
    val sortedMarkers = remember(markers) { markers.sortedBy { it.seconds } }
    val chapter = sortedMarkers.lastOrNull { it.seconds * 1000 <= state.position + 500 }

    LaunchedEffect(controls, state.isPlaying, lastInteraction, scrubbing) {
        if (controls && state.isPlaying && scrubbing == null) {
            delay(3500)
            if (System.currentTimeMillis() - lastInteraction >= 3400) controls = false
        }
    }
    LaunchedEffect(seekKey) { if (seekSide != 0) { delay(750); seekSide = 0; seekTotal = 0 } }
    LaunchedEffect(state.ended) { if (!state.ended) nextCancelled = false }

    fun doubleTapSeek(side: Int) {
        seekSide = side
        seekTotal += seekSeconds
        seekKey++
        player.seekBy(side * seekSeconds * 1000L)
        haptic(HapticFeedbackType.TextHandleMove)
    }

    BoxWithConstraints(modifier.background(Color.Black)) {
        val width = constraints.maxWidth
        VideoSurface(player, Modifier.fillMaxSize(), zoom = zoom, keepScreenOn = state.isPlaying, texture = true)

        // ---- gestures ----
        val gesturesOn = settings.gestures && !locked && !minimal
        Box(
            Modifier.fillMaxSize()
                .pointerInput(seekSeconds, locked) {
                    detectTapGestures(
                        onTap = { if (locked) controls = !controls else { controls = !controls }; touch() },
                        onDoubleTap = { o ->
                            if (locked) return@detectTapGestures
                            val third = size.width / 3f
                            when {
                                o.x < third -> doubleTapSeek(-1)
                                o.x > third * 2 -> doubleTapSeek(1)
                                else -> player.togglePlay()
                            }
                            touch()
                        },
                        onLongPress = {
                            if (locked || !state.isPlaying) return@detectTapGestures
                            holding = true
                            player.setSpeed(settings.holdSpeed)
                            haptic(HapticFeedbackType.LongPress)
                        },
                        onPress = {
                            tryAwaitRelease()
                            if (holding) { holding = false; player.setSpeed(1f) }
                        },
                    )
                }
                .then(if (!gesturesOn) Modifier else Modifier.pointerInput(sprites, state.duration) {
                    var startPos = 0L
                    var target = 0L
                    detectHorizontalDragGestures(
                        onDragStart = { startPos = player.exo.currentPosition; target = startPos; touch() },
                        onDragEnd = { player.seekTo(target); hud = null; scrubbing = null },
                        onDragCancel = { hud = null; scrubbing = null },
                    ) { change, dx ->
                        change.consume()
                        val dur = state.duration.coerceAtLeast(1)
                        // Full width ≈ 90 s, or the whole clip when it's shorter.
                        val span = minOf(dur, 90_000L).toFloat()
                        target = (target + (dx / size.width * span).toLong()).coerceIn(0, dur)
                        hud = GestureHud.Seek(target, target - startPos)
                        scrubbing = target.toFloat() / dur
                    }
                })
                .then(if (!gesturesOn || !fullscreen) Modifier else Modifier.pointerInput(Unit) {
                    val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                    val maxVol = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                    var left = false
                    var level = 0f
                    detectVerticalDragGestures(
                        onDragStart = { o ->
                            left = o.x < size.width / 2
                            level = if (left) {
                                val w = context.activity()?.window
                                (w?.attributes?.screenBrightness ?: -1f).let { if (it < 0) 0.5f else it }
                            } else audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVol
                        },
                        onDragEnd = { hud = null },
                        onDragCancel = { hud = null },
                    ) { change, dy ->
                        change.consume()
                        level = (level - dy / (size.height * 0.8f)).coerceIn(0f, 1f)
                        if (left) {
                            context.activity()?.window?.let { w ->
                                w.attributes = w.attributes.apply { screenBrightness = level.coerceAtLeast(0.01f) }
                            }
                            hud = GestureHud.Level(Icons.Rounded.BrightnessMedium, level)
                        } else {
                            audio.setStreamVolume(AudioManager.STREAM_MUSIC, (level * maxVol).roundToInt(), 0)
                            hud = GestureHud.Level(Icons.Rounded.VolumeUp, level)
                        }
                    }
                }),
        )

        // ---- double-tap ripple on the side that was tapped ----
        AnimatedVisibility(seekSide != 0, enter = fadeIn(tween(80)), exit = fadeOut(tween(300)), modifier = Modifier.fillMaxSize()) {
            val side = seekSide.takeIf { it != 0 } ?: 1
            Box(Modifier.fillMaxSize()) {
                Box(
                    Modifier.fillMaxHeight().fillMaxWidth(0.38f).align(if (side < 0) Alignment.CenterStart else Alignment.CenterEnd)
                        .clip(if (side < 0) RoundedCornerShape(topEndPercent = 50, bottomEndPercent = 50) else RoundedCornerShape(topStartPercent = 50, bottomStartPercent = 50))
                        .background(Color(0x26FFFFFF)),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(if (side < 0) Icons.Rounded.FastRewind else Icons.Rounded.FastForward, null, tint = Color.White, modifier = Modifier.size(32.dp))
                        AnimatedContent(seekTotal, transitionSpec = { (slideInVertically { it } + fadeIn()) togetherWith (slideOutVertically { -it } + fadeOut()) }, label = "seekTotal") { t ->
                            Text("${if (side < 0) "−" else "+"}${t}s", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                    }
                }
            }
        }

        // ---- hold-for-speed pill ----
        AnimatedVisibility(holding, enter = fadeIn() + slideInVertically { -it }, exit = fadeOut() + slideOutVertically { -it }, modifier = Modifier.align(Alignment.TopCenter).padding(top = 16.dp)) {
            Row(Modifier.clip(RoundedCornerShape(50)).background(Color(0x99000000)).padding(horizontal = 14.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${settings.holdSpeed.toString().removeSuffix(".0")}×", color = Color.White, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(4.dp))
                Icon(Icons.Rounded.FastForward, null, tint = Color.White, modifier = Modifier.size(18.dp))
            }
        }

        // ---- swipe readout ----
        hud?.let { h ->
            Box(Modifier.align(Alignment.Center).clip(RoundedCornerShape(16.dp)).background(Color(0xB3000000)).padding(horizontal = 18.dp, vertical = 12.dp)) {
                when (h) {
                    is GestureHud.Seek -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        if (sprites != null && state.duration > 0) SpriteFrame(sprites, h.targetMs / 1000.0, 180.dp)
                        Text(Fmt.durationMs(h.targetMs), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        Text((if (h.deltaMs >= 0) "+" else "−") + Fmt.durationMs(abs(h.deltaMs)), color = Color(0xBBFFFFFF), fontSize = 13.sp)
                    }
                    is GestureHud.Level -> Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(h.icon, null, tint = Color.White)
                        Spacer(Modifier.width(10.dp))
                        Box(Modifier.width(120.dp).height(6.dp).clip(CircleShape).background(Color(0x44FFFFFF))) {
                            Box(Modifier.fillMaxHeight().fillMaxWidth(h.value).background(c.accent))
                        }
                        Text("  ${(h.value * 100).roundToInt()}", color = Color.White, fontSize = 13.sp)
                    }
                }
            }
        }

        if (state.buffering && state.error == null) {
            CircularProgressIndicator(Modifier.align(Alignment.Center).size(44.dp), color = Color.White, strokeWidth = 3.dp)
        }
        state.error?.let { err ->
            Column(Modifier.align(Alignment.Center).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(err, color = Color.White, fontSize = 14.sp)
                TextButton(onClick = { player.retry() }) { Text("Try again", color = c.accent) }
            }
        }
        if (minimal) return@BoxWithConstraints

        // ---- up next ----
        val next = upNext
        if (state.ended && next != null && onNext != null && settings.autoNext && !nextCancelled && !loop) {
            UpNext(next, onPlay = onNext, onCancel = { nextCancelled = true }, modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp))
        }

        // ---- lock ----
        if (locked) {
            AnimatedVisibility(controls, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.CenterStart).padding(start = 20.dp)) {
                IconButton(onClick = { locked = false; touch() }, modifier = Modifier.size(52.dp).clip(CircleShape).background(Color(0x66000000))) {
                    Icon(Icons.Rounded.Lock, "Unlock", tint = Color.White)
                }
            }
            return@BoxWithConstraints
        }

        AnimatedVisibility(
            (controls || state.error != null || (state.ended && (next == null || nextCancelled || !settings.autoNext))) && hud == null && !holding,
            enter = fadeIn(tween(Motion.SHORT)), exit = fadeOut(tween(Motion.MEDIUM)), modifier = Modifier.fillMaxSize(),
        ) {
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x99000000), Color(0x33000000), Color(0x33000000), Color(0xB3000000))))) {
                // top bar
                Row(Modifier.fillMaxWidth().align(Alignment.TopStart).padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = Color.White) }
                    Column(Modifier.weight(1f)) {
                        Text(title, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        AnimatedContent(chapter?.let { it.title.ifBlank { it.primary_tag?.name.orEmpty() } }, label = "chapter") { ch ->
                            if (!ch.isNullOrBlank()) Text(ch, color = c.accentHover, fontSize = 12.sp, maxLines = 1)
                        }
                    }
                    if (fullscreen) IconButton(onClick = { locked = true; controls = true; touch() }) { Icon(Icons.Rounded.LockOpen, "Lock controls", tint = Color.White) }
                    IconButton(onClick = { loop = !loop; player.setLooping(loop); touch() }) {
                        Icon(if (loop) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat, "Loop", tint = if (loop) c.accent else Color.White)
                    }
                    IconButton(onClick = { zoom = !zoom; touch() }) { Icon(Icons.Rounded.AspectRatio, "Zoom", tint = if (zoom) c.accent else Color.White) }
                    var menu by remember { mutableStateOf(false) }
                    Box {
                        IconButton(onClick = { menu = true; touch() }) { Icon(Icons.Rounded.Settings, "Playback settings", tint = Color.White) }
                        DropdownMenu(menu, { menu = false }, containerColor = c.surface2, shape = RoundedCornerShape(16.dp)) {
                            Text("Speed", color = c.muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                            speeds.forEach { s ->
                                DropdownMenuItem(text = { Text("${s.toString().removeSuffix(".0")}×", color = if (state.speed == s) c.accent else c.text) }, onClick = { player.setSpeed(s); menu = false })
                            }
                            HorizontalDivider(color = c.border)
                            Text("Stream", color = c.muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                            player.streams().forEachIndexed { i, s ->
                                DropdownMenuItem(
                                    text = { Text(s.label, color = if (player.currentStreamIndex() == i) c.accent else c.text) },
                                    onClick = { player.selectStream(i); menu = false },
                                )
                            }
                        }
                    }
                }
                // center controls
                Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    if (sortedMarkers.isNotEmpty()) {
                        RoundButton(Icons.Rounded.SkipPrevious, "Previous marker", 44.dp) {
                            val pos = player.exo.currentPosition - 3000
                            val prev = sortedMarkers.lastOrNull { it.seconds * 1000 < pos }
                            player.seekTo(((prev?.seconds ?: 0.0) * 1000).toLong()); touch()
                        }
                    }
                    RoundButton(Icons.Rounded.FastRewind, "Back $seekSeconds s", 48.dp) { player.seekBy(-seekSeconds * 1000L); touch() }
                    val playScale = remember { Animatable(1f) }
                    Box(
                        Modifier.size(72.dp).graphicsLayer { scaleX = playScale.value; scaleY = playScale.value }
                            .clip(CircleShape).background(Color(0x40FFFFFF))
                            .clickable { player.togglePlay(); touch(); scope.launch { playScale.snapTo(0.85f); playScale.animateTo(1f, Motion.bouncy()) } },
                        contentAlignment = Alignment.Center,
                    ) {
                        val icon = when { state.ended -> Icons.Rounded.Replay; state.isPlaying -> Icons.Rounded.Pause; else -> Icons.Rounded.PlayArrow }
                        AnimatedContent(icon, transitionSpec = { (scaleIn(initialScale = 0.6f) + fadeIn()) togetherWith (scaleOut(targetScale = 0.6f) + fadeOut()) }, label = "play") { i ->
                            Icon(i, "Play or pause", tint = Color.White, modifier = Modifier.size(44.dp))
                        }
                    }
                    RoundButton(Icons.Rounded.FastForward, "Forward $seekSeconds s", 48.dp) { player.seekBy(seekSeconds * 1000L); touch() }
                    if (sortedMarkers.isNotEmpty()) {
                        RoundButton(Icons.Rounded.SkipNext, "Next marker", 44.dp) {
                            val pos = player.exo.currentPosition + 500
                            sortedMarkers.firstOrNull { it.seconds * 1000 > pos }?.let { player.seekTo((it.seconds * 1000).toLong()) }
                            touch()
                        }
                    }
                }
                // bottom: preview, timeline
                Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
                    val dur = state.duration.coerceAtLeast(1)
                    val frac = scrubbing ?: (state.position.toFloat() / dur).coerceIn(0f, 1f)
                    if (scrubbing != null && sprites != null && hud == null) {
                        SpritePreview(sprites, scrubbing!! * dur / 1000.0, frac, width)
                    }
                    if (heat != null && !minimal) {
                        BestPartPill(heat, state.position / 1000.0, visible = scrubbing == null, onJump = { sec -> player.seekTo((sec * 1000).toLong()); touch() })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(Fmt.durationMs((frac * dur).toLong()), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        Box(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                            BufferTrack(state.bufferedPosition.toFloat() / dur)
                            if (heat != null) HeatCurve(heat, frac, scrubbing != null)
                            MarkerTicks(markers, dur / 1000.0)
                            Slider(
                                value = frac,
                                onValueChange = { scrubbing = it; touch() },
                                onValueChangeFinished = { scrubbing?.let { player.seekTo((it * dur).toLong()) }; scrubbing = null; touch() },
                                colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = c.accent, inactiveTrackColor = Color.Transparent),
                            )
                        }
                        Text("-" + Fmt.durationMs((dur - frac * dur).toLong()), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        IconButton(onClick = { onFullscreen(!fullscreen); touch() }) {
                            Icon(if (fullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen, "Fullscreen", tint = Color.White)
                        }
                    }
                    if (state.streamLabel.isNotEmpty()) {
                        Text(state.streamLabel + if (state.speed != 1f) " · ${state.speed}×" else "", color = Color(0xAAFFFFFF), fontSize = 10.sp, modifier = Modifier.padding(start = 2.dp, bottom = 2.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun RoundButton(icon: ImageVector, label: String, size: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(size)) {
        Icon(icon, label, tint = Color.White, modifier = Modifier.size(size * 0.62f))
    }
}

/** "Up next" card with a ring that counts down, then plays the next scene. */
@Composable
private fun UpNext(scene: Scene, onPlay: () -> Unit, onCancel: () -> Unit, modifier: Modifier = Modifier) {
    val c = Matte.colors
    val progress = remember(scene.id) { Animatable(0f) }
    LaunchedEffect(scene.id) {
        progress.animateTo(1f, tween(8000, easing = LinearEasing))
        onPlay()
    }
    AnimatedVisibility(true, enter = slideInHorizontally { it } + fadeIn(), exit = slideOutHorizontally { it } + fadeOut(), modifier = modifier) {
        Row(
            Modifier.width(300.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xE6151519)).clickable(onClick = onPlay).padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.width(110.dp).height(62.dp).clip(RoundedCornerShape(10.dp))) {
                StashImage(scene.paths.screenshot, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                Box(Modifier.fillMaxSize().background(Color(0x55000000)))
                Canvas(Modifier.align(Alignment.Center).size(36.dp)) {
                    drawArc(Color(0x55FFFFFF), 0f, 360f, false, style = Stroke(3.dp.toPx()))
                    drawArc(c.accent, -90f, 360f * progress.value, false, style = Stroke(3.dp.toPx()))
                }
                Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.align(Alignment.Center).size(20.dp))
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("Up next", color = c.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text(scene.displayTitle, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text("Cancel", color = Color(0xAAFFFFFF), fontSize = 12.sp, modifier = Modifier.clickable(onClick = onCancel).padding(top = 4.dp))
            }
        }
    }
}

@Composable
private fun BufferTrack(frac: Float) {
    Box(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 10.dp), contentAlignment = Alignment.CenterStart) {
        Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(Color(0x33FFFFFF))) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(frac.coerceIn(0f, 1f)).background(Color(0x55FFFFFF)))
        }
    }
}

@Composable
private fun MarkerTicks(markers: List<Marker>, durationSec: Double) {
    if (markers.isEmpty() || durationSec <= 0) return
    val tick = Matte.colors.star
    Canvas(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 10.dp)) {
        markers.forEach { m ->
            val x = (m.seconds / durationSec).toFloat().coerceIn(0f, 1f) * size.width
            drawCircle(tick, radius = 3.dp.toPx(), center = Offset(x, size.height / 2 - 9.dp.toPx()))
        }
    }
}

@Composable
private fun rememberSpriteBitmap(sheet: SpriteSheet): ImageBitmap? {
    val context = LocalContext.current
    var bitmap by remember(sheet.imageUrl) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(sheet.imageUrl) {
        val r = context.imageLoader.execute(ImageRequest.Builder(context).data(sheet.imageUrl).allowHardware(false).build())
        bitmap = ((r as? SuccessResult)?.drawable as? BitmapDrawable)?.bitmap?.asImageBitmap()
    }
    return bitmap
}

@Composable
private fun SpriteFrame(sheet: SpriteSheet, seconds: Double, w: androidx.compose.ui.unit.Dp) {
    val bmp = rememberSpriteBitmap(sheet) ?: return
    val cue = sheet.at(seconds) ?: return
    val h = w * (cue.h.toFloat() / cue.w.coerceAtLeast(1))
    Canvas(Modifier.padding(bottom = 8.dp).size(w, h).clip(RoundedCornerShape(10.dp))) {
        drawImage(bmp, srcOffset = IntOffset(cue.x, cue.y), srcSize = IntSize(cue.w, cue.h), dstSize = IntSize(size.width.toInt(), size.height.toInt()))
    }
}

@Composable
private fun SpritePreview(sheet: SpriteSheet, seconds: Double, frac: Float, containerWidthPx: Int) {
    val bmp = rememberSpriteBitmap(sheet) ?: return
    val cue = sheet.at(seconds) ?: return
    val density = LocalDensity.current
    val w = 160.dp
    val h = w * (cue.h.toFloat() / cue.w.coerceAtLeast(1))
    val wPx = with(density) { w.toPx() }
    val x = (frac * containerWidthPx - wPx / 2).coerceIn(0f, (containerWidthPx - wPx - with(density) { 24.dp.toPx() }).coerceAtLeast(0f))
    Column(Modifier.offset { IntOffset(x.toInt(), 0) }) {
        Canvas(Modifier.size(w, h).clip(RoundedCornerShape(10.dp))) {
            drawImage(bmp, srcOffset = IntOffset(cue.x, cue.y), srcSize = IntSize(cue.w, cue.h), dstSize = IntSize(size.width.toInt(), size.height.toInt()))
        }
        Text(Fmt.duration(seconds), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.CenterHorizontally))
    }
}
