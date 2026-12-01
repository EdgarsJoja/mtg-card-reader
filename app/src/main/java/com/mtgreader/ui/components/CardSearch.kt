package com.mtgreader.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mtgreader.data.CardRepository
import com.mtgreader.data.db.Board
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn

/**
 * Type-ahead card name search: the local name index (works offline) with Scryfall autocomplete
 * as fallback, via [CardRepository.searchNames].
 */
@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class CardSearch(scope: CoroutineScope, cards: CardRepository) {
    val query = MutableStateFlow("")
    val results: StateFlow<List<String>> = query
        .debounce(150)
        .mapLatest { q -> if (q.trim().length < 2) emptyList() else cards.searchNames(q.trim()) }
        .stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun clear() {
        query.value = ""
    }
}

/** Feedback line for the last add, with undo. */
data class AddedNotice(val text: String, val canUndo: Boolean = true, val isError: Boolean = false)

/**
 * Bottom sheet to add cards by typing their name.
 *
 * @param inDeck copies of a name already in the deck (shown on each result), or null to hide.
 * @param multi true keeps the sheet open for adding several cards and shows +1/+4 buttons;
 *   false (scanner) adds one copy and closes.
 * @param board / onBoardChange show a Main/Side toggle when [onBoardChange] is non-null.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddCardSheet(
    search: CardSearch,
    onAdd: (name: String, copies: Int) -> Unit,
    onDismiss: () -> Unit,
    title: String = "Add card by name",
    multi: Boolean = true,
    inDeck: ((String) -> Int)? = null,
    board: Board = Board.MAIN,
    onBoardChange: ((Board) -> Unit)? = null,
    notice: AddedNotice? = null,
    onUndo: () -> Unit = {},
) {
    val query by search.query.collectAsStateWithLifecycle()
    val results by search.results.collectAsStateWithLifecycle()
    val focus = remember { FocusRequester() }

    fun add(name: String, copies: Int) {
        onAdd(name, copies)
        if (multi) search.clear() else onDismiss()
    }

    ModalBottomSheet(
        onDismissRequest = { search.clear(); onDismiss() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).imePadding()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                if (onBoardChange != null) {
                    SingleChoiceSegmentedButtonRow {
                        Board.entries.forEachIndexed { i, b ->
                            SegmentedButton(
                                selected = board == b,
                                onClick = { onBoardChange(b) },
                                shape = SegmentedButtonDefaults.itemShape(i, Board.entries.size),
                                icon = {},
                            ) { Text(if (b == Board.MAIN) "Main" else "Side") }
                        }
                    }
                }
            }
            if (notice != null) {
                Spacer(Modifier.height(8.dp))
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = if (notice.isError) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = if (notice.isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer,
                ) {
                    Row(Modifier.fillMaxWidth().padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (!notice.isError) Icon(Icons.Default.CheckCircle, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(notice.text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f).padding(vertical = 10.dp))
                        if (notice.canUndo && !notice.isError) TextButton(onClick = onUndo) { Text("Undo") }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { search.query.value = it },
                singleLine = true,
                placeholder = { Text("Card name, e.g. Lightning Bolt") },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                trailingIcon = {
                    if (query.isNotEmpty()) IconButton(onClick = { search.clear() }) { Icon(Icons.Default.Close, "Clear") }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                // Enter adds the top result.
                keyboardActions = KeyboardActions(onDone = { results.firstOrNull()?.let { add(it, 1) } }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
            if (query.trim().length >= 2 && results.isEmpty()) {
                Text(
                    "No matching cards",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(12.dp),
                )
            }
            LazyColumn(Modifier.heightIn(max = 380.dp), contentPadding = PaddingValues(vertical = 8.dp)) {
                items(results, key = { it }) { name ->
                    val have = inDeck?.invoke(name) ?: 0
                    ListItem(
                        headlineContent = { Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        supportingContent = if (have > 0) ({ Text("×$have in deck") }) else null,
                        trailingContent = if (multi) ({
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FilledTonalButton(onClick = { add(name, 1) }, contentPadding = PaddingValues(horizontal = 12.dp)) { Text("+1") }
                                OutlinedButton(onClick = { add(name, 4) }, contentPadding = PaddingValues(horizontal = 12.dp)) { Text("+4") }
                            }
                        }) else null,
                        modifier = Modifier.clickable { add(name, 1) },
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
}
