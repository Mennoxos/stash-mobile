package com.mennoxos.stash.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mennoxos.stash.StashApp
import com.mennoxos.stash.data.ListQuery
import com.mennoxos.stash.ui.theme.Matte
import kotlinx.coroutines.delay

enum class FilterKind { Scenes, Performers, Studios, Tags, Galleries, Images, Groups, Markers }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilterSheet(kind: FilterKind, query: ListQuery, onApply: (ListQuery) -> Unit, onDismiss: () -> Unit) {
    val c = Matte.colors
    var q by remember { mutableStateOf(query) }
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = c.surface) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Filter", style = MaterialTheme.typography.titleLarge, color = c.textStrong, modifier = Modifier.weight(1f))
                TextButton(onClick = { q = ListQuery(q = query.q, sort = query.sort, desc = query.desc, scope = query.scope) }) { Text("Reset") }
            }
            if (kind != FilterKind.Tags && kind != FilterKind.Markers) {
                Label("Minimum rating")
                RatingStars(q.minRating * 20, { r -> q = q.copy(minRating = (r ?: 0) / 20) })
            }
            if (kind in setOf(FilterKind.Performers, FilterKind.Studios, FilterKind.Tags)) {
                Toggle("Favourites only", q.favoritesOnly) { q = q.copy(favoritesOnly = it) }
            }
            if (kind == FilterKind.Scenes) {
                Toggle("Favourite performers only", q.favoritesOnly) { q = q.copy(favoritesOnly = it) }
                Toggle("Not watched yet", q.unwatched) { q = q.copy(unwatched = it) }
                Toggle("In progress", q.inProgress) { q = q.copy(inProgress = it) }
                Label("Orientation")
                ChipFlow {
                    listOf("" to "Any", "LANDSCAPE" to "Landscape", "PORTRAIT" to "Portrait", "SQUARE" to "Square").forEach { (v, l) ->
                        MatteChip(l, selected = q.orientation == v, onClick = { q = q.copy(orientation = v) })
                    }
                }
                Label("Length")
                ChipFlow {
                    listOf(Triple(0, 0, "Any"), Triple(0, 1, "< 1 min"), Triple(0, 5, "< 5 min"), Triple(5, 20, "5–20 min"), Triple(20, 0, "> 20 min"), Triple(60, 0, "> 1 hour")).forEach { (min, max, l) ->
                        MatteChip(l, selected = q.minMinutes == min && q.maxMinutes == max, onClick = { q = q.copy(minMinutes = min, maxMinutes = max) })
                    }
                }
                Label("Resolution")
                ChipFlow {
                    listOf("" to "Any", "WEB_HD" to "720p+", "STANDARD_HD" to "1080p+", "QUAD_HD" to "4K").forEach { (v, l) ->
                        MatteChip(l, selected = q.resolution == v, onClick = { q = q.copy(resolution = v) })
                    }
                }
            }
            if (kind in setOf(FilterKind.Scenes, FilterKind.Galleries, FilterKind.Images)) {
                Label("Organized")
                ChipFlow {
                    listOf(null to "Any", true to "Organized", false to "Not organized").forEach { (v, l) ->
                        MatteChip(l, selected = q.organized == v, onClick = { q = q.copy(organized = v) })
                    }
                }
            }
            if (kind in setOf(FilterKind.Scenes, FilterKind.Performers, FilterKind.Galleries, FilterKind.Images, FilterKind.Markers) && q.scope.kind != "tag") {
                Label("Tags (all of)")
                EntityPicker(q.tagIds, { q = q.copy(tagIds = it) }) { s -> StashApp.container.repo.tagsByName(s).map { it.id to it.name } }
            }
            if (kind == FilterKind.Scenes && q.scope.kind != "performer") {
                Label("Performers (all of)")
                EntityPicker(q.performerIds, { q = q.copy(performerIds = it) }) { s -> StashApp.container.repo.performersByName(s).map { it.id to it.name } }
            }
            if (kind == FilterKind.Scenes && q.scope.kind != "studio") {
                Label("Studios (any of)")
                EntityPicker(q.studioIds, { q = q.copy(studioIds = it) }) { s -> StashApp.container.repo.studiosByName(s).map { it.id to it.name } }
            }
            Spacer(Modifier.height(16.dp))
            androidx.compose.material3.Button(onClick = { onApply(q); onDismiss() }, modifier = Modifier.fillMaxWidth().height(48.dp)) { Text("Show results") }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun Label(text: String) {
    Spacer(Modifier.height(14.dp))
    Text(text, color = Matte.colors.muted, style = MaterialTheme.typography.labelLarge)
    Spacer(Modifier.height(6.dp))
}

@Composable
fun Toggle(label: String, value: Boolean, sub: String? = null, onChange: (Boolean) -> Unit) {
    val c = Matte.colors
    Row(Modifier.fillMaxWidth().clickableNoRipple { onChange(!value) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, color = c.text)
            if (sub != null) Text(sub, color = c.muted, style = MaterialTheme.typography.bodySmall)
        }
        Switch(value, onChange, colors = SwitchDefaults.colors(checkedTrackColor = c.accent, checkedThumbColor = c.onAccent, uncheckedTrackColor = c.surface3, uncheckedBorderColor = c.border))
    }
}

/** Selected chips plus a search box that suggests matches; names are remembered for selected ids. */
@Composable
fun EntityPicker(selected: List<String>, onChange: (List<String>) -> Unit, search: suspend (String) -> List<Pair<String, String>>) {
    val c = Matte.colors
    val names = remember { mutableStateListOf<Pair<String, String>>() }
    var text by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    LaunchedEffect(text) {
        if (text.isBlank()) { results = emptyList(); return@LaunchedEffect }
        delay(250)
        results = runCatching { search(text) }.getOrDefault(emptyList()).filter { it.first !in selected }.take(12)
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (selected.isNotEmpty()) {
            ChipFlow {
                selected.forEach { id ->
                    val n = names.firstOrNull { it.first == id }?.second ?: "#$id"
                    MatteChip("$n  ✕", selected = true, onClick = { onChange(selected - id) })
                }
            }
        }
        OutlinedTextField(text, { text = it }, placeholder = { Text("Search…") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        if (results.isNotEmpty()) {
            ChipFlow {
                results.forEach { r ->
                    MatteChip(r.second, onClick = {
                        names.add(r); onChange(selected + r.first); text = ""
                    })
                }
            }
        }
    }
}
