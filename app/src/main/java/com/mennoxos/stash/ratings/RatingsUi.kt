package com.mennoxos.stash.ratings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Accessibility
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Nightlight
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SportsMartialArts
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.TheaterComedy
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mennoxos.stash.StashApp
import com.mennoxos.stash.ui.components.RatingStars
import com.mennoxos.stash.ui.components.rememberHaptics
import com.mennoxos.stash.ui.theme.Matte
import com.mennoxos.stash.ui.theme.Motion
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin

/** The plugin's category icon keys, mapped to Material icons. */
fun catIcon(key: String?): ImageVector = when (key) {
    "smile" -> Icons.Rounded.Face
    "heart" -> Icons.Rounded.Favorite
    "flame" -> Icons.Rounded.LocalFireDepartment
    "sparkle", "sparkles" -> Icons.Rounded.AutoAwesome
    "gem" -> Icons.Rounded.Diamond
    "mic" -> Icons.Rounded.Mic
    "zap" -> Icons.Rounded.Bolt
    "film", "clapper" -> Icons.Rounded.Movie
    "brain" -> Icons.Rounded.Psychology
    "dumbbell" -> Icons.Rounded.FitnessCenter
    "user" -> Icons.Rounded.Person
    "droplet" -> Icons.Rounded.WaterDrop
    "figure" -> Icons.Rounded.Accessibility
    "repeat" -> Icons.Rounded.Repeat
    "shuffle" -> Icons.Rounded.Shuffle
    "scissors" -> Icons.Rounded.ContentCut
    "moon" -> Icons.Rounded.Nightlight
    "eye" -> Icons.Rounded.Visibility
    "humor" -> Icons.Rounded.TheaterComedy
    else -> Icons.Rounded.Star
}

/** Score tiers, the same cut-offs as the web card. */
@Composable
fun tierColor(v: Double?): Color {
    val c = Matte.colors
    return when {
        v == null -> c.muted
        v >= 85 -> c.star
        v >= 70 -> c.accent
        v >= 50 -> c.text
        else -> c.muted
    }
}

fun parseHex(s: String?): Color? = runCatching {
    val h = s!!.removePrefix("#")
    if (h.length == 6) Color(("FF$h").toLong(16)) else null
}.getOrNull()

/**
 * A segmented rating bar: tap or slide across it to rate, snapping to the plugin's step. A tap on the
 * current value clears it. [onCommit] fires once per gesture.
 */
@Composable
fun RatingBar(cfg: RatingsConfig, value: Double?, tint: Color, onCommit: (Double?) -> Unit, modifier: Modifier = Modifier) {
    val c = Matte.colors
    val haptic = rememberHaptics()
    var preview by remember { mutableStateOf<Double?>(null) }
    val shown = preview ?: value ?: 0.0
    val n = cfg.segments
    Row(
        modifier
            .height(28.dp)
            .semantics { contentDescription = "Rating"; stateDescription = cfg.format(value) }
            .pointerInput(cfg, value) {
                detectTapGestures { o ->
                    val v = cfg.valueAt((o.x / size.width).coerceIn(0f, 1f))
                    haptic(HapticFeedbackType.TextHandleMove)
                    onCommit(if (value != null && kotlin.math.abs(v - value) < 0.5) null else v)
                }
            }
            .pointerInput(cfg, value) {
                detectHorizontalDragGestures(
                    onDragStart = { o -> preview = cfg.valueAt((o.x / size.width).coerceIn(0f, 1f)) },
                    onDragEnd = { preview?.let(onCommit); preview = null },
                    onDragCancel = { preview = null },
                ) { change, _ ->
                    val v = cfg.valueAt((change.position.x / size.width).coerceIn(0f, 1f))
                    if (v != preview) haptic(HapticFeedbackType.TextHandleMove)
                    preview = v
                }
            },
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (i in 0 until n) {
            val target = ((shown / 100.0) * n - i).coerceIn(0.0, 1.0).toFloat()
            val fill by animateFloatAsState(target, Motion.snappy(), label = "seg")
            Box(Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(5.dp)).background(c.surface3)) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(fill).clip(RoundedCornerShape(5.dp)).background(tint))
            }
        }
    }
}

