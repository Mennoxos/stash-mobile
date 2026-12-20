package com.mennoxos.stash.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mennoxos.stash.StashApp
import com.mennoxos.stash.data.Scene
import com.mennoxos.stash.ui.components.EmptyBox
import com.mennoxos.stash.ui.components.Fmt
import com.mennoxos.stash.ui.components.LoadingBox
import com.mennoxos.stash.ui.components.MatteScaffold
import com.mennoxos.stash.ui.components.SceneListRow
import com.mennoxos.stash.ui.components.appear
import com.mennoxos.stash.ui.nav.Nav
import com.mennoxos.stash.ui.theme.Matte

/** Remembers the scenes already fetched for the queue, so reordering doesn't flash. */
private object QueueCache {
    var server: String? = null
    val scenes = mutableMapOf<String, Scene>()
}

/** Loads the queued scenes (keeping the queue's order) and follows the queue as it changes. */
@Composable
fun rememberQueuedScenes(): List<Scene>? {
    val queue = StashApp.container.queue
    val ids by queue.ids.collectAsStateWithLifecycle()
    val server = StashApp.container.server.value?.url
    if (QueueCache.server != server) { QueueCache.scenes.clear(); QueueCache.server = server }
    var loaded by remember { mutableStateOf(ids.all { it in QueueCache.scenes }) }
    LaunchedEffect(ids) {
        val missing = ids.filter { it !in QueueCache.scenes }
        if (missing.isNotEmpty()) {
            runCatching { StashApp.container.repo.scenesByIds(missing) }.onSuccess { found ->
                found.forEach { QueueCache.scenes[it.id] = it }
                // Scenes deleted in Stash since they were queued drop out.
                missing.filter { id -> found.none { it.id == id } }.forEach { queue.remove(it) }
            }
        }
        loaded = true
    }
    return if (loaded) ids.mapNotNull { QueueCache.scenes[it] } else null
}

@Composable
fun QueueScreen(nav: Nav) {
    val c = Matte.colors
    val queue = StashApp.container.queue
    val scenes = rememberQueuedScenes()
    var quick by remember { mutableStateOf<Scene?>(null) }
    MatteScaffold("Up next", onBack = { nav.back() }, large = true, actions = {
        if (!scenes.isNullOrEmpty()) IconButton(onClick = { queue.clear() }) { Icon(Icons.Rounded.DeleteSweep, "Clear queue") }
    }) { pad ->
        when {
            scenes == null -> LoadingBox(Modifier.padding(pad).fillMaxSize())
            scenes.isEmpty() -> EmptyBox(
                "Nothing lined up yet.\nLong-press any scene and pick Queue, or tap Queue on a scene page.",
                Icons.Rounded.PlaylistPlay, Modifier.padding(pad).fillMaxSize(),
            )
            else -> LazyColumn(
                Modifier.padding(pad).fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 8.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item(key = "head") {
                    val total = scenes.sumOf { it.duration }
                    Column(Modifier.padding(end = 8.dp, bottom = 6.dp)) {
                        Text("${scenes.size} ${if (scenes.size == 1) "scene" else "scenes"} · ${Fmt.longDuration(total)}", color = c.muted, style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { nav.scene(scenes.first().id) },
                                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                            ) { Icon(Icons.Rounded.PlayArrow, null, Modifier.size(20.dp)); Spacer(Modifier.width(6.dp)); Text("Play all", fontWeight = FontWeight.Bold) }
                            FilledTonalButton(onClick = {
                                val shuffled = scenes.shuffled()
                                queue.clear(); shuffled.forEach { queue.add(it.id) }
                            }) { Icon(Icons.Rounded.Shuffle, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Shuffle") }
                        }
                    }
                }
                itemsIndexed(scenes, key = { _, s -> s.id }) { i, s ->
                    Row(Modifier.animateItem().appear(i), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(26.dp).clip(CircleShape).background(if (i == 0) c.accent else c.surface2), contentAlignment = Alignment.Center) {
                            Text("${i + 1}", color = if (i == 0) c.onAccent else c.muted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.width(10.dp))
                        Box(Modifier.weight(1f)) { SceneListRow(s, { nav.scene(s.id) }, onLongClick = { quick = s }, origin = "queue") }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            IconButton(onClick = { queue.move(s.id, -1) }, enabled = i > 0, modifier = Modifier.size(36.dp)) {
                                Icon(Icons.Rounded.KeyboardArrowUp, "Move up", tint = if (i > 0) c.text else c.border)
                            }
                            IconButton(onClick = { queue.remove(s.id) }, modifier = Modifier.size(36.dp)) {
                                Icon(Icons.Rounded.Close, "Remove from queue", tint = c.muted, modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { queue.move(s.id, 1) }, enabled = i < scenes.lastIndex, modifier = Modifier.size(36.dp)) {
                                Icon(Icons.Rounded.KeyboardArrowDown, "Move down", tint = if (i < scenes.lastIndex) c.text else c.border)
                            }
                        }
                    }
                }
            }
        }
    }
    quick?.let { q -> SceneQuickSheet(q, nav, onChanged = { quick = it }) { quick = null } }
}

/** A thin strip that says what plays next, shown on the scene page while the queue has something. */
@Composable
fun QueueStrip(current: String, nav: Nav, modifier: Modifier = Modifier) {
    val c = Matte.colors
    val scenes = rememberQueuedScenes() ?: return
    val next = scenes.firstOrNull { it.id != current }
    AnimatedVisibility(next != null, enter = fadeIn(), exit = fadeOut(), modifier = modifier) {
        val n = next ?: return@AnimatedVisibility
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.surface)
                .padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.PlaylistPlay, null, tint = c.accent, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("UP NEXT · ${scenes.count { it.id != current }} in queue", color = c.accent, fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                Text(n.displayTitle, color = c.textStrong, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
            }
            androidx.compose.material3.TextButton(onClick = { nav.queue() }) { Text("Queue") }
        }
    }
}
