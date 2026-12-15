package com.mennoxos.stash.ui.components

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.mennoxos.stash.ui.theme.Matte
import com.mennoxos.stash.ui.theme.Motion
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Tap haptics that respect the "Haptics" setting. */
@Composable
fun rememberHaptics(): (HapticFeedbackType) -> Unit {
    val h = LocalHapticFeedback.current
    val on = Matte.look.haptics
    return remember(h, on) { { t -> if (on) h.performHapticFeedback(t) } }
}

/**
 * Click with a soft spring "press": the element shrinks a little under the finger and bounces back.
 * Long press gives a haptic tick.
 */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.pressable(
    onClick: (() -> Unit)?,
    onLongClick: (() -> Unit)? = null,
    pressedScale: Float = 0.96f,
    ripple: Boolean = false,
): Modifier = composed {
    if (onClick == null && onLongClick == null) return@composed this
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val reduce = Matte.look.reduceMotion
    val haptic = rememberHaptics()
    val scale by animateFloatAsState(if (pressed && !reduce) pressedScale else 1f, Motion.bouncy(), label = "press")
    this
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .combinedClickable(
            interactionSource = interaction,
            indication = if (ripple) androidx.compose.material3.ripple() else null,
            onClick = { onClick?.invoke() },
            onLongClick = onLongClick?.let { l -> { haptic(HapticFeedbackType.LongPress); l() } },
        )
}

/** Loading shimmer: a soft highlight sweeping across a placeholder. */
fun Modifier.shimmer(shape: Shape? = null): Modifier = composed {
    val c = Matte.colors
    val t = rememberInfiniteTransition(label = "shimmer")
    val x by t.animateFloat(-1f, 2f, infiniteRepeatable(tween(1300, easing = LinearEasing), RepeatMode.Restart), label = "x")
    val w = with(LocalDensity.current) { 420.dp.toPx() }
    val brush = Brush.linearGradient(
        listOf(c.surface2, c.surface3, c.surface2),
        start = Offset(x * w - w / 2, 0f), end = Offset(x * w + w / 2, w / 3),
    )
    if (shape != null) this.background(brush, shape) else this.background(brush)
}

/**
 * Fades and lifts an item in the first time it appears (staggered by [index]); it doesn't replay
 * when the item scrolls back into view.
 */
fun Modifier.appear(index: Int = 0): Modifier = composed {
    val reduce = Matte.look.reduceMotion
    var done by rememberSaveable { mutableStateOf(reduce) }
    if (done) return@composed this
    val a = remember { Animatable(0f) }
    val lift = with(LocalDensity.current) { 18.dp.toPx() }
    LaunchedEffect(Unit) {
        delay((index.coerceAtMost(10) * 35).toLong())
        launch { a.animateTo(1f, tween(Motion.MEDIUM, easing = Motion.emphasizedDecel)) }.join()
        done = true
    }
    this.graphicsLayer {
        alpha = a.value
        translationY = (1f - a.value) * lift
    }
}

// ---------- shared element transitions (card → detail) ----------

@OptIn(ExperimentalSharedTransitionApi::class)
val LocalSharedScope = compositionLocalOf<SharedTransitionScope?> { null }
val LocalNavScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

/** How a pushed page arrives when it was opened from something on screen. */
enum class Hero {
    /** A card's picture flies into the new page (scenes, performers, images). */
    Media,
    /** A menu tile grows into the whole page while the menu sinks back behind it. */
    Menu,
}

/**
 * Remembers which card the user opened, so the detail screen morphs out of that exact card even
 * when the same scene is on screen more than once (two Home rows, for example). It also remembers
 * which back stack entries were opened that way, so the page transitions can step aside and let the
 * shared element carry the motion instead of fighting it with a slide.
 */
