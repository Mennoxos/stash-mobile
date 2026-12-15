package com.mennoxos.stash.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mennoxos.stash.data.OrgQueue
import com.mennoxos.stash.organize.EditSession
import com.mennoxos.stash.organize.EditTarget
import com.mennoxos.stash.organize.OrgKind
import com.mennoxos.stash.organize.OrganizeViewModel
import com.mennoxos.stash.organize.Suggest
import com.mennoxos.stash.organize.Verdict
import com.mennoxos.stash.player.VideoSurface
import com.mennoxos.stash.ui.components.Badge
import com.mennoxos.stash.ui.components.ChipScroller
import com.mennoxos.stash.ui.components.ErrorBox
import com.mennoxos.stash.ui.components.Fmt
import com.mennoxos.stash.ui.components.MatteChip
import com.mennoxos.stash.ui.components.StashImage
import com.mennoxos.stash.ui.components.pressable
import com.mennoxos.stash.ui.components.rememberHaptics
import com.mennoxos.stash.ui.components.shimmer
import com.mennoxos.stash.ui.nav.Nav
import com.mennoxos.stash.ui.theme.Matte
import com.mennoxos.stash.ui.theme.Motion
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Organize: a deck of files that need attention. The top card is the file, the editor under it
 * fills in who and what is in it (suggestions come from the file name, the folder and what you
 * used last), and a swipe finishes it: right = done, left = later, up = mark for deletion.
 */
