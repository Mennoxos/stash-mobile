package com.mennoxos.stash.ui.components

import androidx.compose.animation.AnimatedVisibilityScope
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

/**
 * Remembers which card the user opened, so the detail screen morphs out of that exact card even
 * when the same scene is on screen more than once (two Home rows, for example).
 */
object SharedKeys {
    private val pending = HashMap<String, String>()
    fun open(kind: String, id: String, origin: String) { pending["$kind/$id"] = "$kind/$origin/$id" }
    fun take(kind: String, id: String): String? = pending.remove("$kind/$id")
    fun key(kind: String, id: String, origin: String) = "$kind/$origin/$id"
}

/** Shared bounds between a card's image and the detail header, when a transition is running. */
@OptIn(ExperimentalSharedTransitionApi::class)
fun Modifier.sharedMedia(key: String?): Modifier = composed {
    val shared = LocalSharedScope.current
    val nav = LocalNavScope.current
    if (key == null || shared == null || nav == null || Matte.look.reduceMotion) return@composed this
    with(shared) {
        this@composed.sharedBounds(
            rememberSharedContentState(key),
            animatedVisibilityScope = nav,
        )
    }
}
