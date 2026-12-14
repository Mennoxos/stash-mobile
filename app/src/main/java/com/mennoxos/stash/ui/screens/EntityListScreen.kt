package com.mennoxos.stash.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mennoxos.stash.StashApp
import com.mennoxos.stash.data.Gallery
import com.mennoxos.stash.data.Group
import com.mennoxos.stash.data.Image
import com.mennoxos.stash.data.ListQuery
import com.mennoxos.stash.data.Marker
import com.mennoxos.stash.data.Performer
import com.mennoxos.stash.data.Scope
import com.mennoxos.stash.data.Sorts
import com.mennoxos.stash.data.Studio
import com.mennoxos.stash.data.Tag
import com.mennoxos.stash.ui.components.FilterKind
import com.mennoxos.stash.ui.components.FilterSheet
import com.mennoxos.stash.ui.components.Fmt
import com.mennoxos.stash.ui.components.GalleryTile
import com.mennoxos.stash.ui.components.GroupTile
import com.mennoxos.stash.ui.components.ImageTile
import com.mennoxos.stash.ui.components.ListToolbar
import com.mennoxos.stash.ui.components.MarkerCard
import com.mennoxos.stash.ui.components.MatteScaffold
import com.mennoxos.stash.ui.components.PagedGrid
import com.mennoxos.stash.ui.components.PagedViewModel
import com.mennoxos.stash.ui.components.PerformerCard
import com.mennoxos.stash.ui.components.StudioTile
import com.mennoxos.stash.ui.components.TagTile
import com.mennoxos.stash.ui.components.rememberPaged
import com.mennoxos.stash.ui.nav.Nav

/** Holds the image list the viewer pages through (set right before opening it). */
object ViewerHolder {
    var images: List<Image> = emptyList()
    var more: (suspend () -> List<Image>)? = null
}

@Composable
fun rememberPerformers(key: String, q: ListQuery) =
    rememberPaged<Performer>(key, q, 40, { it.id }) { qq, p, n -> StashApp.container.repo.findPerformers(qq, p, n) }

@Composable
fun rememberGalleries(key: String, q: ListQuery) =
    rememberPaged<Gallery>(key, q, 40, { it.id }) { qq, p, n -> StashApp.container.repo.findGalleries(qq, p, n) }

@Composable
fun rememberImages(key: String, q: ListQuery) =
    rememberPaged<Image>(key, q, 60, { it.id }) { qq, p, n -> StashApp.container.repo.findImages(qq, p, n) }

@Composable
fun rememberMarkers(key: String, q: ListQuery) =
    rememberPaged<Marker>(key, q, 40, { it.id }) { qq, p, n -> StashApp.container.repo.findMarkers(qq, p, n) }

@Composable
fun rememberGroups(key: String, q: ListQuery) =
    rememberPaged<Group>(key, q, 40, { it.id }) { qq, p, n -> StashApp.container.repo.findGroups(qq, p, n) }

@Composable
fun EntityListScreen(nav: Nav, kind: String) {
    when (kind) {
        "performers" -> ListFrame(nav, "Performers", rememberPerformers("list:performers", ListQuery(sort = "name", desc = false)), Sorts.performers, FilterKind.Performers, 150) { p ->
            PerformerCard(p, { nav.performer(p.id) })
        }
        "studios" -> ListFrame(nav, "Studios", rememberPaged<Studio>("list:studios", ListQuery(sort = "scenes_count"), 40, { it.id }) { q, p, n -> StashApp.container.repo.findStudios(q, p, n) },
            Sorts.studios, FilterKind.Studios, 170) { s -> StudioTile(s, { nav.studio(s.id) }) }
        "tags" -> ListFrame(nav, "Tags", rememberPaged<Tag>("list:tags", ListQuery(sort = "scenes_count"), 60, { it.id }) { q, p, n -> StashApp.container.repo.findTags(q, p, n) },
            Sorts.tags, FilterKind.Tags, 150) { t -> TagTile(t, { nav.tag(t.id) }) }
        "groups" -> ListFrame(nav, "Groups", rememberGroups("list:groups", ListQuery(sort = "name", desc = false)), Sorts.groups, FilterKind.Groups, 140) { g ->
            GroupTile(g, { nav.group(g.id) })
        }
        "galleries" -> ListFrame(nav, "Galleries", rememberGalleries("list:galleries", ListQuery(sort = "created_at")), Sorts.galleries, FilterKind.Galleries, 150) { g ->
            GalleryTile(g, { nav.gallery(g.id) })
        }
        "images" -> {
            val vm = rememberImages("list:images", ListQuery(sort = "created_at"))
            val st by vm.state.collectAsStateWithLifecycle()
            ListFrame(nav, "Images", vm, Sorts.images, FilterKind.Images, 110) { img ->
                ImageTile(img, {
                    ViewerHolder.images = st.items; ViewerHolder.more = null
                    nav.images(st.items.indexOf(img).coerceAtLeast(0))
                })
            }
        }
        "markers" -> ListFrame(nav, "Markers", rememberMarkers("list:markers", ListQuery(sort = "created_at")), Sorts.markers, FilterKind.Markers, 200) { m ->
            MarkerCard(m, { m.scene?.let { s -> nav.scene(s.id, m.seconds) } })
        }
    }
}

@Composable
fun <T> ListFrame(
    nav: Nav,
    title: String,
    vm: PagedViewModel<T>,
    sorts: List<com.mennoxos.stash.data.SortOption>,
    filterKind: FilterKind,
    minCell: Int,
    item: @Composable (T) -> Unit,
) {
    val query by vm.query.collectAsStateWithLifecycle()
    val state by vm.state.collectAsStateWithLifecycle()
    var filter by remember { mutableStateOf(false) }
    MatteScaffold(if (state.loadedPages > 0) "$title · ${Fmt.count(state.count)}" else title, onBack = { nav.back() }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            ListToolbar(query, sorts, vm::setQuery, total = state.count.takeIf { state.loadedPages > 0 }, onFilter = { filter = true })
            PagedGrid(vm, minCellWidth = minCell.dp, item = item)
        }
    }
    if (filter) FilterSheet(filterKind, query, vm::setQuery) { filter = false }
}