@Composable
fun OrganizeScreen(nav: Nav) {
    val vm: OrganizeViewModel = viewModel()
    val c = Matte.colors
    val kind by vm.kind.collectAsStateWithLifecycle()
    val queue by vm.queue.collectAsStateWithLifecycle()
    val deck by vm.deck.collectAsStateWithLifecycle()
    val session by vm.session.collectAsStateWithLifecycle()
    val remaining by vm.remaining.collectAsStateWithLifecycle()
    val doneToday by vm.doneToday.collectAsStateWithLifecycle()
    val loading by vm.loading.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val canUndo by vm.canUndo.collectAsStateWithLifecycle()
    val shake by vm.shake.collectAsStateWithLifecycle()
    var toast by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { vm.toast.collect { toast = it } }
    LaunchedEffect(toast) { if (toast != null) { delay(2200); toast = null } }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { vm.preview.pause() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (vm.deck.value.firstOrNull() is EditTarget.SceneT) vm.preview.exo.play()
        // Back from Stash's web UI or elsewhere: pick up files that became unorganized meanwhile.
        vm.refresh()
    }

    // The card's fling is driven from here so the buttons and the swipe share one animation.
    val deckState = rememberDeckState()

    Box(Modifier.fillMaxSize().background(c.bg)) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            // ---- top bar
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { nav.back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = c.textStrong) }
                Text("Organize", color = c.textStrong, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                IconButton(onClick = { vm.undo() }, enabled = canUndo) {
                    Icon(Icons.AutoMirrored.Rounded.Undo, "Undo", tint = if (canUndo) c.textStrong else c.muted.copy(alpha = 0.4f))
                }
            }
            KindSwitch(kind) { vm.setKind(it) }
            Spacer(Modifier.height(10.dp))
            ChipScroller {
                OrgQueue.entries.filter { if (kind == OrgKind.Scenes) it.forScenes else it.forImages }.forEach { q ->
                    MatteChip(q.label, selected = q == queue, onClick = { vm.setQueue(q) })
                }
            }
            Spacer(Modifier.height(10.dp))
            ProgressStrip(remaining, doneToday, kind)
            Spacer(Modifier.height(10.dp))

            when {
                error != null && deck.isEmpty() -> ErrorBox(error!!, onRetry = { vm.reload() })
                loading && deck.isEmpty() -> DeckSkeleton()
                deck.isEmpty() -> AllDone(kind, queue, doneToday, onCheckAgain = { vm.reload() })
                else -> {
                    val s = session
                    BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
                        val cardH = if (kind == OrgKind.Scenes) (maxWidth - 32.dp) * 9f / 16f + 62.dp else 268.dp
                        Column(Modifier.fillMaxSize()) {
                            Deck(
                                vm = vm, deck = deck, session = s, state = deckState, shake = shake,
                                modifier = Modifier.fillMaxWidth().height(cardH + 12.dp).padding(horizontal = 16.dp),
                            )
                            Spacer(Modifier.height(10.dp))
                            if (s != null) {
                                Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                                    androidx.compose.runtime.key(s.target.key) {
                                        OrganizeEditor(s, pulse = shake)
                                    }
                                    Spacer(Modifier.height(96.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        // ---- the three verdict buttons float over the bottom of the editor
        if (deck.isNotEmpty()) {
            val scope = rememberCoroutineScope()
            Row(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, c.bg.copy(alpha = 0.92f), c.bg)))
                    .navigationBarsPadding().padding(top = 22.dp, bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VerdictButton(Icons.Rounded.Schedule, "Later", c.muted, 56.dp) { scope.launch { deckState.fling(Verdict.Later, vm) } }
                VerdictButton(Icons.Rounded.DeleteOutline, "Mark for deletion", c.like, 48.dp) { scope.launch { deckState.fling(Verdict.Flag, vm) } }
                VerdictButton(Icons.Rounded.Check, "Done", c.good, 64.dp, filled = true) { scope.launch { deckState.fling(Verdict.Done, vm) } }
            }
        }

        // ---- toast
        AnimatedVisibility(
            toast != null, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 56.dp),
            enter = slideInVertically { -it } + fadeIn(), exit = slideOutVertically { -it } + fadeOut(),
        ) {
            Text(
                toast ?: "", color = c.textStrong, fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(c.surface3).border(1.dp, c.border, RoundedCornerShape(50))
                    .padding(horizontal = 18.dp, vertical = 10.dp),
            )
        }
    }
}

// ------------------------------------------------------------------ deck

class DeckState(val x: Animatable<Float, *>, val y: Animatable<Float, *>) {
    var widthPx = 1000f
    var heightPx = 1000f
    /** Last verdict, so the stamp stays readable while the card flies out. */
    var flying by mutableStateOf<Verdict?>(null)

    suspend fun reset() { x.snapTo(0f); y.snapTo(0f); flying = null }

    suspend fun springBack() {
        kotlinx.coroutines.coroutineScope {
            launch { x.animateTo(0f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium)) }
            launch { y.animateTo(0f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium)) }
        }
    }

    /** Throws the top card out in the verdict's direction, then tells the view model. */
    suspend fun fling(v: Verdict, vm: OrganizeViewModel) {
        if (flying != null) return
        if (!vm.canFinish(v)) { springBack(); return }
        flying = v
        val (tx, ty) = when (v) {
            Verdict.Done -> widthPx * 1.4f to y.value
            Verdict.Later -> -widthPx * 1.4f to y.value
            Verdict.Flag -> x.value to -heightPx * 2.2f
        }
        kotlinx.coroutines.coroutineScope {
            launch { x.animateTo(tx, tween(260, easing = FastOutSlowInEasing)) }
            launch { y.animateTo(ty, tween(260, easing = FastOutSlowInEasing)) }
        }
        vm.finish(v)
        reset()
    }
}

@Composable
fun rememberDeckState(): DeckState = remember { DeckState(Animatable(0f), Animatable(0f)) }

