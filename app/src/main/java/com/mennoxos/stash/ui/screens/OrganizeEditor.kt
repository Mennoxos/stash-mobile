package com.mennoxos.stash.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mennoxos.stash.StashApp
import com.mennoxos.stash.data.NameEntry
import com.mennoxos.stash.organize.Catalog
import com.mennoxos.stash.organize.EditSession
import com.mennoxos.stash.organize.Field
import com.mennoxos.stash.organize.Suggestion
import com.mennoxos.stash.ui.components.Avatar
import com.mennoxos.stash.ui.components.StashImage
import com.mennoxos.stash.ui.components.pressable
import com.mennoxos.stash.ui.components.rememberHaptics
import com.mennoxos.stash.ui.theme.Matte
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private fun Field.icon(): ImageVector = when (this) {
    Field.Performers -> Icons.Rounded.Person
    Field.Gallery -> Icons.Rounded.Collections
    Field.Studio -> Icons.Rounded.Videocam
    Field.Tags -> Icons.Rounded.LocalOffer
}

private fun Field.round() = this == Field.Performers

/**
 * The editor under the organizer card (and in the Edit sheet): one section per field with what is
 * set as filled chips, smart suggestions as outlined chips that add with one tap, and a search chip.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OrganizeEditor(session: EditSession, modifier: Modifier = Modifier, pulse: Int = 0) {
    val draft by session.draft.collectAsState()
    val suggestions by session.suggestions.collectAsState()
    var picking by remember { mutableStateOf<Field?>(null) }
    val need = session.needs()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        session.fields.forEach { f ->
            val status = when {
                f == Field.Performers && need.performer -> Status.Needed
                f == Field.Gallery && need.gallery -> Status.Needed
                f == Field.Performers && need.performerSoft -> Status.Recommended
                draft.list(f).isNotEmpty() -> Status.Ok
                else -> Status.Optional
            }
            FieldSection(
                field = f, status = status, pulse = if (status == Status.Needed) pulse else 0,
                assigned = draft.list(f), suggestions = suggestions[f].orEmpty(),
                newGallery = if (f == Field.Gallery) session.newGalleryTitle else null,
                onAdd = { session.add(f, it) }, onRemove = { session.remove(f, it.id) },
                onSearch = { picking = f },
                onNewGallery = { title -> session.create(Field.Gallery, title) },
            )
        }
    }
    picking?.let { f -> PickerSheet(f, session, onDismiss = { picking = null }) }
}

private enum class Status { Needed, Recommended, Ok, Optional }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FieldSection(
    field: Field, status: Status, pulse: Int,
    assigned: List<NameEntry>, suggestions: List<Suggestion>, newGallery: String?,
    onAdd: (NameEntry) -> Unit, onRemove: (NameEntry) -> Unit, onSearch: () -> Unit,
    onNewGallery: suspend (String) -> Unit,
) {
    val c = Matte.colors
    val scope = rememberCoroutineScope()
    val haptic = rememberHaptics()
    // A missing required field flashes when the card is swiped without it.
    val flash = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(pulse) { if (pulse > 0) { flash.snapTo(1f); flash.animateTo(0f, tween(900)) } }
    val needColor = c.like
    val border by animateColorAsState(
        when (status) { Status.Needed -> needColor.copy(alpha = 0.55f + 0.45f * flash.value); Status.Recommended -> c.star.copy(alpha = 0.35f); else -> c.border },
        label = "secBorder",
    )
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(c.surface)
            .border(1.dp, border, RoundedCornerShape(18.dp))
            .background(needColor.copy(alpha = 0.10f * flash.value))
            .padding(12.dp).animateContentSize(tween(220)),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(field.icon(), null, tint = c.muted, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(field.label, color = c.textStrong, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            when (status) {
                Status.Needed -> StatusPill("Needed", needColor)
                Status.Recommended -> StatusPill("Recommended", c.star)
                Status.Ok -> Icon(Icons.Rounded.CheckCircle, "Set", tint = c.good, modifier = Modifier.size(18.dp))
                Status.Optional -> Unit
            }
        }
        Spacer(Modifier.height(10.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            assigned.forEach { e ->
                AssignedChip(e, field.round()) { haptic(HapticFeedbackType.TextHandleMove); onRemove(e) }
            }
            suggestions.forEach { s ->
                SuggestChip(s, field.round()) { haptic(HapticFeedbackType.TextHandleMove); onAdd(s.entry) }
            }
            if (newGallery != null && assigned.isEmpty() && suggestions.none { com.mennoxos.stash.organize.Suggest.normalize(it.entry.name) == com.mennoxos.stash.organize.Suggest.normalize(newGallery) }) {
                var busy by remember { mutableStateOf(false) }
                ActionChip(Icons.Rounded.AutoAwesome, if (busy) "Creating…" else "New gallery “$newGallery”", c.accent) {
                    if (!busy) { busy = true; scope.launch { runCatching { onNewGallery(newGallery) }; busy = false } }
                }
            }
            ActionChip(Icons.Rounded.Search, if (assigned.isEmpty() && suggestions.isEmpty()) "Search ${field.label.lowercase()}" else "Search", c.muted, onClick = onSearch)
        }
    }
}

@Composable
private fun StatusPill(text: String, color: Color) {
    Text(
        text, color = color, fontSize = 11.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.16f)).padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

@Composable
private fun EntryImage(e: NameEntry, round: Boolean, size: androidx.compose.ui.unit.Dp) {
    if (e.image == null) return
    if (round) Avatar(e.image, size)
    else StashImage(e.image, Modifier.size(size).clip(RoundedCornerShape(6.dp)))
}

@Composable
private fun AssignedChip(e: NameEntry, round: Boolean, onRemove: () -> Unit) {
    val c = Matte.colors
    Row(
        Modifier.pressable(onRemove, pressedScale = 0.92f).clip(RoundedCornerShape(50)).background(c.accent)
            .padding(start = if (e.image != null) 4.dp else 12.dp, end = 8.dp, top = 4.dp, bottom = 4.dp).heightIn(min = 28.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        EntryImage(e, round, 28.dp)
        if (e.image != null) Spacer(Modifier.width(8.dp))
        Text(e.name, color = c.onAccent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthCap())
        Spacer(Modifier.width(4.dp))
        Icon(Icons.Rounded.Close, "Remove ${e.name}", tint = c.onAccent.copy(alpha = 0.8f), modifier = Modifier.size(16.dp))
    }
}

private fun Modifier.widthCap() = this.widthIn(max = 200.dp)

@Composable
private fun SuggestChip(s: Suggestion, round: Boolean, onAdd: () -> Unit) {
    val c = Matte.colors
    Row(
        Modifier.pressable(onAdd, pressedScale = 0.92f).clip(RoundedCornerShape(50))
            .border(1.dp, c.border, RoundedCornerShape(50)).background(c.surface2)
            .padding(start = if (s.entry.image != null) 4.dp else 10.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (s.entry.image != null) { EntryImage(s.entry, round, 28.dp); Spacer(Modifier.width(8.dp)) }
        else { Icon(Icons.Rounded.Add, null, tint = c.accent, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)) }
        Column {
            Text(s.entry.name, color = c.text, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(s.reason.label, color = c.muted, fontSize = 10.sp, lineHeight = 11.sp, maxLines = 1)
        }
    }
}

@Composable
private fun ActionChip(icon: ImageVector, text: String, tint: Color, onClick: () -> Unit) {
    val c = Matte.colors
    Row(
        Modifier.pressable(onClick, pressedScale = 0.92f).clip(RoundedCornerShape(50))
            .border(1.dp, tint.copy(alpha = 0.4f), RoundedCornerShape(50))
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(text, color = if (tint == c.muted) c.text else tint, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * Search sheet for one field: instant local search over every name and alias, tap to tick, and
 * "Create" when nothing matches. Performers and tags stay open for several picks.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PickerSheet(field: Field, session: EditSession, onDismiss: () -> Unit) {
    val c = Matte.colors
    val repo = StashApp.container.edit
    val draft by session.draft.collectAsState()
    val scope = rememberCoroutineScope()
    val haptic = rememberHaptics()
    var q by remember { mutableStateOf("") }
    var all by remember { mutableStateOf<List<NameEntry>?>(null) }
    var results by remember { mutableStateOf<List<NameEntry>>(emptyList()) }
    var creating by remember { mutableStateOf(false) }
    val multi = field == Field.Performers || field == Field.Tags
    val focus = remember { FocusRequester() }
    LaunchedEffect(field) {
        all = runCatching {
            when (field) {
                Field.Performers -> Catalog.performers(repo)
                Field.Tags -> Catalog.tags(repo)
                Field.Studio -> Catalog.studios(repo)
                Field.Gallery -> null
            }
        }.getOrNull()
        runCatching { focus.requestFocus() }
    }
    LaunchedEffect(q, all) {
        results = if (field == Field.Gallery) {
            delay(200)
            runCatching { repo.galleries(q, 40) }.getOrDefault(emptyList())
        } else Catalog.search(all.orEmpty(), q, 60)
    }
    val selected = draft.list(field).map { it.id }.toSet()
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = c.surface, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).navigationBarsPadding().imePadding()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (multi) "Add ${field.label.lowercase()}" else "Pick ${field.label.lowercase()}", color = c.textStrong, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                if (multi) Text("Done", color = c.accent, fontWeight = FontWeight.Bold, modifier = Modifier.clip(RoundedCornerShape(50)).pressable(onDismiss).padding(horizontal = 12.dp, vertical = 6.dp))
            }
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                q, { q = it }, singleLine = true, modifier = Modifier.fillMaxWidth().focusRequester(focus),
                placeholder = { Text("Search ${field.label.lowercase()}") },
                leadingIcon = { Icon(Icons.Rounded.Search, null, tint = c.muted) },
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.accent, unfocusedBorderColor = c.border, focusedTextColor = c.text, unfocusedTextColor = c.text, cursorColor = c.accent),
            )
            Spacer(Modifier.height(8.dp))
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 460.dp)) {
                val exact = results.any { com.mennoxos.stash.organize.Suggest.normalize(it.name) == com.mennoxos.stash.organize.Suggest.normalize(q) }
                if (q.isNotBlank() && !exact) item(key = "create") {
                    PickRow(NameEntry("new", "Create “${q.trim()}”"), round = false, on = false, icon = Icons.Rounded.Add, busy = creating) {
                        if (creating) return@PickRow
                        creating = true
                        scope.launch {
                            runCatching { session.create(field, q.trim()) }
                            creating = false; q = ""
                            if (!multi) onDismiss()
                        }
                    }
                }
                items(results, key = { it.id }) { e ->
                    PickRow(e, round = field.round(), on = e.id in selected) {
                        haptic(HapticFeedbackType.TextHandleMove)
                        session.toggle(field, e)
                        if (!multi) onDismiss()
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun PickRow(e: NameEntry, round: Boolean, on: Boolean, icon: ImageVector? = null, busy: Boolean = false, onClick: () -> Unit) {
    val c = Matte.colors
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).pressable(onClick, pressedScale = 0.98f)
            .background(if (on) c.accent.copy(alpha = 0.14f) else Color.Transparent).padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
            when {
                icon != null -> Box(Modifier.size(40.dp).clip(CircleShape).background(c.accent.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) { Icon(icon, null, tint = c.accent) }
                e.image != null -> EntryImage(e, round, 40.dp)
                else -> Box(Modifier.size(40.dp).clip(CircleShape).background(c.surface2), contentAlignment = Alignment.Center) {
                    Text(e.name.take(1).uppercase(), color = c.muted, fontWeight = FontWeight.Bold)
                }
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(if (busy) "Creating…" else e.name, color = if (icon != null) c.accent else c.text, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val sub = listOfNotNull(
                e.count.takeIf { it > 0 }?.let { "$it" },
                e.aliases.firstOrNull()?.let { "aka $it" },
            ).joinToString(" · ")
            if (sub.isNotEmpty()) Text(sub, color = c.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        AnimatedVisibility(on, enter = scaleIn() + fadeIn(), exit = scaleOut() + fadeOut()) {
            Box(Modifier.size(26.dp).clip(CircleShape).background(c.accent), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Check, "Selected", tint = c.onAccent, modifier = Modifier.size(18.dp))
            }
        }
    }
}

/**
 * Edit sheet on a scene page: the same editor as the organizer, for one scene. Changes are saved
 * with Save (and, if the scene isn't organized yet, "Save and organize").
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SceneEditSheet(sceneId: String, onSaved: () -> Unit, onDismiss: () -> Unit) {
    val c = Matte.colors
    val container = StashApp.container
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var session by remember { mutableStateOf<EditSession?>(null) }
    var organized by remember { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(sceneId) {
        runCatching { container.edit.orgScene(sceneId) }
            .onSuccess { s ->
                if (s == null) error = "Scene not found"
                else {
                    organized = s.organized
                    session = EditSession(com.mennoxos.stash.organize.EditTarget.SceneT(s), scope, container.edit, com.mennoxos.stash.organize.Recents(context))
                }
            }
            .onFailure { error = it.message }
    }
    fun save(markOrganized: Boolean) {
        val s = session ?: return
        if (saving) return
        saving = true
        scope.launch {
            runCatching { s.save(if (markOrganized) true else null) }
                .onSuccess { skipped ->
                    if (skipped.isNotEmpty()) android.widget.Toast.makeText(
                        context, "Saved without " + skipped.joinToString(", ") { "“$it”" } + ": no longer in Stash", android.widget.Toast.LENGTH_LONG,
                    ).show()
                    onSaved(); onDismiss()
                }
                .onFailure { error = it.message; saving = false }
        }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = c.bg, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Edit scene", color = c.textStrong, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                if (session != null && !organized) {
                    Text(
                        "Save and organize", color = c.good, fontWeight = FontWeight.Bold, fontSize = 14.sp,
                        modifier = Modifier.clip(RoundedCornerShape(50)).pressable({ save(true) }).padding(horizontal = 10.dp, vertical = 8.dp),
                    )
                }
                Text(
                    if (saving) "Saving…" else "Save", color = c.onAccent, fontWeight = FontWeight.Bold, fontSize = 14.sp,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(c.accent).pressable({ save(false) }).padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            error?.let { Text(it, color = c.like, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) }
            Spacer(Modifier.height(12.dp))
            val s = session
            Column(Modifier.fillMaxWidth().heightIn(max = 620.dp).verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(horizontal = 16.dp)) {
                if (s == null && error == null) {
                    repeat(3) { Box(Modifier.fillMaxWidth().height(86.dp).clip(RoundedCornerShape(18.dp)).background(c.surface)); Spacer(Modifier.height(10.dp)) }
                }
                if (s != null) OrganizeEditor(s)
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}
