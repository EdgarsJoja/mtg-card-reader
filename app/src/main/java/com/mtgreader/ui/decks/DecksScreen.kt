package com.mtgreader.ui.decks

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.mtgreader.data.db.DeckSummary
import com.mtgreader.ui.components.ColorPips
import com.mtgreader.ui.components.appViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.DateFormat
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Surface
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import com.mtgreader.AppContainer
import com.mtgreader.data.DeckSort
import com.mtgreader.data.db.DeckCardHit
import com.mtgreader.ui.components.TagEditorDialog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import java.util.Locale
import java.util.Date

@OptIn(kotlinx.coroutines.FlowPreview::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class DecksViewModel(private val c: AppContainer) : ViewModel() {
    private val decks = c.decks
    val query = MutableStateFlow("")
    val selectedTags = MutableStateFlow<Set<String>>(emptySet())
    val sort: StateFlow<DeckSort> = c.settings.settings.map { it.deckSort }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DeckSort.RECENT)
    val allTags: StateFlow<List<String>> = decks.allTags().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Total number of decks (null while loading), independent of filters. */
    val total: StateFlow<Int?> = decks.summaries().map { it.size }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val visible: StateFlow<List<DeckSummary>> = combine(decks.summaries(), query, selectedTags, sort) { list, q, tags, order ->
        list.asSequence()
            .filter { q.isBlank() || it.name.contains(q.trim(), ignoreCase = true) }
            .filter { d -> tags.isEmpty() || d.tagList.any { t -> tags.any { it.equals(t, ignoreCase = true) } } }
            .sortedWith(
                when (order) {
                    DeckSort.RECENT -> compareByDescending<DeckSummary> { it.updatedAt }
                    DeckSort.NAME -> compareBy<DeckSummary, String>(String.CASE_INSENSITIVE_ORDER) { it.name }
                    DeckSort.VALUE -> compareByDescending<DeckSummary> { it.valueUsd }
                    DeckSort.SIZE -> compareByDescending<DeckSummary> { it.cardCount }
                },
            )
            .toList()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Decks containing cards whose name matches the query. */
    val cardHits: StateFlow<List<DeckCardHit>> = query.debounce(200).flatMapLatest { q ->
        if (q.trim().length < 2) flowOf(emptyList()) else decks.cardHits(q.trim())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Creates an empty deck for adding cards by name. */
    fun newDeck(onCreated: (Long) -> Unit) = viewModelScope.launch { onCreated(decks.createDeck()) }

    fun toggleTag(tag: String) = selectedTags.update { if (tag in it) it - tag else it + tag }
    fun setSort(s: DeckSort) = viewModelScope.launch { c.settings.setDeckSort(s) }
    fun setTags(id: Long, tags: List<String>) = viewModelScope.launch { decks.setTags(id, tags) }
    fun delete(id: Long) = viewModelScope.launch { decks.delete(id) }
    fun rename(id: Long, name: String) = viewModelScope.launch { decks.rename(id, name) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DecksScreen(onOpenDeck: (Long) -> Unit, onNewScan: () -> Unit, onNewDeck: (Long) -> Unit, onSettings: () -> Unit) {
    val vm = appViewModel { DecksViewModel(it) }
    val total by vm.total.collectAsStateWithLifecycle()
    val decks by vm.visible.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val selectedTags by vm.selectedTags.collectAsStateWithLifecycle()
    val allTags by vm.allTags.collectAsStateWithLifecycle()
    val sort by vm.sort.collectAsStateWithLifecycle()
    val hits by vm.cardHits.collectAsStateWithLifecycle()
    var tagging by remember { mutableStateOf<DeckSummary?>(null) }
    var sortMenu by remember { mutableStateOf(false) }
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var renaming by remember { mutableStateOf<DeckSummary?>(null) }
    var deleting by remember { mutableStateOf<DeckSummary?>(null) }

    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text("My decks") },
                actions = {
                    IconButton(onClick = onSettings) { Icon(Icons.Default.Settings, contentDescription = "Settings") }
                },
                scrollBehavior = scroll,
            )
        },
        floatingActionButton = {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ExtendedFloatingActionButton(
                    onClick = { vm.newDeck(onNewDeck) },
                    icon = { Icon(Icons.Default.Keyboard, contentDescription = null) },
                    text = { Text("New deck") },
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                ExtendedFloatingActionButton(
                    onClick = onNewScan,
                    icon = { Icon(Icons.Default.CameraAlt, contentDescription = null) },
                    text = { Text("Scan deck") },
                )
            }
        },
    ) { padding ->
        when (total) {
            null -> Unit
            0 -> EmptyState(Modifier.padding(padding))
            else -> LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item(key = "search") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextField(
                            value = query,
                            onValueChange = { vm.query.value = it },
                            placeholder = { Text("Search decks or cards") },
                            leadingIcon = { Icon(Icons.Default.Search, null) },
                            trailingIcon = {
                                if (query.isNotEmpty()) IconButton(onClick = { vm.query.value = "" }) { Icon(Icons.Default.Close, "Clear") }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(28.dp),
                            colors = TextFieldDefaults.colors(
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent,
                            ),
                            modifier = Modifier.weight(1f),
                        )
                        Box {
                            IconButton(onClick = { sortMenu = true }) { Icon(Icons.AutoMirrored.Filled.Sort, "Sort: ${sort.label}") }
                            DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                                DeckSort.entries.forEach { s ->
                                    DropdownMenuItem(
                                        text = { Text(s.label) },
                                        leadingIcon = { if (s == sort) Icon(Icons.Default.Check, null) },
                                        onClick = { sortMenu = false; vm.setSort(s) },
                                    )
                                }
                            }
                        }
                    }
                }
                if (allTags.isNotEmpty()) {
                    item(key = "tags") {
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            allTags.forEach { tag ->
                                FilterChip(selected = tag in selectedTags, onClick = { vm.toggleTag(tag) }, label = { Text("#$tag") })
                            }
                        }
                    }
                }
                if (hits.isNotEmpty()) {
                    item(key = "hits-header") {
                        Text("Cards matching \"${query.trim()}\"", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    }
                    items(hits, key = { "hit-${it.deckId}-${it.cardName}" }) { hit ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onOpenDeck(hit.deckId) }.padding(vertical = 6.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Outlined.Style, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.width(10.dp))
                            Text("${hit.quantity}× ${hit.cardName}", Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(hit.deckName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                    }
                    item(key = "decks-header") {
                        Text("Decks", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp))
                    }
                }
                if (decks.isEmpty() && hits.isEmpty()) {
                    item(key = "none") {
                        Text(
                            "No decks match.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.fillMaxWidth().padding(24.dp),
                            textAlign = TextAlign.Center,
                        )
                    }
                }
                items(decks, key = { it.id }) { deck ->
                    DeckCard(
                        deck,
                        onClick = { onOpenDeck(deck.id) },
                        onRename = { renaming = deck },
                        onTags = { tagging = deck },
                        onDelete = { deleting = deck },
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }
    }

    tagging?.let { deck ->
        TagEditorDialog(deck.tagList, allTags, onDismiss = { tagging = null }) { vm.setTags(deck.id, it); tagging = null }
    }

    renaming?.let { deck ->
        RenameDialog(deck.name, onDismiss = { renaming = null }) { vm.rename(deck.id, it); renaming = null }
    }
    deleting?.let { deck ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete deck?") },
            text = { Text("\"${deck.name}\" and its ${deck.cardCount} cards will be removed.") },
            confirmButton = { TextButton(onClick = { vm.delete(deck.id); deleting = null }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun DeckCard(
    deck: DeckSummary,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onTags: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var menu by remember { mutableStateOf(false) }
    ElevatedCard(modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(start = 16.dp, top = 14.dp, bottom = 14.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(deck.name, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ColorPips(deck.allColors.orEmpty().split(',').filter(String::isNotEmpty).toSet())
                    Text(
                        "${deck.cardCount} cards · " +
                            (if (deck.valueUsd > 0) String.format(Locale.US, "$%.2f · ", deck.valueUsd) else "") +
                            DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(deck.updatedAt)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (deck.tagList.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        deck.tagList.take(4).forEach { tag ->
                            Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.tertiaryContainer) {
                                Text("#$tag", style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                            }
                        }
                    }
                }
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, contentDescription = "More") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Rename") }, leadingIcon = { Icon(Icons.Default.Edit, null) }, onClick = { menu = false; onRename() })
                    DropdownMenuItem(text = { Text("Tags") }, leadingIcon = { Icon(Icons.AutoMirrored.Filled.Label, null) }, onClick = { menu = false; onTags() })
                    DropdownMenuItem(text = { Text("Delete") }, leadingIcon = { Icon(Icons.Default.Delete, null) }, onClick = { menu = false; onDelete() })
                }
            }
        }
    }
}

@Composable
private fun EmptyState(modifier: Modifier) {
    Column(
        modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Outlined.Style, contentDescription = null, Modifier.size(72.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(16.dp))
        Text("No decks yet", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text(
            "Tap \"Scan deck\", point the camera at your cards and flip through them. Every card is recognized and saved automatically. Or tap \"New deck\" to add cards by typing their names.",
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun RenameDialog(current: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var text by remember { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename deck") },
        text = {
            androidx.compose.material3.OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true, label = { Text("Name") })
        },
        confirmButton = { TextButton(onClick = { onConfirm(text) }, enabled = text.isNotBlank()) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