@Composable
private fun Deck(vm: OrganizeViewModel, deck: List<EditTarget>, session: EditSession?, state: DeckState, shake: Int, modifier: Modifier) {
    val c = Matte.colors
    val scope = rememberCoroutineScope()
    val haptic = rememberHaptics()
    val density = LocalDensity.current
    val shakeX = remember { Animatable(0f) }
    LaunchedEffect(shake) {
        if (shake > 0) {
            haptic(HapticFeedbackType.Reject)
            shakeX.animateTo(0f, keyframes { durationMillis = 420; 0f at 0; -22f at 60; 18f at 130; -12f at 200; 8f at 270; -3f at 340; 0f at 420 })
        }
    }
    BoxWithConstraints(modifier) {
        state.widthPx = with(density) { maxWidth.toPx() }
        state.heightPx = with(density) { maxHeight.toPx() }
        val threshold = state.widthPx * 0.28f
        val progressX = (state.x.value / threshold).coerceIn(-1f, 1f)
        val progressUp = (-state.y.value / threshold).coerceIn(0f, 1f)
        val lift = maxOf(abs(progressX), progressUp)

        // Cards behind the top one: a small stack that comes forward as the top card leaves.
        deck.getOrNull(2)?.let { t ->
            DeckCard(t, null, vm, Modifier.fillMaxSize().graphicsLayer {
                val s = 0.88f + 0.04f * lift; scaleX = s; scaleY = s; translationY = 26.dp.toPx() * (1 - lift * 0.5f); alpha = 0.45f
            }, live = false)
        }
        deck.getOrNull(1)?.let { t ->
            DeckCard(t, null, vm, Modifier.fillMaxSize().graphicsLayer {
                val s = 0.94f + 0.06f * lift; scaleX = s; scaleY = s; translationY = 13.dp.toPx() * (1 - lift); alpha = 0.7f + 0.3f * lift
            }, live = false)
        }
        val top = deck.first()
        var crossed by remember(top.key) { mutableStateOf<Verdict?>(null) }
        androidx.compose.runtime.key(top.key) {
            DeckCard(
                top, session, vm,
                Modifier.fillMaxSize()
                    .offset { IntOffset((state.x.value + shakeX.value * density.density).roundToInt(), state.y.value.coerceAtMost(state.heightPx * 0.25f).roundToInt()) }
                    .graphicsLayer { rotationZ = state.x.value / 60f; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1.4f) }
                    .pointerInput(top.key) {
                        detectDragGestures(
                            onDragEnd = {
                                scope.launch {
                                    val v = when {
                                        state.x.value > threshold -> Verdict.Done
                                        state.x.value < -threshold -> Verdict.Later
                                        -state.y.value > threshold && abs(state.x.value) < threshold -> Verdict.Flag
                                        else -> null
                                    }
                                    if (v == null) state.springBack() else state.fling(v, vm)
                                }
                            },
                            onDragCancel = { scope.launch { state.springBack() } },
                        ) { change, drag ->
                            change.consume()
                            scope.launch {
                                state.x.snapTo(state.x.value + drag.x)
                                state.y.snapTo((state.y.value + drag.y).coerceAtMost(state.heightPx * 0.25f))
                            }
                            val now = when {
                                state.x.value > threshold -> Verdict.Done
                                state.x.value < -threshold -> Verdict.Later
                                -state.y.value > threshold -> Verdict.Flag
                                else -> null
                            }
                            if (now != crossed) { crossed = now; if (now != null) haptic(HapticFeedbackType.SegmentTick) }
                        }
                    },
                live = true,
                stamp = state.flying ?: when {
                    progressX > 0.15f -> Verdict.Done
                    progressX < -0.15f -> Verdict.Later
                    progressUp > 0.15f -> Verdict.Flag
                    else -> null
                },
                stampAlpha = if (state.flying != null) 1f else maxOf(abs(progressX), progressUp),
            )
        }
    }
}

