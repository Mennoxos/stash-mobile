package com.mennoxos.stash.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import com.mennoxos.stash.ui.components.DetailFrame
import com.mennoxos.stash.ui.components.DetailHero
import com.mennoxos.stash.ui.components.SharedKeys
import com.mennoxos.stash.ui.components.sharedMedia
import com.mennoxos.stash.ui.components.shimmer
import com.mennoxos.stash.ui.theme.Motion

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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mennoxos.stash.StashApp
import com.mennoxos.stash.data.ListQuery
import com.mennoxos.stash.data.Performer
import com.mennoxos.stash.data.Scope
import com.mennoxos.stash.data.Sorts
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
import com.mennoxos.stash.ratings.RKind
import com.mennoxos.stash.ratings.RatingsPanel
import kotlinx.coroutines.launch

@Composable
fun PerformerScreen(nav: Nav, id: String) {
    val c = Matte.colors
    val repo = StashApp.container.repo
    val scope = rememberCoroutineScope()
    // Start from the card's copy so the photo is there while the page flies in; the full one replaces it.
    var p by remember { mutableStateOf(SharedKeys.peek<Performer>("performer", id)) }
    var error by remember { mutableStateOf<String?>(null) }
    var showFacts by remember { mutableStateOf(false) }
    val sharedKey = remember(id) { SharedKeys.take("performer", id) }
    val grid = rememberLazyGridState()
    LaunchedEffect(id) {
        runCatching { repo.performer(id) }.onSuccess { p = it; if (it == null) error = "Performer not found" }.onFailure { error = it.message }
    }
    val perf = p
    DetailFrame(perf?.name ?: "", grid, onBack = { nav.back() }, actions = {
        if (perf != null) {
            val pop = remember { Animatable(1f) }
            IconButton(onClick = {
                val v = !perf.favorite
                p = perf.copy(favorite = v); scope.launch { runCatching { repo.favoritePerformer(id, v) } }
                scope.launch { pop.snapTo(0.6f); pop.animateTo(1f, Motion.bouncy()) }
            }) {
                Icon(if (perf.favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, "Favourite", tint = if (perf.favorite) c.like else Color.White,
                    modifier = Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value })
            }
        }
    }) {
        when {
            perf == null && error != null -> ErrorBox(error!!)
            perf == null -> Box(Modifier.fillMaxWidth().height(520.dp).sharedMedia(sharedKey).shimmer())
            else -> DetailTabs(nav, Scope("performer", id, perf.name), listOf(DetailTab.Scenes, DetailTab.Galleries, DetailTab.Images, DetailTab.Groups, DetailTab.Markers), grid) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    DetailHero(
                        perf.image_path, perf.name,
                        listOfNotNull(perf.disambiguation?.takeIf { it.isNotBlank() }, Fmt.age(perf.birthdate, perf.death_date)?.let { "$it years" }, perf.country).joinToString(" · "),
                        height = 520.dp, sharedKey = sharedKey,
                    )
                }
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column(Modifier.padding(bottom = 4.dp)) {
                        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                            Count(perf.scene_count, "scenes"); Count(perf.image_count, "images"); Count(perf.gallery_count, "galleries"); Count(perf.o_counter ?: 0, "O")
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(onClick = { nav.shorts(Scope("performer", id, perf.name)) }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(vertical = 12.dp)) {
                                Icon(Icons.Rounded.Bolt, null, Modifier.size(20.dp)); Spacer(Modifier.width(6.dp)); Text("Shorts", fontWeight = FontWeight.Bold)
                            }
                            FilledTonalButton(onClick = {
                                scope.launch {
                                    runCatching { repo.findScenes(ListQuery(scope = Scope("performer", id), sort = Sorts.randomKey()), 1, 1).items.firstOrNull() }
                                        .getOrNull()?.let { nav.scene(it.id) }
                                }
                            }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(vertical = 12.dp)) {
                                Icon(Icons.Rounded.Shuffle, null, Modifier.size(20.dp)); Spacer(Modifier.width(6.dp)); Text("Random")
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        RatingsPanel(
                            RKind.Performer, id, perf.rating100,
                            onNativeShown = { r -> p = p?.copy(rating100 = r) },
                            onRateNative = { r -> p = p?.copy(rating100 = r); scope.launch { runCatching { repo.ratePerformer(id, r) } } },
                            onPlayVs = { nav.vs("performer", id) },
                        )
                        if (perf.tags.isNotEmpty()) {
                            Spacer(Modifier.height(10.dp))
                            ChipFlow { perf.tags.forEach { t -> MatteChip(t.name, onClick = { nav.tag(t.id) }) } }
                        }
                        Column(Modifier.padding(top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.surface).animateContentSize()) {
                            Row(Modifier.fillMaxWidth().clickable { showFacts = !showFacts }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("About", color = c.text, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                val rot by animateFloatAsState(if (showFacts) 180f else 0f, label = "chev")
                                Icon(Icons.Rounded.ExpandMore, null, tint = c.muted, modifier = Modifier.graphicsLayer { rotationZ = rot })
                            }
                            if (showFacts) Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) {
                                perf.details?.takeIf { it.isNotBlank() }?.let { Text(it, color = c.text, modifier = Modifier.padding(bottom = 6.dp)) }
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

@Composable
private fun Count(n: Int, label: String) {
    val c = Matte.colors
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(Fmt.count(n), color = c.textStrong, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text(label, color = c.muted, style = MaterialTheme.typography.labelMedium)
    }
}
