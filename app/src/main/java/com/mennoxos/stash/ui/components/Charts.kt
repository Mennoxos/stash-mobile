package com.mennoxos.stash.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mennoxos.stash.data.StatsGridCell
import com.mennoxos.stash.data.StatsSeries
import com.mennoxos.stash.ui.theme.Matte

/** Activity columns (time per day or month), one muted accent like the Stash Stats charts. */
@Composable
fun ActivityColumns(series: List<StatsSeries>, modifier: Modifier = Modifier) {
    val c = Matte.colors
    if (series.isEmpty()) return
    val max = series.maxOf { it.secs }.coerceAtLeast(1.0)
    Column(modifier) {
        Canvas(Modifier.fillMaxWidth().height(120.dp)) {
            val n = series.size
            val gap = if (n > 60) 1f else 3f
            val w = ((size.width - gap * (n - 1)) / n).coerceAtLeast(1f)
            series.forEachIndexed { i, s ->
                val h = (s.secs / max * size.height).toFloat().coerceAtLeast(if (s.secs > 0) 2f else 0f)
                drawRoundRect(c.accent, topLeft = Offset(i * (w + gap), size.height - h), size = Size(w, h), cornerRadius = CornerRadius(2f, 2f))
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            Text(series.first().k, color = c.muted, fontSize = 10.sp)
            Spacer(Modifier.weight(1f))
            Text(series.last().k, color = c.muted, fontSize = 10.sp)
        }
    }
}

/** Weekday × hour heatmap (Mon..Sun rows, 0..23 columns). */
@Composable
fun WeekHourGrid(cells: List<StatsGridCell>, modifier: Modifier = Modifier) {
    val c = Matte.colors
    if (cells.isEmpty()) return
    val max = cells.maxOf { it.secs }.coerceAtLeast(1.0)
    val days = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    Column(modifier) {
        days.forEachIndexed { d, label ->
            Row(Modifier.fillMaxWidth().padding(vertical = 1.dp)) {
                Text(label, color = c.muted, fontSize = 10.sp, modifier = Modifier.width(30.dp))
                Canvas(Modifier.weight(1f).height(14.dp)) {
                    val w = size.width / 24f
                    for (h in 0 until 24) {
                        val v = cells.firstOrNull { it.dow == d && it.hour == h }?.secs ?: 0.0
                        val a = if (v <= 0) 0.06f else (0.2f + 0.8f * (v / max).toFloat())
                        drawRoundRect(c.accent.copy(alpha = a), topLeft = Offset(h * w + 1, 0f), size = Size(w - 2, size.height), cornerRadius = CornerRadius(2f, 2f))
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 30.dp, top = 2.dp)) {
            listOf("0", "6", "12", "18", "23").forEachIndexed { i, t ->
                Text(t, color = c.muted, fontSize = 9.sp)
                if (i < 4) Spacer(Modifier.weight(1f))
            }
        }
    }
}

/** Horizontal share bar for leaderboards. */
@Composable
fun ShareBar(fraction: Float, modifier: Modifier = Modifier) {
    val c = Matte.colors
    Canvas(modifier.height(4.dp)) {
        drawRoundRect(c.surface3, size = size, cornerRadius = CornerRadius(2f, 2f))
        drawRoundRect(c.accent, size = Size(size.width * fraction.coerceIn(0f, 1f), size.height), cornerRadius = CornerRadius(2f, 2f))
    }
}
