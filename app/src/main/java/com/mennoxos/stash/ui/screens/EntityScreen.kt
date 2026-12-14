package com.mennoxos.stash.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.outlined.Swipe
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mennoxos.stash.StashApp
import com.mennoxos.stash.data.Scope
import com.mennoxos.stash.data.StatsEntity
import com.mennoxos.stash.data.TagRef
import com.mennoxos.stash.ui.components.ChipFlow
import com.mennoxos.stash.ui.components.ErrorBox
import com.mennoxos.stash.ui.components.Fmt
import com.mennoxos.stash.ui.components.LoadingBox
import com.mennoxos.stash.ui.components.MatteChip
import com.mennoxos.stash.ui.components.MatteScaffold
import com.mennoxos.stash.ui.components.StashImage
import com.mennoxos.stash.ui.components.StatTile
import com.mennoxos.stash.ui.nav.Nav
import com.mennoxos.stash.ui.theme.Matte
import kotlinx.coroutines.launch

private data class EntityHeader(
    val name: String,
    val image: String?,
    val details: String?,
    val counts: String,
    val favorite: Boolean?,
    val parents: List<TagRef> = emptyList(),
    val children: List<TagRef> = emptyList(),
    val parentLabel: String = "Parent",
    val tags: List<TagRef> = emptyList(),
)

/** Studio, tag or group page. */
@Composable
fun EntityScreen(nav: Nav, kind: String, id: String) {
    val c = Matte.colors
    val repo = StashApp.container.repo
    val scope = rememberCoroutineScope()
    var h by remember { mutableStateOf<EntityHeader?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var stats by remember { mutableStateOf<StatsEntity?>(null) }
    LaunchedEffect(kind, id) {
        try {
            h = when (kind) {
                "studio" -> repo.studio(id)?.let {
                    EntityHeader(it.name, it.image_path, it.details, "${it.scene_count} scenes · ${it.performer_count} performers · ${it.gallery_count} galleries", it.favorite,
                        parents = listOfNotNull(it.parent_studio?.let { p -> TagRef(p.id, p.name) }), children = it.child_studios.map { s -> TagRef(s.id, s.name) },
                        parentLabel = "Network", tags = it.tags)
                }
                "tag" -> repo.tag(id)?.let {
                    EntityHeader(it.name, it.image_path, it.description, "${it.scene_count} scenes · ${it.performer_count} performers · ${it.scene_marker_count} markers · ${it.image_count} images",
                        it.favorite, parents = it.parents, children = it.children)
                }
                else -> repo.group(id)?.let {
                    EntityHeader(it.name, it.front_image_path, it.synopsis,
                        listOfNotNull("${it.scene_count} scenes", it.duration?.let { d -> Fmt.duration(d.toDouble()) }, it.director, Fmt.date(it.date).ifEmpty { null }).joinToString(" · "),
                        null, tags = it.tags)
                }
            } ?: run { error = "Not found"; null }
        } catch (e: Exception) { error = e.message }
        if (StashApp.container.stats.available == true) stats = runCatching { StashApp.container.stats.entity(kind, id) }.getOrNull()
    }
    val head = h
    MatteScaffold(head?.name ?: "", onBack = { nav.back() }, actions = {
        val fav = head?.favorite
        if (fav != null) IconButton(onClick = {
            h = head.copy(favorite = !fav)
            scope.launch { runCatching { if (kind == "studio") repo.favoriteStudio(id, !fav) else repo.favoriteTag(id, !fav) } }
        }) { Icon(if (fav) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, "Favourite", tint = if (fav) c.like else c.text) }
    }) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when {
                head == null && error != null -> ErrorBox(error!!)
                head == null -> LoadingBox()
                else -> {
                    val sc = Scope(kind, id, head.name)
                    val tabs = when (kind) {
                        "studio" -> listOf(DetailTab.Scenes, DetailTab.Performers, DetailTab.Galleries, DetailTab.Images, DetailTab.Groups)
                        "tag" -> listOf(DetailTab.Scenes, DetailTab.Performers, DetailTab.Markers, DetailTab.Images, DetailTab.Galleries, DetailTab.Groups)
                        else -> listOf(DetailTab.Scenes)
                    }
                    DetailTabs(nav, sc, tabs) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (head.image != null) {
                                        Box(Modifier.size(if (kind == "group") 110.dp else 96.dp).clip(RoundedCornerShape(6.dp))) {
                                            StashImage(head.image, Modifier.fillMaxSize(), contentScale = if (kind == "studio") ContentScale.Fit else ContentScale.Crop)
                                        }
                                        Spacer(Modifier.width(14.dp))
                                    }
                                    Column(Modifier.weight(1f)) {
                                        Text(head.name, style = MaterialTheme.typography.headlineSmall, color = c.textStrong)
                                        Text(head.counts, color = c.muted, fontSize = 12.sp)
                                        Spacer(Modifier.height(6.dp))
                                        FilledTonalButton(onClick = { nav.shorts(sc) }) { Icon(Icons.Outlined.Swipe, null, Modifier.padding(end = 6.dp)); Text("Shorts") }
                                    }
                                }
                                head.details?.takeIf { it.isNotBlank() }?.let {
                                    Spacer(Modifier.height(8.dp)); Text(it, color = c.text, maxLines = 6, overflow = TextOverflow.Ellipsis)
                                }
                                val go: (String) -> Unit = { tid -> if (kind == "studio") nav.studio(tid) else nav.tag(tid) }
                                if (head.parents.isNotEmpty()) {
                                    Spacer(Modifier.height(10.dp)); Text(head.parentLabel, color = c.muted, fontSize = 12.sp); Spacer(Modifier.height(4.dp))
                                    ChipFlow { head.parents.forEach { t -> MatteChip(t.name, onClick = { go(t.id) }) } }
                                }
                                if (head.children.isNotEmpty()) {
                                    Spacer(Modifier.height(10.dp)); Text(if (kind == "studio") "Sub-studios" else "Sub-tags", color = c.muted, fontSize = 12.sp); Spacer(Modifier.height(4.dp))
                                    ChipFlow { head.children.forEach { t -> MatteChip(t.name, onClick = { go(t.id) }) } }
                                }
                                if (head.tags.isNotEmpty()) {
                                    Spacer(Modifier.height(10.dp))
                                    ChipFlow { head.tags.forEach { t -> MatteChip(t.name, onClick = { nav.tag(t.id) }) } }
                                }
                                stats?.let { st ->
                                    Spacer(Modifier.height(12.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        StatTile(Fmt.longDuration(st.overview.secs), "You watched", Modifier.weight(1f))
                                        StatTile(st.overview.sessions.toString(), "Sessions", Modifier.weight(1f))
                                        StatTile(st.rank.rank?.let { "#$it" } ?: "–", "Rank of ${st.rank.of}", Modifier.weight(1f))
                                    }
                                }
                                Spacer(Modifier.height(4.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
