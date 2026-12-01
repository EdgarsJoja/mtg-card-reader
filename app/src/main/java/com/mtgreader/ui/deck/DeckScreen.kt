package com.mtgreader.ui.deck

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mtgreader.data.db.Board
import com.mtgreader.data.db.DeckEntryEntity
import com.mtgreader.export.DeckExporter
import com.mtgreader.export.ExportFormat
import com.mtgreader.ui.components.CardImage
import com.mtgreader.ui.components.ManaCost
import com.mtgreader.ui.components.appViewModel
import com.mtgreader.ui.decks.RenameDialog
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeckScreen(deckId: Long, onBack: () -> Unit, onScanMore: () -> Unit) {
    val vm = appViewModel(key = "deck-$deckId") { DeckViewModel(it, deckId) }
    val state by vm.state.collectAsStateWithLifecycle()
    val scroll = TopAppBarDefaults.pinnedScrollBehavior()
    var menu by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var exporting by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<DeckEntryEntity?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val uiScope = rememberCoroutineScope()

    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(state.name, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.clickable { renaming = true }) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = {
                    IconButton(onClick = onScanMore) { Icon(Icons.Default.CameraAlt, "Scan more cards") }
                    IconButton(onClick = { exporting = true }, enabled = state.main + state.side > 0) { Icon(Icons.Default.IosShare, "Export") }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "More") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text("Rename") }, leadingIcon = { Icon(Icons.Default.Edit, null) }, onClick = { menu = false; renaming = true })
                            DropdownMenuItem(text = { Text("Delete deck") }, leadingIcon = { Icon(Icons.Default.Delete, null) }, onClick = { menu = false; deleting = true })
                        }
                    }
                },
                scrollBehavior = scroll,
            )
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = 32.dp)) {
            item { Summary(state) }
            if (state.loaded && state.sections.isEmpty()) {
                item {
                    Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("This deck is empty", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = onScanMore) { Text("Scan cards") }
                    }
                }
            }
            state.sections.forEach { section ->
                item(key = "h-${section.title}") {
                    Text(
                        "${section.title} (${section.count})",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 16.dp, top = 20.dp, bottom = 4.dp),
                    )
                }
                items(section.entries, key = { it.id }) { entry ->
                    EntryRow(entry, onClick = { selected = entry }, onPlus = { vm.increment(entry) }, onMinus = { vm.decrement(entry) })
                }
            }
        }
    }

    if (renaming) RenameDialog(state.name, onDismiss = { renaming = false }) { vm.rename(it); renaming = false }
    if (deleting) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text("Delete deck?") },
            text = { Text("This can't be undone.") },
            confirmButton = { TextButton(onClick = { deleting = false; vm.delete(onBack) }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { deleting = false }) { Text("Cancel") } },
        )
    }
    if (exporting) ExportSheet(vm, state.name, onDismiss = { exporting = false }, onMessage = { msg -> uiScope.launch { snackbar.showSnackbar(msg) } })
    selected?.let { entry ->
        EntrySheet(vm, entry, onDismiss = { selected = null })
    }
}

@Composable
private fun Summary(state: DeckUiState) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        AssistChip(onClick = {}, label = { Text("Main ${state.main}") })
        if (state.side > 0) AssistChip(onClick = {}, label = { Text("Side ${state.side}") })
        if (state.priceUsd > 0) AssistChip(onClick = {}, label = { Text(String.format(Locale.US, "$%.2f", state.priceUsd)) })
    }
}

