package com.mennoxos.stash.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mennoxos.stash.data.HeatMap
import com.mennoxos.stash.ui.components.Fmt
import com.mennoxos.stash.ui.components.pressable
import com.mennoxos.stash.ui.theme.Matte
import kotlin.math.roundToInt

/**
 * "Most watched" curve that sits on the seek bar: a soft hill wherever the scene gets watched
 * most. It grows taller while you scrub, and the part already played is brighter.
 * Lives in the same 48dp box as the slider (track centred, 10dp side padding).
 */
@Composable
fun HeatCurve(heat: HeatMap, playedFrac: Float, scrubbing: Boolean, modifier: Modifier = Modifier) {
    val c = Matte.colors
    val tall by animateFloatAsState(if (scrubbing) 1f else 0f, tween(220), label = "heatTall")
    val hot = Color(0xFFFF7A45)
    Canvas(modifier.fillMaxWidth().height(48.dp).padding(horizontal = 10.dp)) {
        val raw = heat.values
        if (raw.size < 2) return@Canvas
        // Parts everyone sees once (the floor) stay flat; only what is rewatched rises.
        val floor = raw.minOrNull() ?: 0f
        val v = raw.map { ((it - floor) / (1f - floor).coerceAtLeast(0.05f)).coerceIn(0f, 1f) }
        // Sits on top of the slider's track (about 16dp thick around the centre line).
        val base = size.height / 2 - 7.dp.toPx()
        val h = (14.dp.toPx() + 16.dp.toPx() * tall)
        val step = size.width / (v.size - 1)
        val path = Path().apply {
            moveTo(0f, base)
            v.forEachIndexed { i, y -> lineTo(i * step, base - y * h) }
            lineTo(size.width, base)
            close()
        }
        val brush = Brush.verticalGradient(listOf(hot.copy(alpha = 0.85f), c.accent.copy(alpha = 0.25f)), startY = base - h, endY = base)
        val played = playedFrac.coerceIn(0f, 1f) * size.width
        clipRect(right = played) { drawPath(path, brush, alpha = 0.95f) }
        clipRect(left = played) { drawPath(path, brush, alpha = 0.38f + 0.3f * tall) }
    }
}

/**
 * The "Best part" pill, floating just above the curve's peak. Hidden while you're already there.
 */
@Composable
fun BestPartPill(heat: HeatMap, positionSec: Double, visible: Boolean, onJump: (Double) -> Unit, modifier: Modifier = Modifier) {
    val peak = heat.peakSec ?: return
    val near = positionSec in (peak - 4)..(peak + 25)
    val c = Matte.colors
    BoxWithConstraints(modifier.fillMaxWidth().padding(horizontal = 10.dp)) {
        val density = LocalDensity.current
        val wPx = with(density) { maxWidth.toPx() }
        val frac = (peak / heat.durationSec).toFloat().coerceIn(0f, 1f)
        val pillW = remember { intArrayOf(0) }
        AnimatedVisibility(
            visible && !near,
            enter = scaleIn(initialScale = 0.7f) + fadeIn(), exit = scaleOut(targetScale = 0.7f) + fadeOut(),
            modifier = Modifier.offset { IntOffset((frac * wPx - pillW[0] / 2f).coerceIn(0f, (wPx - pillW[0]).coerceAtLeast(0f)).roundToInt(), 0) },
        ) {
            Row(
                Modifier.onSizeChanged { pillW[0] = it.width }
                    .pressable({ onJump(peak) }, pressedScale = 0.9f)
                    .clip(RoundedCornerShape(50)).background(Color(0xE6151519))
                    .padding(start = 8.dp, end = 10.dp, top = 5.dp, bottom = 5.dp)
                    .semantics { contentDescription = "Jump to the best part" },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.LocalFireDepartment, null, tint = Color(0xFFFF7A45), modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("Best part", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(5.dp))
                Text(Fmt.durationMs((peak * 1000).toLong()), color = Color(0xAAFFFFFF), fontSize = 11.sp)
            }
        }
    }
}
