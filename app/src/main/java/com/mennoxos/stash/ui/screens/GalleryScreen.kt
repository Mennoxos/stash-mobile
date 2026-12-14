package com.mennoxos.stash.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mennoxos.stash.StashApp
import com.mennoxos.stash.data.Gallery
import com.mennoxos.stash.data.ListQuery
import com.mennoxos.stash.data.Scope
import com.mennoxos.stash.ui.components.ChipFlow
import com.mennoxos.stash.ui.components.ErrorBox
import com.mennoxos.stash.ui.components.Fmt
import com.mennoxos.stash.ui.components.ImageTile
import com.mennoxos.stash.ui.components.LoadingBox
import com.mennoxos.stash.ui.components.MatteChip
import com.mennoxos.stash.ui.components.MatteScaffold
import com.mennoxos.stash.ui.components.PagedGrid
import com.mennoxos.stash.ui.components.RatingStars
import com.mennoxos.stash.ui.nav.Nav
import com.mennoxos.stash.ui.theme.Matte
import kotlinx.coroutines.launch

@Composable
fun GalleryScreen(nav: Nav, id: String) {
    val c = Matte.colors
    val repo = StashApp.container.repo
    val scope = rememberCoroutineScope()
    var g by remember { mutableStateOf<Gallery?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(id) { runCatching { repo.gallery(id) }.onSuccess { g = it; if (it == null) error = "Gallery not found" }.onFailure { error = it.message } }
    val vm = rememberImages("gallery:$id", ListQuery(scope = Scope("gallery", id), sort = "path", desc = false))
    val st by vm.state.collectAsStateWithLifecycle()
    val gal = g
    MatteScaffold(gal?.displayTitle ?: "", onBack = { nav.back() }) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when {
                gal == null && error != null -> ErrorBox(error!!)
                gal == null -> LoadingBox()
                else -> PagedGrid(vm, 110.dp, key = { it.id }, header = {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Column {
                            Text(listOfNotNull("${gal.image_count} images", gal.studio?.name, Fmt.date(gal.date).ifEmpty { null }).joinToString(" · "), color = c.muted, fontSize = 13.sp)
                            RatingStars(gal.rating100, { r -> g = gal.copy(rating100 = r); scope.launch { runCatching { repo.rateGallery(id, r) } } }, size = 20.dp)
                            if (gal.performers.isNotEmpty() || gal.tags.isNotEmpty()) {
                                ChipFlow {
                                    gal.performers.forEach { p -> MatteChip(p.name, onClick = { nav.performer(p.id) }) }
                                    gal.tags.forEach { t -> MatteChip("#" + t.name, onClick = { nav.tag(t.id) }) }
                                }
                            }
                            gal.details?.takeIf { it.isNotBlank() }?.let { Spacer(Modifier.height(6.dp)); Text(it, color = c.text, style = MaterialTheme.typography.bodySmall) }
                            Spacer(Modifier.height(6.dp))
                        }
                    }
                }) { img -> ImageTile(img, { openViewer(nav, st.items, img) }) }
            }
        }
    }
}