@Composable
private fun DeckCard(
    t: EditTarget, session: EditSession?, vm: OrganizeViewModel, modifier: Modifier,
    live: Boolean, stamp: Verdict? = null, stampAlpha: Float = 0f,
) {
    val c = Matte.colors
    val draft = session?.draft?.collectAsStateWithLifecycle()?.value
    val ready = session != null && draft != null && !session.needs().blocking
    var showImages by remember(t.key) { mutableStateOf(false) }
    Box(
        modifier.clip(RoundedCornerShape(24.dp)).background(c.surface)
            .border(1.dp, if (live && ready) c.good.copy(alpha = 0.6f) else c.border, RoundedCornerShape(24.dp)),
    ) {
        Column(Modifier.fillMaxSize()) {
            when (t) {
                is EditTarget.SceneT -> SceneFace(t, vm, live, Modifier.fillMaxWidth().weight(1f))
                is EditTarget.Images -> ImageFace(t, session, Modifier.fillMaxWidth().weight(1f)) { if (live) showImages = true }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(t.title, color = c.textStrong, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        t.path.replace('\\', '/').split('/').takeLast(3).joinToString("/"), color = c.muted, fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                if (live && session != null) ReadyBadge(ready, session.needs().missingLabel)
            }
        }
        if (stamp != null && stampAlpha > 0f) Stamp(stamp, stampAlpha, Modifier.align(Alignment.Center))
    }
    if (showImages && session != null && t is EditTarget.Images) BatchSheet(t, session) { showImages = false }
}

@Composable
private fun ReadyBadge(ready: Boolean, missing: String?) {
    val c = Matte.colors
    AnimatedContent(ready, transitionSpec = { (scaleIn(initialScale = 0.7f) + fadeIn()) togetherWith fadeOut() }, label = "ready") { r ->
        if (r) Row(
            Modifier.clip(RoundedCornerShape(50)).background(c.good.copy(alpha = 0.16f)).padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.CheckCircle, null, tint = c.good, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(4.dp))
            Text("Ready", color = c.good, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        } else Text(
            if (missing?.contains("gallery") == true && missing.contains("performer")) "Needs 2" else if (missing?.contains("gallery") == true) "Needs gallery" else "Needs performer",
            color = c.like, fontSize = 12.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.clip(RoundedCornerShape(50)).background(c.like.copy(alpha = 0.14f)).padding(horizontal = 10.dp, vertical = 5.dp),
        )
    }
}

@Composable
private fun SceneFace(t: EditTarget.SceneT, vm: OrganizeViewModel, live: Boolean, modifier: Modifier) {
    val s = t.scene
    val pstate by vm.preview.state.collectAsStateWithLifecycle()
    Box(modifier.background(Color.Black)) {
        StashImage(s.paths.screenshot, Modifier.fillMaxSize(), placeholderIcon = Icons.Rounded.Videocam)
        if (live && s.paths.preview != null) {
            val playing = pstate.isPlaying && pstate.position > 0
            val a by animateFloatAsState(if (playing) 1f else 0f, tween(300), label = "previewIn")
            VideoSurface(vm.preview, Modifier.fillMaxSize().graphicsLayer { alpha = a }, zoom = true, keepScreenOn = true)
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.6f to Color.Transparent, 1f to Color(0x99000000))))
        Row(Modifier.align(Alignment.BottomStart).padding(10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Badge(Fmt.duration(s.duration))
            s.file?.let { f -> Fmt.resolution(f.width, f.height).takeIf { it.isNotEmpty() }?.let { Badge(it) } }
            s.date?.let { Badge(Fmt.date(it)) }
        }
    }
}

