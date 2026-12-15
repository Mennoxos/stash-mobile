package com.mennoxos.stash.ratings

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Leaderboard
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mennoxos.stash.ui.components.StashImage
import com.mennoxos.stash.ui.components.pressable
import com.mennoxos.stash.ui.components.rememberHaptics
import com.mennoxos.stash.ui.nav.Nav
import com.mennoxos.stash.ui.theme.Matte
import com.mennoxos.stash.ui.theme.Motion
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/** Full-screen VS arena: pick a mode, then tap the one you like more. */
@Composable
fun VsScreen(nav: Nav, kind: RKind, focus: String?) {
    val vm: VsViewModel = viewModel()
    LaunchedEffect(Unit) { vm.init(kind, focus) }
    val s by vm.ui.collectAsStateWithLifecycle()
    val c = Matte.colors
    Column(Modifier.fillMaxSize().background(c.bg).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { if (s.phase == Phase.Playing || s.phase == Phase.Champion) vm.endSession() else nav.back() }) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = c.textStrong)
            }
            Text("VS", color = c.textStrong, fontSize = 22.sp, fontWeight = FontWeight.Black, letterSpacing = 3.sp)
            Spacer(Modifier.weight(1f))
            Segmented(RKind.entries.map { it.plural }, RKind.entries.indexOf(s.kind)) { vm.setKind(RKind.entries[it]) }
            IconButton(onClick = { nav.ratings(s.kind.key) }) { Icon(Icons.Rounded.Leaderboard, "Rankings and stats", tint = c.text) }
        }
        Crossfade(s.phase, label = "phase", animationSpec = tween(Motion.MEDIUM)) { phase ->
            when (phase) {
                Phase.Setup -> Setup(s, vm)
                Phase.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Building the pool…", color = c.muted) }
                Phase.Error -> Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Text(s.error ?: "Something went wrong", color = c.text, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(16.dp))
                    OutlinedButton(onClick = vm::endSession) { Text("Back") }
                }
                Phase.Playing -> Arena(s, vm, nav)
                Phase.Champion -> Champion(s, vm, nav)
            }
        }
    }
}

