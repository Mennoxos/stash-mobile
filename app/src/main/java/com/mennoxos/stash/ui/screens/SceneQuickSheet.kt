package com.mennoxos.stash.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.PlaylistAddCheck
import androidx.compose.material.icons.outlined.QueuePlayNext
import androidx.compose.material.icons.outlined.HistoryToggleOff
import androidx.compose.material.icons.outlined.Bolt
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.mennoxos.stash.StashApp
import com.mennoxos.stash.data.Scene
import com.mennoxos.stash.ui.components.ChipFlow
import com.mennoxos.stash.ui.components.MatteChip
import com.mennoxos.stash.ui.components.RatingStars
import com.mennoxos.stash.ui.components.SceneThumb
import com.mennoxos.stash.ui.components.clickableNoRipple
import com.mennoxos.stash.ui.nav.Nav
import com.mennoxos.stash.ui.theme.Matte
import kotlinx.coroutines.launch

/** Long-press on a scene card: rate, O, organized, play from start, queue, clear progress, jump to people. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SceneQuickSheet(scene: Scene, nav: Nav, onChanged: (Scene) -> Unit, onDismiss: () -> Unit) {
    val c = Matte.colors
    val repo = StashApp.container.repo
    val scope = rememberCoroutineScope()
    var s by remember { mutableStateOf(scene) }
    fun change(n: Scene) { s = n; onChanged(n) }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = c.surface) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).navigationBarsPadding()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.width(140.dp).clip(RoundedCornerShape(6.dp))) { SceneThumb(s) }
                Spacer(Modifier.width(12.dp))
                Text(s.displayTitle, color = c.textStrong, style = MaterialTheme.typography.titleSmall, maxLines = 3)
            }
            Spacer(Modifier.height(12.dp))
            RatingStars(s.rating100, { r ->
                change(s.copy(rating100 = r)); scope.launch { runCatching { repo.rateScene(s.id, r) } }
            })
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Action(Icons.Outlined.PlayArrow, "Play", Modifier.weight(1f)) { onDismiss(); nav.scene(s.id) }
                Action(Icons.Outlined.RestartAlt, "From start", Modifier.weight(1f)) { onDismiss(); nav.scene(s.id, 0.0) }
                Action(Icons.Outlined.FavoriteBorder, "O  ${s.o_counter ?: 0}", Modifier.weight(1f)) {
                    scope.launch { runCatching { repo.addO(s.id) }.onSuccess { change(s.copy(o_counter = it)) } }
                }
                Action(Icons.Outlined.CheckCircle, if (s.organized) "Organized" else "Organize", Modifier.weight(1f), on = s.organized) {
                    val v = !s.organized
                    change(s.copy(organized = v)); scope.launch { runCatching { repo.setOrganized(s.id, v) } }
                }
            }
            val queueIds by StashApp.container.queue.ids.collectAsStateWithLifecycle()
            val queued = s.id in queueIds
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Action(if (queued) Icons.Outlined.PlaylistAddCheck else Icons.Outlined.PlaylistAdd, if (queued) "Queued" else "Queue", Modifier.weight(1f), on = queued) {
                    StashApp.container.queue.toggle(s.id)
                }
                Action(Icons.Outlined.QueuePlayNext, "Play next", Modifier.weight(1f)) {
                    StashApp.container.queue.playNext(s.id); onDismiss()
                }
                val resume = (s.resume_time ?: 0.0) > 0
                Action(Icons.Outlined.HistoryToggleOff, if (resume) "Clear progress" else "No progress", Modifier.weight(1f)) {
                    if (resume) { change(s.copy(resume_time = 0.0)); scope.launch { runCatching { repo.clearResume(s.id) } } }
                }
                Action(Icons.Outlined.Bolt, "Shorts", Modifier.weight(1f)) {
                    onDismiss()
                    val p = s.performers.firstOrNull()
                    nav.shorts(if (p != null) com.mennoxos.stash.data.Scope("performer", p.id, p.name) else com.mennoxos.stash.data.Scope())
                }
            }
            if (s.performers.isNotEmpty() || s.studio != null) {
                Spacer(Modifier.height(12.dp))
                ChipFlow {
                    s.studio?.let { st -> MatteChip(st.name, onClick = { onDismiss(); nav.studio(st.id) }) }
                    s.performers.forEach { p -> MatteChip(p.name, onClick = { onDismiss(); nav.performer(p.id) }) }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun Action(icon: ImageVector, label: String, modifier: Modifier, on: Boolean = false, onClick: () -> Unit) {
    val c = Matte.colors
    Column(
        modifier.clip(RoundedCornerShape(8.dp)).clickableNoRipple(onClick)
            .then(Modifier.padding(vertical = 10.dp)),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = if (on) c.good else c.text)
        Spacer(Modifier.height(4.dp))
        Text(label, color = c.muted, style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}