object SharedKeys {
    private val pending = HashMap<String, String>()
    private var armed: Hero? = null
    private var armedAt = 0L
    private val entries = HashMap<String, Hero>()
    private fun arm(h: Hero) { armed = h; armedAt = android.os.SystemClock.uptimeMillis() }
    private val peeks = HashMap<String, Any>()
    /**
     * A card was tapped. [peek] is what the card already knows (the list item), so the page it opens
     * can draw the same picture straight away instead of flying a blank placeholder.
     */
    fun open(kind: String, id: String, origin: String, peek: Any? = null) {
        pending["$kind/$id"] = "$kind/$origin/$id"
        if (peek != null) { if (peeks.size > 64) peeks.clear(); peeks["$kind/$id"] = peek }
        arm(Hero.Media)
    }
    @Suppress("UNCHECKED_CAST")
    fun <T> peek(kind: String, id: String): T? = peeks["$kind/$id"] as? T
    fun take(kind: String, id: String): String? = pending.remove("$kind/$id")
    fun key(kind: String, id: String, origin: String) = "$kind/$origin/$id"
    fun menu(key: String) = "menu/$key"
    /** The next navigation grows out of a menu tile. */
    fun armMenu() = arm(Hero.Menu)
    /** Called by navigation right after pushing [entryId]. A tap that didn't navigate straight away (a long press menu, say) doesn't count. */
    fun bind(entryId: String?) {
        val a = armed ?: return
        armed = null
        if (entryId != null && android.os.SystemClock.uptimeMillis() - armedAt < 1000) entries[entryId] = a
    }
    fun disarm() { armed = null }
    fun heroOf(entryId: String?): Hero? = entryId?.let { entries[it] }
}

/** True while the page this is in is still moving (pushed, popped or mid back-gesture). */
@Composable
fun pageMoving(): Boolean {
    val nav = LocalNavScope.current ?: return false
    return nav.transition.currentState != EnterExitState.Visible || nav.transition.targetState != EnterExitState.Visible
}

/**
 * The picture of a card and the matching picture on the page it opens are the same element: while
 * the page changes, only one copy is drawn and it flies between the two places. (No crossfade, so
 * there is no ghosting.) [corner] is the rounding it has while settled on this page; in flight the
 * corners morph to the other side's.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
fun Modifier.sharedMedia(key: String?, corner: Dp = 0.dp, flightCorner: Dp = 14.dp): Modifier = composed {
    val shared = LocalSharedScope.current
    val nav = LocalNavScope.current
    if (key == null || shared == null || nav == null || Matte.look.reduceMotion) return@composed this
    val r by nav.transition.animateDp({ tween(Motion.PAGE, easing = Motion.emphasized) }, label = "heroCorner") {
        if (it == EnterExitState.Visible) corner else flightCorner
    }
    with(shared) {
        this@composed
            .sharedElement(
                rememberSharedContentState(key),
                animatedVisibilityScope = nav,
                boundsTransform = HeroBounds,
            )
            .clip(RoundedCornerShape(r))
    }
}

/**
 * A menu tile and the page it opens. The page is laid out at full size and scaled into the tile
 * (no relayout every frame), the tile's own face fades out as the page fades in, and the clip keeps
 * the rounded tile shape until the page lands.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
fun Modifier.menuMorph(key: String, corner: Dp = 20.dp, page: Boolean = false): Modifier = composed {
    val shared = LocalSharedScope.current
    val nav = LocalNavScope.current
    if (shared == null || nav == null || Matte.look.reduceMotion) return@composed this
    with(shared) {
        this@composed.sharedBounds(
            rememberSharedContentState(SharedKeys.menu(key)),
            animatedVisibilityScope = nav,
            // The tile's face is gone in the first few frames; the page shows up right behind it.
            enter = fadeIn(tween(220, easing = LinearOutSlowInEasing)),
            exit = fadeOut(tween(90, easing = FastOutLinearInEasing)),
            boundsTransform = HeroBounds,
            // The page is scaled (cheap, and it keeps its layout); the tile simply re-lays out so its
            // icon and label don't balloon while it fades.
            resizeMode = if (page) SharedTransitionScope.ResizeMode.scaleToBounds(ContentScale.FillWidth, Alignment.TopCenter)
            else SharedTransitionScope.ResizeMode.RemeasureToBounds,
            clipInOverlayDuringTransition = OverlayClip(RoundedCornerShape(corner)),
        )
    }
}

/** A page that can grow out of a menu tile with the same [key]. */
@Composable
fun MenuPage(key: String, content: @Composable () -> Unit) {
    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().menuMorph(key, corner = 24.dp, page = true).background(Matte.colors.bg)) { content() }
}

/** One curve for every flight, so pictures and pages land together. */
@OptIn(ExperimentalSharedTransitionApi::class)
private val HeroBounds = BoundsTransform { _, _ -> tween(Motion.PAGE, easing = Motion.emphasized) }
