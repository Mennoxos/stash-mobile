package com.mennoxos.stash.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import com.mennoxos.stash.ui.nav.ScrollToTopOnReselect
import kotlinx.coroutines.launch

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mennoxos.stash.data.ListQuery
import com.mennoxos.stash.data.Page
import com.mennoxos.stash.ui.theme.Matte
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch

data class PagedState<T>(
    val items: List<T> = emptyList(),
    val count: Int = 0,
    val loading: Boolean = false,
    val refreshing: Boolean = false,
    val error: String? = null,
    val loadedPages: Int = 0,
) {
    val endReached get() = loadedPages > 0 && items.size >= count
}

/** Infinite list over any Stash find query; the query (search, sort, filters) lives here too. */
class PagedViewModel<T>(
    initial: ListQuery,
    private val perPage: Int,
    private val loader: suspend (ListQuery, Int, Int) -> Page<T>,
    private val idOf: (T) -> Any,
) : ViewModel() {
    private val _query = MutableStateFlow(initial)
    val query: StateFlow<ListQuery> = _query
    private val _state = MutableStateFlow(PagedState<T>())
    val state: StateFlow<PagedState<T>> = _state
    private var job: Job? = null

    init { reload() }

    fun setQuery(q: ListQuery) {
        if (q == _query.value) return
        _query.value = q
        reload()
    }

    fun update(f: (ListQuery) -> ListQuery) = setQuery(f(_query.value))

    fun reload(refreshing: Boolean = false) {
        job?.cancel()
        _state.value = _state.value.copy(loading = true, refreshing = refreshing, error = null)
        job = viewModelScope.launch {
            try {
                val p = loader(_query.value, 1, perPage)
                _state.value = PagedState(p.items, p.count, loading = false, loadedPages = 1)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = _state.value.copy(loading = false, refreshing = false, error = e.message ?: "Failed to load")
            }
        }
    }

    fun loadMore() {
        val s = _state.value
        if (s.loading || s.endReached || s.loadedPages == 0) return
        _state.value = s.copy(loading = true, error = null)
        job = viewModelScope.launch {
            try {
                val p = loader(_query.value, s.loadedPages + 1, perPage)
                val seen = s.items.map { idOf(it) }.toHashSet()
                val fresh = p.items.filter { idOf(it) !in seen }
                _state.value = s.copy(items = s.items + fresh, count = if (fresh.isEmpty()) s.items.size else p.count, loading = false, loadedPages = s.loadedPages + 1)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = s.copy(loading = false, error = e.message)
            }
        }
    }

    /** Replace one item in place (after rating it, for example). */
    fun replace(match: (T) -> Boolean, with: (T) -> T) {
        _state.value = _state.value.copy(items = _state.value.items.map { if (match(it)) with(it) else it })
    }
}

@Composable
fun <T> rememberPaged(
    key: String,
    initial: ListQuery,
    perPage: Int = 40,
    idOf: (T) -> Any = { it as Any },
    loader: suspend (ListQuery, Int, Int) -> Page<T>,
): PagedViewModel<T> = viewModel(key = key) { PagedViewModel(initial, perPage, loader, idOf) }

/** Columns that follow screen width and the user's grid setting. */
@Composable
fun gridColumns(minWidth: Dp): GridCells {
    val forced = Matte.look.gridColumns
    return if (forced > 0) GridCells.Fixed(forced) else GridCells.Adaptive(minWidth)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> PagedGrid(
    vm: PagedViewModel<T>,
    minCellWidth: Dp,
    modifier: Modifier = Modifier,
    gridState: LazyGridState = rememberLazyGridState(),
    contentPadding: PaddingValues = PaddingValues(12.dp),
    emptyText: String = "Nothing here",
    header: (LazyGridScope.() -> Unit)? = null,
    key: ((T) -> Any)? = null,
    columns: GridCells? = null,
    skeleton: (@Composable () -> Unit)? = null,
    reselectRoute: String? = null,
    item: @Composable (T) -> Unit,
) {
    val state by vm.state.collectAsState()
    val gap = Matte.look.gap
    val shouldLoad by remember {
        derivedStateOf {
            val info = gridState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount > 0 && last >= info.totalItemsCount - 8
        }
    }
    LaunchedEffect(gridState) {
        snapshotFlow { shouldLoad }.distinctUntilChanged().filter { it }.collect { vm.loadMore() }
    }
    LaunchedEffect(state.items.size, shouldLoad) { if (shouldLoad) vm.loadMore() }

    val scope = rememberCoroutineScope()
    if (reselectRoute != null) ScrollToTopOnReselect(reselectRoute) { gridState.animateScrollToItem(0) }
    val showTop by remember { derivedStateOf { gridState.firstVisibleItemIndex > 8 } }
    PullToRefreshBox(isRefreshing = state.refreshing, onRefresh = { vm.reload(refreshing = true) }, modifier = modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = columns ?: gridColumns(minCellWidth),
            state = gridState,
            contentPadding = contentPadding,
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalArrangement = Arrangement.spacedBy(gap),
            modifier = Modifier.fillMaxSize(),
        ) {
            header?.invoke(this)
            when {
                state.items.isEmpty() && state.loading && !state.refreshing ->
                    if (skeleton != null) items(8) { skeleton() }
                    else item(span = { GridItemSpan(maxLineSpan) }) { LoadingBox(Modifier.fillMaxWidth().padding(48.dp)) }
                state.items.isEmpty() && state.error != null ->
                    item(span = { GridItemSpan(maxLineSpan) }) { ErrorBox(state.error!!, { vm.reload() }, Modifier.fillMaxWidth().padding(24.dp)) }
                state.items.isEmpty() && state.loadedPages > 0 ->
                    item(span = { GridItemSpan(maxLineSpan) }) { EmptyBox(emptyText, modifier = Modifier.fillMaxWidth().padding(48.dp)) }
            }
            items(state.items.size, key = key?.let { k -> { i: Int -> k(state.items[i]) } }) { i ->
                Box(Modifier.animateItem().then(if (i < 12) Modifier.appear(i) else Modifier)) { item(state.items[i]) }
            }
            if (state.items.isNotEmpty() && state.loading) {
                item(span = { GridItemSpan(maxLineSpan) }) { LoadingBox(Modifier.fillMaxWidth().padding(16.dp)) }
            }
            if (state.items.isNotEmpty() && state.error != null) {
                item(span = { GridItemSpan(maxLineSpan) }) { ErrorBox(state.error!!, { vm.loadMore() }, Modifier.fillMaxWidth()) }
            }
        }
        AnimatedVisibility(
            showTop, enter = scaleIn() + fadeIn(), exit = scaleOut() + fadeOut(),
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        ) {
            SmallFloatingActionButton(
                onClick = { scope.launch { if (gridState.firstVisibleItemIndex > 40) gridState.scrollToItem(0) else gridState.animateScrollToItem(0) } },
                containerColor = Matte.colors.surface3, contentColor = Matte.colors.textStrong,
            ) { Icon(Icons.Rounded.KeyboardArrowUp, "Back to top") }
        }
    }
}
