package com.mennoxos.stash.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.outlined.Shuffle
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mennoxos.stash.StashApp
import com.mennoxos.stash.data.ListQuery
import com.mennoxos.stash.data.Performer
import com.mennoxos.stash.data.Scope
import com.mennoxos.stash.data.Sorts
import com.mennoxos.stash.data.StatsEntity
import com.mennoxos.stash.ui.components.ChipFlow
import com.mennoxos.stash.ui.components.ErrorBox
import com.mennoxos.stash.ui.components.Fmt
import com.mennoxos.stash.ui.components.KeyValue
import com.mennoxos.stash.ui.components.LoadingBox
import com.mennoxos.stash.ui.components.MatteChip
import com.mennoxos.stash.ui.components.MatteScaffold
import com.mennoxos.stash.ui.components.RatingStars
import com.mennoxos.stash.ui.components.StashImage
import com.mennoxos.stash.ui.components.StatTile
import com.mennoxos.stash.ui.nav.Nav
import com.mennoxos.stash.ui.theme.Matte
import kotlinx.coroutines.launch

@Composable
fun PerformerScreen(nav: Nav, id: String) {
    val c = Matte.colors
    val repo = StashApp.container.repo
    val scope = rememberCoroutineScope()
    var p by remember { mutableStateOf<Performer?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var stats by remember { mutableStateOf<StatsEntity?>(null) }
    var showFacts by remember { mutableStateOf(false) }
    LaunchedEffect(id) {
        runCatching { repo.performer(id) }.onSuccess { p = it; if (it == null) error = "Performer not found" }.onFailure { error = it.message }
        if (StashApp.container.stats.available == true) stats = runCatching { StashApp.container.stats.entity("performer", id) }.getOrNull()
    }
    val perf = p
    MatteScaffold(perf?.name ?: "", onBack = { nav.back() }, actions = {
        if (perf != null) {
            IconButton(onClick = {
                val v = !perf.favorite
                p = perf.copy(favorite = v); scope.launch { runCatching { repo.favoritePerformer(id, v) } }
            }) { Icon(if (perf.favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, "Favourite", tint = if (perf.favorite) c.like else c.text) }
        }
    }) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when {
                perf == null && error != null -> ErrorBox(error!!)
                perf == null -> LoadingBox()
                else -> DetailTabs(nav, Scope("performer", id, perf.name), listOf(DetailTab.Scenes, DetailTab.Galleries, DetailTab.Images, DetailTab.Groups, DetailTab.Markers)) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Column {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                                Box(Modifier.width(140.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(6.dp))) {
                                    StashImage(perf.image_path, Modifier.fillMaxSize())
                                }
                                Spacer(Modifier.width(14.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(perf.name, style = MaterialTheme.typography.headlineSmall, color = c.textStrong)
                                    perf.disambiguation?.takeIf { it.isNotBlank() }?.let { Text(it, color = c.muted) }
                                    val facts = listOfNotNull(
                                        Fmt.age(perf.birthdate, perf.death_date)?.let { "$it years" }, perf.country, perf.height_cm?.let { "$it cm" },
                                    )
                                    if (facts.isNotEmpty()) Text(facts.joinToString(" · "), color = c.muted, fontSize = 13.sp)
                                    RatingStars(perf.rating100, { r -> p = perf.copy(rating100 = r); scope.launch { runCatching { repo.ratePerformer(id, r) } } }, size = 18.dp)
                                    Text(listOf("${perf.scene_count} scenes", "${perf.image_count} images", "${perf.gallery_count} galleries", "O ${perf.o_counter ?: 0}").joinToString(" · "),
                                        color = c.muted, fontSize = 12.sp)
                                    Spacer(Modifier.height(8.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        FilledTonalButton(onClick = { nav.shorts(Scope("performer", id, perf.name)) }) {
                                            Icon(Icons.Outlined.Swipe, null, Modifier.padding(end = 6.dp)); Text("Shorts")
                                        }
                                        IconButton(onClick = {
                                            scope.launch {
                                                runCatching { repo.findScenes(ListQuery(scope = Scope("performer", id), sort = Sorts.randomKey()), 1, 1).items.firstOrNull() }
                                                    .getOrNull()?.let { nav.scene(it.id) }
                                            }
                                        }) { Icon(Icons.Outlined.Shuffle, "Random scene", tint = c.text) }
                                    }
                                }
                            }
                            if (perf.tags.isNotEmpty()) {
                                Spacer(Modifier.height(10.dp))
                                ChipFlow { perf.tags.forEach { t -> MatteChip(t.name, onClick = { nav.tag(t.id) }) } }
                            }
                            stats?.let { st ->
                                Spacer(Modifier.height(12.dp))
                                Text("Your stats", color = c.muted, style = MaterialTheme.typography.labelLarge)
                                Spacer(Modifier.height(6.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    StatTile(Fmt.longDuration(st.overview.secs), "Watched", Modifier.weight(1f))
                                    StatTile(st.overview.sessions.toString(), "Sessions", Modifier.weight(1f))
                                    StatTile(st.rank.rank?.let { "#$it" } ?: "–", "Rank of ${st.rank.of}", Modifier.weight(1f))
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(if (showFacts) "Hide details" else "Show details", color = c.accent, modifier = Modifier.clickable { showFacts = !showFacts }.padding(vertical = 6.dp))
                            if (showFacts) {
                                perf.details?.takeIf { it.isNotBlank() }?.let { Text(it, color = c.text, modifier = Modifier.padding(vertical = 6.dp)) }
                                if (perf.alias_list.isNotEmpty()) KeyValue("Aliases", perf.alias_list.joinToString(", "))
                                perf.gender?.let { KeyValue("Gender", it.lowercase().replace('_', ' ').replaceFirstChar { ch -> ch.uppercase() }) }
                                perf.birthdate?.let { KeyValue("Born", Fmt.date(it)) }
                                perf.death_date?.let { KeyValue("Died", Fmt.date(it)) }
                                perf.ethnicity?.let { KeyValue("Ethnicity", it) }
                                perf.height_cm?.let { KeyValue("Height", "$it cm (${Fmt.heightImperial(it)})") }
                                perf.weight?.let { KeyValue("Weight", "$it kg") }
                                perf.measurements?.takeIf { it.isNotBlank() }?.let { KeyValue("Measurements", it) }
                                perf.hair_color?.takeIf { it.isNotBlank() }?.let { KeyValue("Hair", it) }
                                perf.eye_color?.takeIf { it.isNotBlank() }?.let { KeyValue("Eyes", it) }
                                perf.tattoos?.takeIf { it.isNotBlank() }?.let { KeyValue("Tattoos", it) }
                                perf.piercings?.takeIf { it.isNotBlank() }?.let { KeyValue("Piercings", it) }
                                perf.career_length?.takeIf { it.isNotBlank() }?.let { KeyValue("Career", it) }
                                perf.urls.forEach { KeyValue("Link", it) }
                            }
                        }
                    }
                }
            }
        }
    }
}
