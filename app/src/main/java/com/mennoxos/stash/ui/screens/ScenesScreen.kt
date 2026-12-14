package com.mennoxos.stash.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Swipe
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mennoxos.stash.StashApp
import com.mennoxos.stash.data.ListQuery
import com.mennoxos.stash.data.Scene
import com.mennoxos.stash.data.Scope
import com.mennoxos.stash.data.Sorts
import com.mennoxos.stash.ui.components.FilterKind
import com.mennoxos.stash.ui.components.FilterSheet
import com.mennoxos.stash.ui.components.Fmt
import com.mennoxos.stash.ui.components.ListToolbar
import com.mennoxos.stash.ui.components.MatteScaffold
import com.mennoxos.stash.ui.components.PagedGrid
import com.mennoxos.stash.ui.components.PagedViewModel
import com.mennoxos.stash.ui.components.SceneCard
import com.mennoxos.stash.ui.components.rememberPaged
import com.mennoxos.stash.ui.nav.Nav
import com.mennoxos.stash.ui.theme.Matte

/** Initial query for a scope; "progress" is the Continue watching list. */
fun initialSceneQuery(scope: Scope): ListQuery = when (scope.kind) {
    "progress" -> ListQuery(sort = "last_played_at", inProgress = true)
    else -> ListQuery(scope = scope, sort = "date")
}

@Composable
fun rememberScenes(key: String, initial: ListQuery): PagedViewModel<Scene> =
    rememberPaged(key, initial, perPage = 40, idOf = { it.id }) { q, page, per -> StashApp.container.repo.findScenes(q, page, per) }

@Composable
fun ScenesScreen(nav: Nav, scope: Scope, isTab: Boolean) {
    val vm = rememberScenes("scenes:${scope.kind}:${scope.id}", initialSceneQuery(scope))
    val query by vm.query.collectAsStateWithLifecycle()
    val state by vm.state.collectAsStateWithLifecycle()
    var filterOpen by remember { mutableStateOf(false) }
    val title = when {
        isTab -> "Scenes"
        scope.name.isNotEmpty() -> scope.name
        else -> "Scenes"
    }
    MatteScaffold(
        title = if (state.loadedPages > 0) "$title · ${Fmt.count(state.count)}" else title,
        onBack = if (isTab) null else ({ nav.back() }),
        actions = {
            IconButton(onClick = { nav.shorts(if (scope.kind == "progress") Scope() else scope) }) { Icon(Icons.Outlined.Swipe, "Play as shorts") }
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            ListToolbar(query, Sorts.scenes, vm::setQuery, total = state.count.takeIf { state.loadedPages > 0 }, onFilter = { filterOpen = true })
            SceneGrid(vm, nav)
        }
    }
    if (filterOpen) FilterSheet(FilterKind.Scenes, query, vm::setQuery) { filterOpen = false }
}

@Composable
fun SceneGrid(vm: PagedViewModel<Scene>, nav: Nav, header: (androidx.compose.foundation.lazy.grid.LazyGridScope.() -> Unit)? = null) {
    var quick by remember { mutableStateOf<Scene?>(null) }
    PagedGrid(vm, minCellWidth = 260.dp, emptyText = "No scenes match", header = header, key = { it.id }) { s ->
        SceneCard(s, onClick = { nav.scene(s.id) }, onLongClick = { quick = s })
    }
    quick?.let { s ->
        SceneQuickSheet(s, nav, onChanged = { updated -> vm.replace({ it.id == updated.id }) { updated } }, onDismiss = { quick = null })
    }
}
