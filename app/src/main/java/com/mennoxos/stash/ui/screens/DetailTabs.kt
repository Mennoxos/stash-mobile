package com.mennoxos.stash.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mennoxos.stash.data.Image
import com.mennoxos.stash.data.ListQuery
import com.mennoxos.stash.data.Scope
import com.mennoxos.stash.ui.components.GalleryTile
import com.mennoxos.stash.ui.components.GroupTile
import com.mennoxos.stash.ui.components.ImageTile
import com.mennoxos.stash.ui.components.MarkerCard
import com.mennoxos.stash.ui.components.PagedGrid
import com.mennoxos.stash.ui.components.PerformerCard
import com.mennoxos.stash.ui.components.SceneCard
import com.mennoxos.stash.ui.nav.Nav
import com.mennoxos.stash.ui.theme.Matte

enum class DetailTab(val label: String) { Scenes("Scenes"), Performers("Performers"), Galleries("Galleries"), Images("Images"), Groups("Groups"), Markers("Markers") }

/**
 * Detail page body: a header (picture, facts, actions) and tabs that list what belongs to the scope,
 * all in one scrolling grid so the header scrolls away.
 */
@Composable
fun DetailTabs(nav: Nav, scope: Scope, tabs: List<DetailTab>, header: LazyGridScope.() -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val c = Matte.colors
    val tabRow: LazyGridScope.() -> Unit = {
        header()
        if (tabs.size > 1) item(span = { GridItemSpan(maxLineSpan) }) {
            ScrollableTabRow(
                selectedTabIndex = tab, containerColor = c.bg, contentColor = c.textStrong, edgePadding = 0.dp,
                indicator = { pos -> TabRowDefaults.SecondaryIndicator(Modifier.tabIndicatorOffset(pos[tab]), color = c.accent) },
                divider = {},
            ) {
                tabs.forEachIndexed { i, t -> Tab(i == tab, { tab = i }, text = { Text(t.label, color = if (i == tab) c.textStrong else c.muted) }) }
            }
        }
    }
    val key = "${scope.kind}:${scope.id}"
    Column(Modifier.fillMaxSize()) {
        when (tabs[tab.coerceIn(tabs.indices)]) {
            DetailTab.Scenes -> {
                val vm = rememberScenes("d-scenes:$key", ListQuery(scope = scope, sort = "date"))
                var quick by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<com.mennoxos.stash.data.Scene?>(null) }
                PagedGrid(vm, 260.dp, header = tabRow, key = { it.id }) { s -> SceneCard(s, { nav.scene(s.id) }, onLongClick = { quick = s }) }
                quick?.let { s -> SceneQuickSheet(s, nav, { u -> vm.replace({ it.id == u.id }) { u } }) { quick = null } }
            }
            DetailTab.Performers -> {
                val vm = rememberPerformers("d-perf:$key", ListQuery(scope = scope, sort = "scenes_count"))
                PagedGrid(vm, 140.dp, header = tabRow, key = { it.id }) { p -> PerformerCard(p, { nav.performer(p.id) }) }
            }
            DetailTab.Galleries -> {
                val vm = rememberGalleries("d-gal:$key", ListQuery(scope = scope, sort = "date"))
                PagedGrid(vm, 150.dp, header = tabRow, key = { it.id }) { g -> GalleryTile(g, { nav.gallery(g.id) }) }
            }
            DetailTab.Images -> {
                val vm = rememberImages("d-img:$key", ListQuery(scope = scope, sort = "created_at"))
                val st by vm.state.collectAsStateWithLifecycle()
                PagedGrid(vm, 110.dp, header = tabRow, key = { it.id }) { img ->
                    ImageTile(img, { openViewer(nav, st.items, img) })
                }
            }
            DetailTab.Groups -> {
                val vm = rememberGroups("d-grp:$key", ListQuery(scope = scope, sort = "name", desc = false))
                PagedGrid(vm, 140.dp, header = tabRow, key = { it.id }) { g -> GroupTile(g, { nav.group(g.id) }) }
            }
            DetailTab.Markers -> {
                val vm = rememberMarkers("d-mk:$key", ListQuery(scope = scope, sort = "created_at"))
                PagedGrid(vm, 200.dp, header = tabRow, key = { it.id }) { m -> MarkerCard(m, { m.scene?.let { s -> nav.scene(s.id, m.seconds) } }) }
            }
        }
    }
}

fun openViewer(nav: Nav, list: List<Image>, img: Image) {
    ViewerHolder.images = list
    ViewerHolder.more = null
    nav.images(list.indexOf(img).coerceAtLeast(0))
}