/** Category profile as a radar, like the web card. Needs three or more categories. */
@Composable
fun RatingRadar(cats: List<RCategory>, ratings: Map<String, Double>, modifier: Modifier = Modifier, color: Color = Matte.colors.accent) {
    val c = Matte.colors
    val grow = remember { Animatable(0f) }
    LaunchedEffect(Unit) { grow.animateTo(1f, tween(Motion.LONG, easing = Motion.emphasizedDecel)) }
    Canvas(modifier) {
        val n = cats.size
        if (n < 3) return@Canvas
        val cx = size.width / 2; val cy = size.height / 2
        val r = minOf(size.width, size.height) / 2 * 0.92f
        fun pt(i: Int, f: Float): Offset {
            val a = -Math.PI / 2 + i * 2 * Math.PI / n
            return Offset(cx + (cos(a) * r * f).toFloat(), cy + (sin(a) * r * f).toFloat())
        }
        for (lv in listOf(0.25f, 0.5f, 0.75f, 1f)) {
            val p = Path()
            for (i in 0 until n) { val q = pt(i, lv); if (i == 0) p.moveTo(q.x, q.y) else p.lineTo(q.x, q.y) }
            p.close()
            drawPath(p, c.border.copy(alpha = 0.9f), style = Stroke(1.dp.toPx()))
        }
        for (i in 0 until n) drawLine(c.border, Offset(cx, cy), pt(i, 1f), 1.dp.toPx())
        val shape = Path()
        for (i in 0 until n) {
            val v = ((ratings[cats[i].id] ?: 0.0) / 100.0).toFloat() * grow.value
            val q = pt(i, v)
            if (i == 0) shape.moveTo(q.x, q.y) else shape.lineTo(q.x, q.y)
        }
        shape.close()
        drawPath(shape, color.copy(alpha = 0.28f))
        drawPath(shape, color, style = Stroke(2.dp.toPx()))
        for (i in 0 until n) {
            val v = ratings[cats[i].id] ?: continue
            drawCircle(color, 3.dp.toPx(), pt(i, (v / 100.0).toFloat() * grow.value))
        }
    }
}

/**
 * The unified rating for a performer or scene: overall score, Elo and a tap to open every
 * category. Writes go through the Stash Ratings plugin's fields, so the web UI shows the same.
 * When no categories exist for this kind it falls back to Stash's own five stars.
 */
