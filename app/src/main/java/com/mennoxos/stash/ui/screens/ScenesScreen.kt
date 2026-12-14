package com.mennoxos.stash.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.saveable.rememberSaveable
import com.mennoxos.stash.ui.components.SceneCardSkeleton
import com.mennoxos.stash.ui.components.SceneListRow
import com.mennoxos.stash.ui.theme.Matte

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Swipe
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
    var asList by rememberSaveable { mutableStateOf(false) }
    val title = when {
        isTab -> "Scenes"
        scope.name.isNotEmpty() -> scope.name
        else -> "Scenes"
    }
    MatteScaffold(
        title = title,
        onBack = if (isTab) null else ({ nav.back() }),
        actions = {
            AnimatedContent(state.loadedPages > 0, label = "count") { on ->
                if (on) Text(Fmt.count(state.count), color = Matte.colors.muted, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(end = 4.dp))
            }
            IconButton(onClick = { asList = !asList }) {
                AnimatedContent(asList, transitionSpec = { (scaleIn() + fadeIn()) togetherWith (scaleOut() + fadeOut()) }, label = "layout") { l ->
                    Icon(if (l) Icons.Rounded.GridView else Icons.AutoMirrored.Rounded.ViewList, if (l) "Grid" else "List")
                }
            }
            IconButton(onClick = { nav.shorts(if (scope.kind == "progress") Scope() else scope) }) { Icon(Icons.Rounded.Bolt, "Play as shorts") }
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            ListToolbar(query, Sorts.scenes, vm::setQuery, total = state.count.takeIf { state.loadedPages > 0 }, onFilter = { filterOpen = true })
            SceneGrid(vm, nav, asList = asList, reselectRoute = if (isTab) "scenes_tab" else null)
        }
    }
    if (filterOpen) FilterSheet(FilterKind.Scenes, query, vm::setQuery) { filterOpen = false }
}

@Composable
fun SceneGrid(
    vm: PagedViewModel<Scene>,
    nav: Nav,
    header: (androidx.compose.foundation.lazy.grid.LazyGridScope.() -> Unit)? = null,
    asList: Boolean = false,
    reselectRoute: String? = null,
) {
    var quick by remember { mutableStateOf<Scene?>(null) }
    PagedGrid(
        vm, minCellWidth = 260.dp, emptyText = "No scenes match", header = header, key = { it.id },
        columns = if (asList) GridCells.Fixed(1) else null,
        skeleton = { SceneCardSkeleton() }, reselectRoute = reselectRoute,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
    ) { s ->
        if (asList) SceneListRow(s, onClick = { nav.scene(s.id) }, onLongClick = { quick = s })
        else SceneCard(s, onClick = { nav.scene(s.id) }, onLongClick = { quick = s })
    }
    quick?.let { s ->
        SceneQuickSheet(s, nav, onChanged = { updated -> vm.replace({ it.id == updated.id }) { updated } }, onDismiss = { quick = null })
    }
}