@Composable
private fun ImageFace(t: EditTarget.Images, session: EditSession?, modifier: Modifier, onOpen: () -> Unit) {
    val c = Matte.colors
    val excluded = session?.excluded?.collectAsStateWithLifecycle()?.value.orEmpty()
    val shown = t.images.take(8)
    Box(modifier.pressable(onOpen, pressedScale = 0.99f)) {
        Column(Modifier.fillMaxSize().padding(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            shown.chunked(4).forEach { row ->
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    row.forEach { im ->
                        Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(10.dp))) {
                            StashImage(im.thumb, Modifier.fillMaxSize())
                            if (im.id in excluded) Box(Modifier.fillMaxSize().background(Color(0xB0000000)))
                        }
                    }
                    repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        val included = t.images.size - excluded.size
        Badge(
            if (excluded.isEmpty()) "${t.images.size} images" else "$included of ${t.images.size}",
            Modifier.align(Alignment.BottomEnd).padding(10.dp),
        )
        if (t.images.size > 1) Text(
            "Tap to choose", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.align(Alignment.BottomStart).padding(10.dp).clip(RoundedCornerShape(50)).background(Color(0x99000000)).padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

/** All images of a batch: tap to leave one out of this edit. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BatchSheet(t: EditTarget.Images, session: EditSession, onDismiss: () -> Unit) {
    val c = Matte.colors
    val excluded by session.excluded.collectAsStateWithLifecycle()
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = c.surface) {
        Column(Modifier.padding(horizontal = 16.dp).navigationBarsPadding()) {
            Text(t.title, color = c.textStrong, style = MaterialTheme.typography.titleMedium)
            Text("${t.images.size - excluded.size} of ${t.images.size} images get these changes. Tap one to leave it out.", color = c.muted, fontSize = 13.sp)
            Spacer(Modifier.height(12.dp))
            LazyVerticalGrid(GridCells.Adaptive(96.dp), Modifier.fillMaxWidth().height(460.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(t.images, key = { it.id }) { im ->
                    val off = im.id in excluded
                    val scale by animateFloatAsState(if (off) 0.88f else 1f, Motion.bouncy(), label = "imgOff")
                    Box(Modifier.aspectRatio(1f).graphicsLayer { scaleX = scale; scaleY = scale }.clip(RoundedCornerShape(12.dp)).pressable({ session.toggleImage(im.id) })) {
                        StashImage(im.thumb, Modifier.fillMaxSize())
                        if (off) Box(Modifier.fillMaxSize().background(Color(0xA0000000)))
                        Box(
                            Modifier.align(Alignment.TopEnd).padding(6.dp).size(22.dp).clip(CircleShape)
                                .background(if (off) Color(0x66000000) else c.accent).border(1.5.dp, Color.White, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) { if (!off) Icon(Icons.Rounded.Check, null, tint = c.onAccent, modifier = Modifier.size(14.dp)) }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun Stamp(v: Verdict, alpha: Float, modifier: Modifier) {
    val c = Matte.colors
    val (text, color, icon) = when (v) {
        Verdict.Done -> Triple("DONE", c.good, Icons.Rounded.Check)
        Verdict.Later -> Triple("LATER", c.muted, Icons.Rounded.Schedule)
        Verdict.Flag -> Triple("DELETE?", c.like, Icons.Rounded.DeleteOutline)
    }
    Row(
        modifier.graphicsLayer { this.alpha = alpha.coerceIn(0f, 1f); val s = 0.8f + 0.2f * alpha.coerceIn(0f, 1f); scaleX = s; scaleY = s; rotationZ = if (v == Verdict.Done) -8f else if (v == Verdict.Later) 8f else 0f }
            .clip(RoundedCornerShape(16.dp)).background(Color(0xCC0E0E12)).border(3.dp, color, RoundedCornerShape(16.dp))
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = color, modifier = Modifier.size(26.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, color = color, fontSize = 24.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
    }
}

@Composable
private fun VerdictButton(icon: ImageVector, label: String, tint: Color, size: androidx.compose.ui.unit.Dp, filled: Boolean = false, onClick: () -> Unit) {
    val c = Matte.colors
    Box(
        Modifier.size(size).pressable(onClick, pressedScale = 0.88f).clip(CircleShape)
            .background(if (filled) tint else c.surface2).border(1.5.dp, if (filled) tint else tint.copy(alpha = 0.5f), CircleShape)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = if (filled) Color(0xFF0B1A12) else tint, modifier = Modifier.size(size * 0.46f))
    }
}

// ------------------------------------------------------------------ header pieces

@Composable
private fun KindSwitch(kind: OrgKind, onChange: (OrgKind) -> Unit) {
    val c = Matte.colors
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(42.dp).clip(RoundedCornerShape(50)).background(c.surface)) {
        val half = maxWidth / 2
        val x by animateFloatAsState(if (kind == OrgKind.Scenes) 0f else 1f, Motion.bouncy(), label = "kindPill")
        Box(Modifier.offset(x = half * x).width(half).fillMaxHeight().padding(4.dp).clip(RoundedCornerShape(50)).background(c.accent))
        Row(Modifier.fillMaxSize()) {
            OrgKind.entries.forEach { k ->
                val on = k == kind
                Box(Modifier.weight(1f).fillMaxHeight().pressable({ onChange(k) }, pressedScale = 0.96f), contentAlignment = Alignment.Center) {
                    Text(k.name, color = if (on) c.onAccent else c.text, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium)
                }
            }
        }
    }
}

@Composable
private fun ProgressStrip(remaining: Int?, doneToday: Int, kind: OrgKind) {
    val c = Matte.colors
    val total = (remaining ?: 0) + doneToday
    val frac by animateFloatAsState(if (total > 0) doneToday.toFloat() / total else 0f, tween(600), label = "orgProgress")
    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AnimatedContent(remaining, transitionSpec = { (slideInVertically { -it } + fadeIn()) togetherWith (slideOutVertically { it } + fadeOut()) }, label = "left") { r ->
                Text(
                    if (r == null) " " else "${Fmt.count(r)} ${if (kind == OrgKind.Scenes) "scenes" else "images"} to go",
                    color = c.textStrong, fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
                )
            }
            Spacer(Modifier.weight(1f))
            if (doneToday > 0) {
                Icon(Icons.Rounded.LocalFireDepartment, null, tint = c.star, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(3.dp))
                AnimatedContent(doneToday, transitionSpec = { (slideInVertically { it } + fadeIn()) togetherWith (slideOutVertically { -it } + fadeOut()) }, label = "done") { d ->
                    Text("$d done today", color = c.star, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Box(Modifier.fillMaxWidth().height(5.dp).clip(CircleShape).background(c.surface2)) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(frac).clip(CircleShape).background(Brush.horizontalGradient(listOf(c.accent, c.good))))
        }
    }
}

@Composable
private fun DeckSkeleton() {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Box(Modifier.fillMaxWidth().height(250.dp).clip(RoundedCornerShape(24.dp)).shimmer())
        Spacer(Modifier.height(12.dp))
        repeat(3) {
            Box(Modifier.fillMaxWidth().height(86.dp).clip(RoundedCornerShape(18.dp)).shimmer())
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun AllDone(kind: OrgKind, queue: OrgQueue, doneToday: Int, onCheckAgain: () -> Unit) {
    val c = Matte.colors
    val pop = remember { Animatable(0.4f) }
    LaunchedEffect(Unit) { pop.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow)) }
    Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Box(
            Modifier.size(112.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value }.clip(CircleShape)
                .background(Brush.radialGradient(listOf(c.good.copy(alpha = 0.35f), Color.Transparent))),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.TaskAlt, null, tint = c.good, modifier = Modifier.size(64.dp)) }
        Spacer(Modifier.height(16.dp))
        Text("All clear", color = c.textStrong, style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(6.dp))
        Text(
            "No ${if (kind == OrgKind.Scenes) "scenes" else "images"} left in “${queue.label}”." + if (doneToday > 0) " You organized $doneToday today." else "",
            color = c.muted, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        Spacer(Modifier.height(18.dp))
        // Files can become unorganized again from Stash's web UI while this screen is open.
        androidx.compose.material3.FilledTonalButton(onClick = onCheckAgain) {
            Icon(Icons.Rounded.Refresh, null, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Check again")
        }
    }
}