@Composable
fun RatingsPanel(
    kind: RKind,
    id: String,
    native: Int?,
    /** The score changed the native rating (already written by the plugin rules): update the screen. */
    onNativeShown: (Int?) -> Unit,
    /** No categories for this kind: the stars write Stash's own rating directly. */
    onRateNative: (Int?) -> Unit,
    onPlayVs: (() -> Unit)?,
    modifier: Modifier = Modifier,
    trailing: @Composable () -> Unit = {},
) {
    val c = Matte.colors
    val repo = StashApp.container.ratings
    val scope = rememberCoroutineScope()
    val haptic = rememberHaptics()
    var cfg by remember { mutableStateOf(repo.config.value) }
    var state by remember(kind, id) { mutableStateOf<EntityState?>(null) }
    var open by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(kind, id) {
        runCatching { cfg = repo.loadConfig() }
        runCatching { repo.get(kind, id) }.onSuccess { state = it }.onFailure { error = it.message }
        repo.changes.collect { (k, i) -> if (k == kind && i == id) runCatching { repo.get(kind, id) }.onSuccess { state = it } }
    }
    val conf = cfg ?: RatingsConfig()
    val cats = conf.categoriesFor(kind)
    val st = state

    if (cats.isEmpty()) {
        Row(modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.surface).padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Your rating", color = c.muted, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(start = 8.dp).weight(1f))
            RatingStars(native, onRateNative, size = 22.dp)
            trailing()
        }
        return
    }

    val ratings = st?.r?.ratings ?: emptyMap()
    val agg = aggregate(conf, kind, ratings)
    val score = agg.score
    val scoreTint = tierColor(score)

    fun commit(cat: String, v: Double?) {
        val cur = state ?: return
        val next = ratings.toMutableMap().apply { if (v == null) remove(cat) else put(cat, v) }
        val newAgg = aggregate(conf, kind, next)
        state = cur.copy(r = cur.r.copy(ratings = next, score = newAgg.score))
        if (conf.syncFor(kind)) toNative(newAgg.score)?.let(onNativeShown)
        scope.launch {
            runCatching { repo.set(kind, id, mapOf(cat to v)) }
                .onSuccess { state = it }
                .onFailure { error = "Couldn't save: ${it.message}"; runCatching { repo.get(kind, id) }.onSuccess { s -> state = s } }
        }
    }

    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(c.surface).animateContentSize(tween(Motion.MEDIUM, easing = Motion.emphasized))) {
        Row(
            Modifier.fillMaxWidth().clickable { haptic(HapticFeedbackType.TextHandleMove); open = !open }.padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Your rating", color = c.muted, style = MaterialTheme.typography.labelLarge)
                Row(verticalAlignment = Alignment.Bottom) {
                    val pop = remember { Animatable(1f) }
                    LaunchedEffect(score) { if (score != null) { pop.snapTo(0.85f); pop.animateTo(1f, Motion.bouncy()) } }
                    val col by animateColorAsState(scoreTint, label = "scoreTint")
                    Text(if (st == null) "…" else conf.format(score), color = col, fontSize = 30.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value })
                    Text(" / ${conf.scaleInfo.max.let { if (it == it.toLong().toDouble()) it.toLong().toString() else it.toString() }}",
                        color = c.muted, fontSize = 14.sp, modifier = Modifier.padding(bottom = 5.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(if (agg.rated == 0) "tap to rate" else "${agg.rated} of ${agg.total}", color = c.muted, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(bottom = 6.dp))
                }
            }
            st?.r?.vs?.takeIf { it.ranked }?.let { vs ->
                Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(end = 4.dp)) {
                    Text("${Math.round(vs.elo)}", color = c.textStrong, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text("Elo · ${vs.wins}–${vs.losses}", color = c.muted, style = MaterialTheme.typography.labelSmall)
                }
            }
            trailing()
            val rot by animateFloatAsState(if (open) 180f else 0f, Motion.snappy(), label = "chev")
            Icon(Icons.Rounded.ExpandMore, if (open) "Collapse" else "Rate categories", tint = c.muted,
                modifier = Modifier.padding(horizontal = 8.dp).graphicsLayer { rotationZ = rot })
        }
        AnimatedVisibility(open && st != null, enter = expandVertically(tween(Motion.MEDIUM, easing = Motion.emphasizedDecel)) + fadeIn(), exit = shrinkVertically(tween(Motion.SHORT)) + fadeOut()) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp)) {
                if (cats.size >= 3) {
                    RatingRadar(cats, ratings, Modifier.fillMaxWidth().height(170.dp).padding(vertical = 8.dp), color = c.accent)
                }
                cats.forEach { cat ->
                    val v = ratings[cat.id]
                    val tint = parseHex(cat.color)?.takeIf { cat.color != "#8da2b8" } ?: c.accent
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(catIcon(cat.icon), null, tint = if (v != null) tint else c.muted, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(cat.name, color = if (v != null) c.text else c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(112.dp))
                        RatingBar(conf, v, tint, { nv -> commit(cat.id, nv) }, Modifier.weight(1f))
                        Text(conf.format(v), color = if (v != null) c.textStrong else c.muted, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.width(40.dp).padding(start = 8.dp), maxLines = 1)
                    }
                }
                error?.let { Text(it, color = c.like, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 4.dp)) }
                if (onPlayVs != null) {
                    val vs = st?.r?.vs
                    Row(
                        Modifier.padding(top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp))
                            .background(Brush.horizontalGradient(listOf(c.star.copy(alpha = 0.16f), c.surface2)))
                            .clickable(onClick = onPlayVs).padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.EmojiEvents, null, tint = c.star, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(
                            if (vs == null || !vs.ranked) "No VS matches yet" else buildString {
                                append("${vs.wins}W ${vs.losses}L"); if (vs.draws > 0) append(" ${vs.draws}D")
                                if (vs.bestStreak > 1) append(" · best streak ${vs.bestStreak}")
                                if (vs.titles > 0) append(" · ${vs.titles} ${if (vs.titles == 1) "title" else "titles"}")
                            },
                            color = c.text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f),
                        )
                        Text("Play VS", color = c.star, fontWeight = FontWeight.Bold)
                    }
                }
                Text(
                    "Synced with Stash Ratings on the web.",
                    color = c.muted.copy(alpha = 0.7f), style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 10.dp),
                )
            }
        }
    }
}