@Composable
private fun EntryRow(entry: DeckEntryEntity, onClick: () -> Unit, onPlus: () -> Unit, onMinus: () -> Unit) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        leadingContent = { CardImage(entry.imageSmall, entry.name, Modifier.width(40.dp).height(56.dp)) },
        headlineContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${entry.quantity}×", fontWeight = FontWeight.Bold, modifier = Modifier.padding(end = 6.dp))
                Text(entry.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        },
        supportingContent = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ManaCost(entry.manaCost, size = 14.dp)
                Text("${entry.setCode.uppercase()} #${entry.collectorNumber}", style = MaterialTheme.typography.bodySmall)
            }
        },
        trailingContent = {
            Row {
                IconButton(onClick = onMinus) { Icon(Icons.Default.Remove, "Remove one") }
                IconButton(onClick = onPlus) { Icon(Icons.Default.Add, "Add one") }
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EntrySheet(vm: DeckViewModel, entry: DeckEntryEntity, onDismiss: () -> Unit) {
    var choosingPrinting by remember { mutableStateOf(false) }
    val printings by vm.printings.collectAsStateWithLifecycle()
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            if (!choosingPrinting) {
                CardImage(entry.imageNormal ?: entry.imageSmall, entry.name, Modifier.width(240.dp).height(335.dp))
                Spacer(Modifier.height(12.dp))
                Text(entry.name, style = MaterialTheme.typography.titleLarge)
                Text("${entry.setName} · #${entry.collectorNumber} · ${entry.rarity}", style = MaterialTheme.typography.bodySmall)
                Text(entry.typeLine, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        vm.moveTo(entry, if (entry.board == Board.MAIN) Board.SIDE else Board.MAIN); onDismiss()
                    }) {
                        Icon(Icons.Default.SwapVert, null); Spacer(Modifier.width(4.dp))
                        Text(if (entry.board == Board.MAIN) "To sideboard" else "To main")
                    }
                    OutlinedButton(onClick = { choosingPrinting = true; vm.loadPrintings(entry) }) {
                        Icon(Icons.Default.SwapHoriz, null); Spacer(Modifier.width(4.dp)); Text("Printing")
                    }
                    OutlinedButton(onClick = { vm.remove(entry); onDismiss() }) {
                        Icon(Icons.Default.Delete, null)
                    }
                }
            } else {
                Text("Choose printing", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(12.dp))
                val list = printings
                when {
                    list == null -> CircularProgressIndicator(Modifier.padding(24.dp))
                    list.isEmpty() -> Text("No other printings found (offline?)", Modifier.padding(24.dp))
                    else -> LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 8.dp)) {
                        items(list, key = { it.id }) { card ->
                            Column(
                                Modifier.width(110.dp).clickable { vm.changePrinting(entry, card); onDismiss() },
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                CardImage(card.imageSmall, card.name, Modifier.width(110.dp).height(153.dp))
                                Text(
                                    "${card.setCode.uppercase()} #${card.collectorNumber}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (card.id == entry.cardId) FontWeight.Bold else FontWeight.Normal,
                                )
                                Text(card.setName, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExportSheet(vm: DeckViewModel, deckName: String, onDismiss: () -> Unit, onMessage: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val saved by vm.exportFormat.collectAsStateWithLifecycle()
    var format by remember(saved) { mutableStateOf(saved) }

    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(format.mimeType)) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching { vm.saveTo(context, uri, format) }
                    .onSuccess { onMessage("Saved ${DeckExporter.fileName(deckName, format)}") }
                    .onFailure { onMessage("Save failed: ${it.message}") }
                onDismiss()
            }
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).navigationBarsPadding()) {
            Text("Export deck", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(12.dp))
            ExportFormat.entries.forEach { f ->
                FilterChip(
                    selected = format == f,
                    onClick = { format = f; vm.rememberFormat(f) },
                    label = { Text("${f.label} (.${f.extension})") },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
                )
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = {
                    scope.launch {
                        try {
                            context.startActivity(vm.shareIntent(context, format))
                        } catch (e: ActivityNotFoundException) {
                            onMessage("No app available to share with")
                        }
                        onDismiss()
                    }
                }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Share, null); Spacer(Modifier.width(6.dp)); Text("Share")
                }
                OutlinedButton(onClick = { saveLauncher.launch(DeckExporter.fileName(deckName, format)) }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.SaveAlt, null); Spacer(Modifier.width(6.dp)); Text("Save to file")
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
