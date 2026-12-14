package com.mennoxos.stash.player

import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.AspectRatio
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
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
import com.mennoxos.stash.data.Marker
import com.mennoxos.stash.ui.components.Fmt
import com.mennoxos.stash.ui.components.mediaBlur
import com.mennoxos.stash.ui.theme.Matte
import kotlinx.coroutines.delay
import android.graphics.drawable.BitmapDrawable

/** Bare video surface (no Media3 controller); controls are drawn in Compose. */
@OptIn(UnstableApi::class)
@Composable
fun VideoSurface(player: StashPlayer, modifier: Modifier = Modifier, zoom: Boolean = false, keepScreenOn: Boolean = true) {
    AndroidView(
        factory = { ctx ->
            PlayerView(ctx).apply {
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

private val speeds = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)

/**
 * Full player: video, tap to show controls, double-tap left/right to seek, timeline with markers
 * and sprite previews while scrubbing, speed, stream (quality) picker, loop, zoom, fullscreen.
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
) {
    val state by player.state.collectAsStateWithLifecycle()
    val c = Matte.colors
    var controls by remember { mutableStateOf(true) }
    var lastInteraction by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var scrubbing by remember { mutableStateOf<Float?>(null) }
    var seekFlash by remember { mutableIntStateOf(0) } // -1 back, +1 forward
    var seekFlashKey by remember { mutableIntStateOf(0) }
    var zoom by remember { mutableStateOf(false) }
    var loop by remember { mutableStateOf(false) }
    fun touch() { lastInteraction = System.currentTimeMillis() }

    LaunchedEffect(controls, state.isPlaying, lastInteraction, scrubbing) {
        if (controls && state.isPlaying && scrubbing == null) {
            delay(3500)
            if (System.currentTimeMillis() - lastInteraction >= 3400) controls = false
        }
    }
    LaunchedEffect(seekFlashKey) { if (seekFlash != 0) { delay(600); seekFlash = 0 } }

    BoxWithConstraints(modifier.background(Color.Black)) {
        val width = constraints.maxWidth
        VideoSurface(player, Modifier.fillMaxSize(), zoom = zoom, keepScreenOn = state.isPlaying)
        // gesture layer
        Box(
            Modifier.fillMaxSize().pointerInput(seekSeconds) {
                detectTapGestures(
                    onTap = { controls = !controls; touch() },
                    onDoubleTap = { o ->
                        val third = size.width / 3f
                        when {
                            o.x < third -> { player.seekBy(-seekSeconds * 1000L); seekFlash = -1; seekFlashKey++ }
                            o.x > third * 2 -> { player.seekBy(seekSeconds * 1000L); seekFlash = 1; seekFlashKey++ }
                            else -> player.togglePlay()
                        }
                        touch()
                    },
                )
            },
        )
        if (seekFlash != 0) {
            Row(
                Modifier.align(if (seekFlash < 0) Alignment.CenterStart else Alignment.CenterEnd).padding(horizontal = 40.dp)
                    .clip(RoundedCornerShape(50)).background(Color(0x88000000)).padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(if (seekFlash < 0) Icons.Filled.FastRewind else Icons.Filled.FastForward, null, tint = Color.White)
                Spacer(Modifier.width(6.dp))
                Text("${seekSeconds}s", color = Color.White, fontSize = 13.sp)
            }
        }
        if (state.buffering && state.error == null) {
            CircularProgressIndicator(Modifier.align(Alignment.Center).size(40.dp), color = Color.White, strokeWidth = 2.dp)
        }
        state.error?.let { err ->
            Column(Modifier.align(Alignment.Center).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(err, color = Color.White, fontSize = 14.sp)
                TextButton(onClick = { player.retry() }) { Text("Try again", color = c.accent) }
            }
        }
        if (minimal) return@BoxWithConstraints

        AnimatedVisibility(controls || state.error != null || state.ended, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().background(Color(0x66000000))) {
                // top bar
                Row(Modifier.fillMaxWidth().align(Alignment.TopStart).padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White) }
                    Text(title, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    IconButton(onClick = { loop = !loop; player.setLooping(loop); touch() }) {
                        Icon(if (loop) Icons.Filled.RepeatOne else Icons.Filled.Repeat, "Loop", tint = if (loop) c.accent else Color.White)
                    }
                    IconButton(onClick = { zoom = !zoom; touch() }) { Icon(Icons.Filled.AspectRatio, "Zoom", tint = if (zoom) c.accent else Color.White) }
                    var menu by remember { mutableStateOf(false) }
                    Box {
                        IconButton(onClick = { menu = true; touch() }) { Icon(Icons.Filled.Settings, "Playback settings", tint = Color.White) }
                        DropdownMenu(menu, { menu = false }, containerColor = c.surface2) {
                            Text("Speed", color = c.muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                            speeds.forEach { s ->
                                DropdownMenuItem(text = { Text("${s}×", color = if (state.speed == s) c.accent else c.text) }, onClick = { player.setSpeed(s); menu = false })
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
                Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                    IconButton(onClick = { player.seekBy(-seekSeconds * 1000L); touch() }) { Icon(Icons.Filled.FastRewind, "Back $seekSeconds s", tint = Color.White, modifier = Modifier.size(32.dp)) }
                    IconButton(onClick = { player.togglePlay(); touch() }, modifier = Modifier.size(64.dp).clip(CircleShape).background(Color(0x55000000))) {
                        Icon(
                            when { state.ended -> Icons.Filled.Replay; state.isPlaying -> Icons.Filled.Pause; else -> Icons.Filled.PlayArrow },
                            "Play or pause", tint = Color.White, modifier = Modifier.size(40.dp),
                        )
                    }
                    IconButton(onClick = { player.seekBy(seekSeconds * 1000L); touch() }) { Icon(Icons.Filled.FastForward, "Forward $seekSeconds s", tint = Color.White, modifier = Modifier.size(32.dp)) }
                }
                // bottom: preview, timeline
                Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
                    val dur = state.duration.coerceAtLeast(1)
                    val frac = scrubbing ?: (state.position.toFloat() / dur).coerceIn(0f, 1f)
                    if (scrubbing != null && sprites != null) {
                        SpritePreview(sprites, scrubbing!! * dur / 1000.0, frac, width)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(Fmt.durationMs((frac * dur).toLong()), color = Color.White, fontSize = 12.sp)
                        Box(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                            MarkerTicks(markers, dur / 1000.0)
                            Slider(
                                value = frac,
                                onValueChange = { scrubbing = it; touch() },
                                onValueChangeFinished = { scrubbing?.let { player.seekTo((it * dur).toLong()) }; scrubbing = null; touch() },
                                colors = SliderDefaults.colors(thumbColor = c.accent, activeTrackColor = c.accent, inactiveTrackColor = Color(0x55FFFFFF)),
                            )
                        }
                        Text(Fmt.durationMs(dur), color = Color.White, fontSize = 12.sp)
                        IconButton(onClick = { onFullscreen(!fullscreen); touch() }) {
                            Icon(if (fullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen, "Fullscreen", tint = Color.White)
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
private fun MarkerTicks(markers: List<Marker>, durationSec: Double) {
    if (markers.isEmpty() || durationSec <= 0) return
    val accent = Matte.colors.accentHover
    Canvas(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 10.dp)) {
        markers.forEach { m ->
            val x = (m.seconds / durationSec).toFloat().coerceIn(0f, 1f) * size.width
            drawRect(accent, topLeft = Offset(x - 1.5f, size.height / 2 - 9f), size = Size(3f, 6f))
        }
    }
}

@Composable
private fun SpritePreview(sheet: SpriteSheet, seconds: Double, frac: Float, containerWidthPx: Int) {
    val context = LocalContext.current
    var bitmap by remember(sheet.imageUrl) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(sheet.imageUrl) {
        val r = context.imageLoader.execute(ImageRequest.Builder(context).data(sheet.imageUrl).allowHardware(false).build())
        bitmap = ((r as? SuccessResult)?.drawable as? BitmapDrawable)?.bitmap?.asImageBitmap()
    }
    val bmp = bitmap ?: return
    val cue = sheet.at(seconds) ?: return
    val density = LocalDensity.current
    val w = 160.dp
    val h = w * (cue.h.toFloat() / cue.w.coerceAtLeast(1))
    val wPx = with(density) { w.toPx() }
    val x = (frac * containerWidthPx - wPx / 2).coerceIn(0f, (containerWidthPx - wPx - with(density) { 24.dp.toPx() }).coerceAtLeast(0f))
    Column(Modifier.offset { IntOffset(x.toInt(), 0) }) {
        Canvas(Modifier.size(w, h).clip(RoundedCornerShape(4.dp))) {
            drawImage(bmp, srcOffset = IntOffset(cue.x, cue.y), srcSize = IntSize(cue.w, cue.h), dstSize = IntSize(size.width.toInt(), size.height.toInt()))
        }
        Text(Fmt.duration(seconds), color = Color.White, fontSize = 12.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
    }
}
