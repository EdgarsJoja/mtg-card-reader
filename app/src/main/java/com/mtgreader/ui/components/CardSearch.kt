package com.mtgreader.ui.components

import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mtgreader.data.CardRepository
import com.mtgreader.data.db.Board
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch

/** Everything the add-by-name sheet shows. */
data class SearchUi(
    val query: String = "",
    val results: List<String> = emptyList(),
    /** A search for [query] is in flight (previous [results] stay visible meanwhile). */
    val searching: Boolean = false,
    /** The card-name list is being loaded or downloaded for the first time. */
    val preparing: Boolean = false,
    /** The name list couldn't be loaded (offline without downloaded data). */
    val unavailable: Boolean = false,
)

/**
 * Type-ahead card name search: the local name index (works offline) with Scryfall autocomplete
 * as fallback, via [CardRepository.searchNames].
 */
@OptIn(ExperimentalCoroutinesApi::class)
class CardSearch(private val scope: CoroutineScope, private val cards: CardRepository) {
    val query = MutableStateFlow("")
    private val preparing = MutableStateFlow(false)
    private val unavailable = MutableStateFlow(false)
    /** Bumped to re-run the current query (e.g. once the name list has finished loading). */
    private val refresh = MutableStateFlow(0)
    @Volatile private var lastResults: List<String> = emptyList()

    private data class Found(val query: String, val results: List<String>, val searching: Boolean)

    private val found = combine(query, refresh) { q, _ -> q }.transformLatest { raw ->
        val q = raw.trim()
        if (q.length < 2) {
            lastResults = emptyList()
            emit(Found(raw, emptyList(), searching = false))
        } else {
            emit(Found(raw, lastResults, searching = true))
            delay(DEBOUNCE_MS)
            val results = runCatching { cards.searchNames(q) }.getOrDefault(emptyList())
            lastResults = results
            emit(Found(raw, results, searching = false))
        }
    }

    val state: StateFlow<SearchUi> = combine(found, preparing, unavailable) { f, prep, unav ->
        SearchUi(f.query, f.results, f.searching, prep, unav)
    }.stateIn(scope, SharingStarted.WhileSubscribed(5000), SearchUi())

    /** Loads the name index ahead of the first keystroke so the user sees it happening. */
    fun prepare() {
        if (cards.isIndexReady || preparing.value) return
        scope.launch {
            preparing.value = true
            val index = runCatching { cards.nameIndex() }.getOrNull()
            unavailable.value = index == null
            preparing.value = false
            // Re-run a query typed while the names were loading.
            refresh.value++
        }
    }

    fun clear() {
        query.value = ""
        lastResults = emptyList()
    }

    private companion object {
        const val DEBOUNCE_MS = 150L
    }
}

/** Feedback line for the last add, with undo. */
data class AddedNotice(val text: String, val canUndo: Boolean = true, val isError: Boolean = false)

/**
 * Swallows scroll and fling the results list didn't use, so dragging past the top of the list
 * never drags (and dismisses) the bottom sheet.
 */
private val KeepSheetOpen = object : NestedScrollConnection {
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset = available.copy(x = 0f)
    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity = available.copy(x = 0f)
}

/**
 * Bottom sheet to add cards by typing their name. Tapping a result adds one copy.
 *
 * @param multi true keeps the sheet open for adding several cards; false (scanner) adds one and closes.
 * @param inDeck copies of a name already in the deck (shown on each result), or null to hide.
 * @param onBoardChange shows a Main/Side toggle when non-null.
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
    val ui by search.state.collectAsStateWithLifecycle()
    val focus = remember { FocusRequester() }
    val close = {
        search.clear()
        onDismiss()
    }

    fun add(name: String) {
        onAdd(name, 1)
        if (multi) search.clear() else close()
    }

    LaunchedEffect(Unit) { search.prepare() }

    ModalBottomSheet(
        onDismissRequest = close,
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
                IconButton(onClick = close) { Icon(Icons.Default.Close, "Close") }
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
                value = ui.query,
                onValueChange = { search.query.value = it },
                singleLine = true,
                placeholder = { Text("Card name, e.g. Lightning Bolt") },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                trailingIcon = {
                    if (ui.query.isNotEmpty()) IconButton(onClick = { search.clear() }) { Icon(Icons.Default.Close, "Clear") }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                // Enter adds the top result (only once the results match what was typed).
                keyboardActions = KeyboardActions(onDone = { if (!ui.searching) ui.results.firstOrNull()?.let { add(it) } }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
            // Reserve the bar's height so the list doesn't jump when it appears.
            Spacer(Modifier.height(4.dp))
            if (ui.preparing || ui.searching) {
                LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp))
            } else {
                Spacer(Modifier.height(2.dp))
            }

            val typed = ui.query.trim().length >= 2
            val message = when {
                ui.preparing -> "Loading card names…"
                !typed -> null
                ui.searching && ui.results.isEmpty() -> "Searching…"
                !ui.searching && ui.results.isEmpty() && ui.unavailable ->
                    "Card names couldn't be loaded — connect to the internet or download offline data."
                !ui.searching && ui.results.isEmpty() -> "No matching cards"
                else -> null
            }
            if (message != null) {
                Text(
                    message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 12.dp),
                )
            }

            LazyColumn(
                Modifier.heightIn(max = 380.dp).nestedScroll(KeepSheetOpen),
                contentPadding = PaddingValues(vertical = 8.dp),
            ) {
                items(ui.results, key = { it }) { name ->
                    val have = inDeck?.invoke(name) ?: 0
                    ListItem(
                        headlineContent = { Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        supportingContent = if (have > 0) ({ Text("×$have in deck") }) else null,
                        trailingContent = { Icon(Icons.Default.Add, "Add $name", tint = MaterialTheme.colorScheme.primary) },
                        modifier = Modifier.clickable { add(name) },
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
}
