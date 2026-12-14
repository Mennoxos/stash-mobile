package com.mennoxos.stash.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mennoxos.stash.data.ListQuery
import com.mennoxos.stash.data.SortOption
import com.mennoxos.stash.data.Sorts
import com.mennoxos.stash.ui.theme.Matte
import kotlinx.coroutines.delay

/** Matte list toolbar: search, sort with direction, reshuffle for random, filter button with count. */
@Composable
fun ListToolbar(
    query: ListQuery,
    sorts: List<SortOption>,
    onChange: (ListQuery) -> Unit,
    total: Int? = null,
    onFilter: (() -> Unit)? = null,
    trailing: @Composable () -> Unit = {},
) {
    val c = Matte.colors
    var text by remember { mutableStateOf(query.q) }
    val focus = LocalFocusManager.current
    LaunchedEffect(text) {
        if (text != query.q) { delay(350); onChange(query.copy(q = text)) }
    }
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(50)).background(c.surface2).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.Search, null, tint = c.muted, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Box(Modifier.weight(1f)) {
                if (text.isEmpty()) Text(if (total != null) "Search ${Fmt.count(total)}…" else "Search…", color = c.muted, fontSize = 14.sp)
                BasicTextField(
                    value = text, onValueChange = { text = it }, singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = c.textStrong),
                    cursorBrush = SolidColor(c.accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onChange(query.copy(q = text)); focus.clearFocus() }),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (text.isNotEmpty()) {
                Icon(Icons.Filled.Close, "Clear", tint = c.muted, modifier = Modifier.size(18.dp).clip(CircleShape).clickableNoRipple { text = ""; onChange(query.copy(q = "")) })
            }
        }
        var sortOpen by remember { mutableStateOf(false) }
        Box {
            IconButton(onClick = { sortOpen = true }) { Icon(Icons.AutoMirrored.Filled.Sort, "Sort", tint = c.text) }
            DropdownMenu(sortOpen, onDismissRequest = { sortOpen = false }, containerColor = c.surface2, shape = RoundedCornerShape(16.dp)) {
                sorts.forEach { o ->
                    val selected = query.sort == o.key || (o.key == "random" && query.sort.startsWith("random"))
                    DropdownMenuItem(
                        text = { Text(o.label, color = if (selected) c.accent else c.text) },
                        trailingIcon = {
                            if (selected && o.key != "random") Icon(if (query.desc) Icons.Filled.ArrowDownward else Icons.Filled.ArrowUpward, null, tint = c.accent)
                        },
                        onClick = {
                            sortOpen = false
                            val next = when {
                                o.key == "random" -> query.copy(sort = Sorts.randomKey())
                                selected -> query.copy(desc = !query.desc)
                                else -> query.copy(sort = o.key, desc = o.key !in setOf("title", "name"))
                            }
                            onChange(next)
                        },
                    )
                }
            }
        }
        if (query.sort.startsWith("random")) {
            IconButton(onClick = { onChange(query.copy(sort = Sorts.randomKey())) }) { Icon(Icons.Outlined.Shuffle, "Reshuffle", tint = c.text) }
        }
        if (onFilter != null) {
            Box {
                IconButton(onClick = onFilter) { Icon(Icons.Outlined.FilterList, "Filter", tint = if (query.activeFilterCount > 0) c.accent else c.text) }
                if (query.activeFilterCount > 0) {
                    Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(16.dp).clip(CircleShape).background(c.accent), contentAlignment = Alignment.Center) {
                        Text(query.activeFilterCount.toString(), color = c.onAccent, fontSize = 10.sp)
                    }
                }
            }
        }
        trailing()
    }
}