@Composable
fun Segmented(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val c = Matte.colors
    val haptic = rememberHaptics()
    Row(Modifier.clip(RoundedCornerShape(50)).background(c.surface).padding(3.dp)) {
        labels.forEachIndexed { i, l ->
            val on = i == selected
            val bg by androidx.compose.animation.animateColorAsState(if (on) c.accent else Color.Transparent, label = "seg")
            Text(
                l, color = if (on) c.onAccent else c.muted, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, fontSize = 13.sp,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(bg)
                    .pressable({ haptic(HapticFeedbackType.TextHandleMove); onSelect(i) }, pressedScale = 0.94f)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun Setup(s: VsUi, vm: VsViewModel) {
    val c = Matte.colors
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(8.dp))
        Text("Who wins?", color = c.textStrong, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text(
            "Two ${s.kind.plural.lowercase()} at a time. Tap the one you like more. Every pick moves an Elo ranking that the web plugin shares.",
            color = c.muted, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp, bottom = 16.dp),
        )
        VsMode.entries.forEachIndexed { i, m ->
            val on = s.mode == m
            val icon = when (m) { VsMode.Ranked -> Icons.Rounded.TrendingUp; VsMode.WinnerStays -> Icons.Rounded.LocalFireDepartment; VsMode.Tournament -> Icons.Rounded.AccountTree }
            val tint = when (m) { VsMode.Ranked -> c.accent; VsMode.WinnerStays -> Color(0xFFFF7A45); VsMode.Tournament -> c.star }
            val border by androidx.compose.animation.animateColorAsState(if (on) tint else c.border, label = "modeBorder")
            Row(
                Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(20.dp))
                    .background(Brush.linearGradient(listOf(tint.copy(alpha = if (on) 0.22f else 0.08f), c.surface)))
                    .border(BorderStroke(if (on) 2.dp else 1.dp, border), RoundedCornerShape(20.dp))
                    .pressable({ vm.setMode(m) }, pressedScale = 0.97f).padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(44.dp).clip(CircleShape).background(tint.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
                    Icon(icon, null, tint = tint)
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(m.title, color = c.textStrong, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text(m.blurb, color = c.muted, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text("Pool", color = c.muted, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(bottom = 6.dp))
        val pools = listOf(Pool.All to "All", Pool.Favorites to if (s.kind == RKind.Performer) "Favorites" else "4+ stars", Pool.Rated to "Rated", Pool.Ranked to "In VS")
        Segmented(pools.map { it.second }, pools.indexOfFirst { it.first == s.pool }) { vm.setPool(pools[it].first) }
        if (s.mode == VsMode.Tournament) {
            Text("Entrants", color = c.muted, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp))
            val sizes = listOf(4, 8, 16, 32)
            Segmented(sizes.map { it.toString() }, sizes.indexOf(s.size)) { vm.setSize(sizes[it]) }
        }
        Spacer(Modifier.height(24.dp))
        Button(
            onClick = vm::start, modifier = Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(18.dp),
            colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
        ) { Text("Start ${s.mode.title.lowercase()}", fontWeight = FontWeight.Bold, fontSize = 16.sp) }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun Arena(s: VsUi, vm: VsViewModel, nav: Nav) {
    val c = Matte.colors
    val pair = s.pair ?: return
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        // status line: mode, round, streak, matches
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            val bits = buildList {
                add(s.mode.title)
                s.bracket?.let { add("${it.roundName} ${it.idx + 1}/${it.round.size}") }
                if (s.mode == VsMode.WinnerStays && s.champ != null) add("streak ${s.streak}")
                add("${s.matches} ${if (s.matches == 1) "match" else "matches"}")
            }
            Text(bits.joinToString("  ·  ").uppercase(), color = c.muted, fontSize = 11.sp, letterSpacing = 1.sp, fontWeight = FontWeight.SemiBold)
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val gap = 10.dp
            val each = (maxHeight - gap) / 2
            Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                Slot(pair.first, Winner.A, s, vm, Modifier.fillMaxWidth().height(each), fromLeft = true)
                Slot(pair.second, Winner.B, s, vm, Modifier.fillMaxWidth().height(each), fromLeft = false)
            }
            VsMedallion(Modifier.align(Alignment.Center), s.busy)
        }
        s.error?.let {
            Text(it, color = c.like, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 6.dp).pressable(vm::dismissError))
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
            if (s.mode != VsMode.Tournament) {
                Pill("Draw", enabled = !s.busy) { vm.pick(Winner.Draw) }
                Pill("Skip", enabled = !s.busy) { vm.skip() }
            }
            Pill(if (s.mode == VsMode.Tournament) "Abandon" else "End", enabled = true) { vm.endSession() }
            s.best?.takeIf { it.second > 1 }?.let { Text("Best: ${it.first} × ${it.second}", color = c.star, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}

@Composable
private fun Pill(label: String, enabled: Boolean, onClick: () -> Unit) {
    val c = Matte.colors
    Text(
        label, color = if (enabled) c.text else c.muted, fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(c.surface)
            .then(if (enabled) Modifier.pressable(onClick, pressedScale = 0.92f) else Modifier)
            .padding(horizontal = 18.dp, vertical = 10.dp),
    )
}

/** One side of the arena. A new fighter slides in from its side; a champion who stays doesn't move. */
@Composable
private fun Slot(e: VsEntry, side: Winner, s: VsUi, vm: VsViewModel, modifier: Modifier, fromLeft: Boolean) {
    val reduce = Matte.look.reduceMotion
    AnimatedContent(
        targetState = e, contentKey = { it.id }, modifier = modifier, label = "fighter",
        transitionSpec = {
            if (reduce) fadeIn() togetherWith fadeOut()
            else (slideInHorizontally(tween(Motion.LONG, easing = Motion.emphasizedDecel)) { if (fromLeft) -it else it } + fadeIn(tween(Motion.MEDIUM)))
                .togetherWith(fadeOut(tween(Motion.SHORT)) + androidx.compose.animation.scaleOut(tween(Motion.SHORT), targetScale = 0.9f))
        },
    ) { entry ->
        Fighter(entry, side, s, Modifier.fillMaxSize()) { vm.pick(side) }
    }
}

@Composable
private fun Fighter(e: VsEntry, side: Winner, s: VsUi, modifier: Modifier, onPick: () -> Unit) {
    val c = Matte.colors
    val haptic = rememberHaptics()
    val last = s.last
    val won = last != null && last.w == side
    val lost = last != null && last.w != Winner.Draw && last.w != side
    val draw = last?.w == Winner.Draw
    val scale by animateFloatAsState(if (won) 1.025f else if (lost) 0.95f else 1f, Motion.bouncy(), label = "fScale")
    val dim by animateFloatAsState(if (lost) 0.42f else 1f, tween(Motion.MEDIUM), label = "fDim")
    val glow by animateFloatAsState(if (won) 1f else 0f, tween(Motion.MEDIUM), label = "fGlow")
    val isChamp = s.mode == VsMode.WinnerStays && s.champ == e.id
    val delta = if (side == Winner.A) last?.da else last?.db
    val shape = RoundedCornerShape(24.dp)
    Box(
        modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .shadow((18 * glow).dp, shape, ambientColor = c.star, spotColor = c.star)
            .clip(shape)
            .background(c.surface)
            .border(BorderStroke(if (won || draw) 3.dp else 1.dp, if (won) c.star else if (draw) c.accent else c.border), shape)
            .pressable(if (s.busy) null else ({ haptic(HapticFeedbackType.LongPress); onPick() }), pressedScale = 0.97f),
    ) {
        StashImage(e.image, Modifier.fillMaxSize().graphicsLayer { alpha = dim }, contentScale = ContentScale.Crop)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Transparent, 0.55f to Color.Transparent, 1f to Color(0xE6000000))))
        Column(Modifier.align(Alignment.BottomStart).padding(16.dp).graphicsLayer { alpha = dim }) {
            Text(e.name, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (e.sub.isNotBlank()) Text(e.sub, color = Color(0xCCFFFFFF), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val st = e.stats
            Text(
                (if (st.ranked) "${st.elo.roundToInt()} Elo · ${st.wins}–${st.losses}" else "New to VS") +
                    (e.score?.let { "  ·  ★ ${StashAppConfig.format(it)}" } ?: ""),
                color = Color(0xB3FFFFFF), fontSize = 12.sp,
            )
        }
        if (isChamp) {
            Row(
                Modifier.align(Alignment.TopStart).padding(12.dp).clip(RoundedCornerShape(50)).background(c.star).padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.LocalFireDepartment, null, tint = Color(0xFF1A1408), modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("${s.streak}", color = Color(0xFF1A1408), fontWeight = FontWeight.Black, fontSize = 13.sp)
            }
        }
        if (delta != null) {
            val pop = remember { Animatable(0.4f) }
            LaunchedEffect(Unit) { pop.animateTo(1f, Motion.bouncy()) }
            val up = delta >= 0
            Text(
                (if (up) "+" else "−") + kotlin.math.abs(delta.roundToInt()),
                color = if (up) c.good else c.like, fontSize = 30.sp, fontWeight = FontWeight.Black,
                modifier = Modifier.align(Alignment.Center).graphicsLayer { scaleX = pop.value; scaleY = pop.value; alpha = pop.value.coerceIn(0f, 1f) }
                    .clip(RoundedCornerShape(50)).background(Color(0xCC0A0B0D)).padding(horizontal = 18.dp, vertical = 6.dp),
            )
        }
    }
}

/** Formats a 0..100 score with the plugin's current scale (cached config). */
private object StashAppConfig {
    fun format(v: Double): String = (com.mennoxos.stash.StashApp.container.ratings.config.value ?: RatingsConfig()).format(v)
}

@Composable
private fun VsMedallion(modifier: Modifier, busy: Boolean) {
    val c = Matte.colors
    val spin = rememberInfiniteTransition(label = "vs")
    val pulse by spin.animateFloat(1f, 1.08f, infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Reverse), label = "pulse")
    val s = if (busy || Matte.look.reduceMotion) 1f else pulse
    Box(
        modifier.size(58.dp).graphicsLayer { scaleX = s; scaleY = s }.shadow(12.dp, CircleShape).clip(CircleShape)
            .background(Brush.linearGradient(listOf(c.surface3, c.surface))).border(BorderStroke(2.dp, c.star.copy(alpha = 0.7f)), CircleShape),
        contentAlignment = Alignment.Center,
    ) { Text("VS", color = c.textStrong, fontWeight = FontWeight.Black, fontSize = 18.sp, letterSpacing = 1.sp) }
}

@Composable
private fun Champion(s: VsUi, vm: VsViewModel, nav: Nav) {
    val c = Matte.colors
    val e = s.champion ?: return
    val enter = remember { Animatable(0f) }
    LaunchedEffect(e.id) { enter.animateTo(1f, Motion.bouncy()) }
    Box(Modifier.fillMaxSize()) {
        Confetti(Modifier.fillMaxSize())
        Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.EmojiEvents, null, tint = c.star)
                Spacer(Modifier.width(6.dp))
                Text("CHAMPION OF ${s.bracket?.size ?: ""}", color = c.star, fontWeight = FontWeight.Black, letterSpacing = 2.sp, fontSize = 13.sp)
            }
            Spacer(Modifier.height(16.dp))
            Box(
                Modifier.width(220.dp).aspectRatio(if (e.kind == RKind.Scene) 16f / 10f else 3f / 4f)
                    .graphicsLayer { scaleX = enter.value; scaleY = enter.value }
                    .shadow(30.dp, RoundedCornerShape(24.dp), ambientColor = c.star, spotColor = c.star)
                    .clip(RoundedCornerShape(24.dp)).border(BorderStroke(3.dp, c.star), RoundedCornerShape(24.dp))
                    .pressable({ if (e.kind == RKind.Scene) nav.scene(e.id) else nav.performer(e.id) }),
            ) { StashImage(e.image, Modifier.fillMaxSize()) }
            Spacer(Modifier.height(16.dp))
            Text(e.name, color = c.textStrong, fontSize = 26.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Text("${e.stats.elo.roundToInt()} Elo · ${e.stats.titles} ${if (e.stats.titles == 1) "title" else "titles"}", color = c.muted)
            Spacer(Modifier.height(24.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = vm::start, shape = RoundedCornerShape(16.dp), colors = ButtonDefaults.buttonColors(containerColor = c.star, contentColor = Color(0xFF1A1408))) {
                    Text("New tournament", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(onClick = vm::endSession, shape = RoundedCornerShape(16.dp)) { Text("Done", color = c.text) }
            }
        }
    }
}

/** A short burst of falling confetti in the theme's colours. */
@Composable
private fun Confetti(modifier: Modifier) {
    val c = Matte.colors
    if (Matte.look.reduceMotion) return
    val t = rememberInfiniteTransition(label = "confetti")
    val p by t.animateFloat(0f, 1f, infiniteRepeatable(tween(3200, easing = LinearEasing)), label = "p")
    val bits = remember { List(70) { Triple(Random.nextFloat(), Random.nextFloat(), Random.nextInt(4)) } }
    val colors = listOf(c.star, c.accent, c.like, c.good)
    Canvas(modifier) {
        bits.forEach { (x, phase, ci) ->
            val y = ((p + phase) % 1f) * (size.height + 40f) - 20f
            val sway = sin((p + phase) * 6.28f * 2) * 14f
            val r = 3f + ci
            val cx = x * size.width + sway
            val ang = (p + phase) * 6.28f * 3
            drawLine(colors[ci].copy(alpha = 0.85f), Offset(cx - cos(ang) * r * 1.6f, y - sin(ang) * r), Offset(cx + cos(ang) * r * 1.6f, y + sin(ang) * r), strokeWidth = r)
        }
    }
}
