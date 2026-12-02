package com.mtgreader.ui.deck

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mtgreader.AppContainer
import com.mtgreader.data.db.Board
import com.mtgreader.data.db.CardEntity
import com.mtgreader.data.db.DeckEntryEntity
import com.mtgreader.decks.FormatResult
import com.mtgreader.scan.Detection
import com.mtgreader.ui.components.AddedNotice
import com.mtgreader.ui.components.CardSearch
import com.mtgreader.decks.LegalityChecker
import com.mtgreader.export.DeckExporter
import com.mtgreader.export.ExportFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Section of the deck list ("Creatures", "Lands", "Sideboard"…). Immutable: only ever replaced. */
@Immutable
data class DeckSection(val title: String, val entries: List<DeckEntryEntity>) {
    val count get() = entries.sumOf { it.quantity }
}

@Immutable
data class DeckUiState(
    val name: String = "",
    val createdAt: Long = 0,
    val sections: List<DeckSection> = emptyList(),
    val main: Int = 0,
    val side: Int = 0,
    val priceUsd: Double = 0.0,
    val loaded: Boolean = false,
    val stats: DeckStats? = null,
    val keyCard: DeckEntryEntity? = null,
    /** All entries in display order (sections flattened), used by the card viewer pager. */
    val ordered: List<DeckEntryEntity> = emptyList(),
    val colors: Set<String> = emptySet(),
    /** Copies per card name across both boards, and in the main deck only. */
    val copiesByName: Map<String, Int> = emptyMap(),
    val mainCopiesByName: Map<String, Int> = emptyMap(),
    /** Display entry id -> real entries, for basic lands collapsed across printings. */
    val printingGroups: Map<Long, List<DeckEntryEntity>> = emptyMap(),
)

@OptIn(kotlinx.coroutines.FlowPreview::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class DeckViewModel(private val c: AppContainer, val deckId: Long) : ViewModel() {

    /** One Room observer for the deck's cards, shared by everything below. */
    private val entries = c.decks.entries(deckId).shareIn(viewModelScope, SharingStarted.WhileSubscribed(5000), replay = 1)

    // Derived data (sections, stats, totals) is computed off the main thread on every change.
    private val groupBasicLands = c.settings.settings.map { it.groupBasicLands }.distinctUntilChanged()

    val state: StateFlow<DeckUiState> = combine(c.decks.deck(deckId), entries, groupBasicLands) { deck, entries, grouping ->
        val grouped = if (grouping) groupBasics(entries) else GroupedEntries(entries, emptyMap())
        val sections = sections(grouped.entries)
        DeckUiState(
            name = deck?.name.orEmpty(),
            createdAt = deck?.createdAt ?: 0,
            sections = sections,
            stats = DeckStats.of(entries),
            keyCard = DeckStats.keyCard(entries),
            ordered = sections.flatMap { it.entries },
            colors = entries.flatMap { it.colors.split(',') }.filter { it.isNotEmpty() }.toSet(),
            main = entries.filter { it.board == Board.MAIN }.sumOf { it.quantity },
            side = entries.filter { it.board == Board.SIDE }.sumOf { it.quantity },
            priceUsd = entries.sumOf { (it.priceUsd?.toDoubleOrNull() ?: 0.0) * it.quantity },
            loaded = true,
            copiesByName = entries.groupingBy { it.name.lowercase() }.fold(0) { acc, e -> acc + e.quantity },
            mainCopiesByName = entries.filter { it.board == Board.MAIN }.groupingBy { it.name }.fold(0) { acc, e -> acc + e.quantity },
            printingGroups = grouped.members,
        )
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DeckUiState())

    val exportFormat = c.settings.settings.map { it.exportFormat }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ExportFormat.CSV)

    /** Draw odds are shown "on the play" (true) or "on the draw". */
    val onPlay = MutableStateFlow(true)

    /** Format checks; null while loading. Re-run when the deck's cards change. */
    val formats: StateFlow<List<FormatResult>?> = entries
        .debounce(400)
        .mapLatest { entries ->
            val legal = c.cards.legalities(entries.map { it.name }.toSet())
            LegalityChecker.checkAll(entries, legal)
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val tags: StateFlow<List<String>> = c.decks.tags(deckId).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val allTags: StateFlow<List<String>> = c.decks.allTags().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // ---------------------------------------------------------------- add by name

    val search = CardSearch(viewModelScope, c.cards)
    val addBoard = MutableStateFlow(Board.MAIN)

    private data class LastAdd(val entryId: Long, val copies: Int)
    private var lastAdd: LastAdd? = null
    private val _notice = MutableStateFlow<AddedNotice?>(null)
    val notice: StateFlow<AddedNotice?> = _notice

    /** Resolves the default printing for [name] (offline data or Scryfall) and adds [copies]. */
    fun addByName(name: String, copies: Int) = viewModelScope.launch {
        val board = addBoard.value
        val card = runCatching { c.cards.resolve(Detection(name, 1.0)) }.getOrNull()
        if (card == null) {
            lastAdd = null
            _notice.value = AddedNotice("Couldn't look up \"$name\" — check connection or offline data", canUndo = false, isError = true)
            return@launch
        }
        val entryId = c.decks.addCard(deckId, card, board, copies)
        lastAdd = LastAdd(entryId, copies)
        val where = if (board == Board.SIDE) " to sideboard" else ""
        _notice.value = AddedNotice("Added ${copies}× ${card.name}$where")
    }

    fun undoAdd() {
        val last = lastAdd ?: return
        lastAdd = null
        _notice.value = null
        viewModelScope.launch { c.decks.adjust(last.entryId, -last.copies) }
    }

    fun clearNotice() {
        lastAdd = null
        _notice.value = null
    }

    /** Copies of [name] already in the deck (both boards). */
    fun copiesOf(name: String): Int = state.value.copiesByName[name.lowercase()] ?: 0

    /** Deletes the deck if it has no cards (a "New deck" left empty). */
    fun deleteIfEmpty() {
        c.appScope.launch { c.decks.deleteIfEmpty(deckId) }
    }

    fun setTags(tags: Collection<String>) = viewModelScope.launch { c.decks.setTags(deckId, tags) }

    private val _printings = MutableStateFlow<List<CardEntity>?>(null)
    val printings: StateFlow<List<CardEntity>?> = _printings

    /** Real entries behind a (possibly grouped) display entry. */
    private fun membersOf(e: DeckEntryEntity): List<DeckEntryEntity> = state.value.printingGroups[e.id] ?: listOf(e)

    /** Printings behind a grouped display entry, or null if it isn't grouped. */
    fun printingsOf(e: DeckEntryEntity): List<DeckEntryEntity>? = state.value.printingGroups[e.id]

    fun increment(e: DeckEntryEntity) = viewModelScope.launch { c.decks.adjust(e.id, +1) }

    /** For a group, removes a copy of the most recently added printing. */
    fun decrement(e: DeckEntryEntity) = viewModelScope.launch {
        c.decks.adjust(membersOf(e).maxBy { it.addedAt }.id, -1)
    }

    fun remove(e: DeckEntryEntity) = viewModelScope.launch { membersOf(e).forEach { c.decks.remove(it.id) } }
    fun moveTo(e: DeckEntryEntity, board: Board) = viewModelScope.launch { membersOf(e).forEach { c.decks.moveToBoard(it, board) } }
    fun rename(name: String) = viewModelScope.launch { c.decks.rename(deckId, name) }
    fun delete(onDone: () -> Unit) = viewModelScope.launch { c.decks.delete(deckId); onDone() }

    fun loadPrintings(e: DeckEntryEntity) {
        _printings.value = null
        viewModelScope.launch { _printings.value = c.cards.printings(e.name) }
    }

    fun changePrinting(e: DeckEntryEntity, card: CardEntity) = viewModelScope.launch {
        c.cards.cache(card)
        // For a group, every printing is re-filed under the chosen one (they merge into one row).
        membersOf(e).forEach { c.decks.changePrinting(it, card) }
    }

    fun rememberFormat(f: ExportFormat) = viewModelScope.launch { c.settings.setExportFormat(f) }

    private suspend fun render(format: ExportFormat): String {
        val s = state.value
        val entries = c.decks.entriesOnce(deckId)
        return withContext(Dispatchers.Default) { DeckExporter.export(format, s.name, entries, s.createdAt) }
    }

    /** Builds a share intent with the exported file attached. */
    suspend fun shareIntent(context: Context, format: ExportFormat): Intent {
        val content = render(format)
        val file = withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "exports").apply { mkdirs() }
            File(dir, DeckExporter.fileName(state.value.name, format)).apply { writeText(content) }
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = format.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, state.value.name)
            if (format != ExportFormat.JSON) putExtra(Intent.EXTRA_TEXT, content.take(MAX_SHARE_TEXT))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(send, "Export ${state.value.name}")
    }

    suspend fun saveTo(context: Context, uri: Uri, format: ExportFormat) {
        val content = render(format)
        withContext(Dispatchers.IO) {
            context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(content) }
        }
    }

    companion object {
        private const val MAX_SHARE_TEXT = 50_000
        private val TYPE_ORDER = listOf(
            "Creature", "Planeswalker", "Battle", "Instant", "Sorcery", "Artifact", "Enchantment", "Land",
        )

        fun primaryType(typeLine: String): String {
            val front = typeLine.substringBefore("//").substringBefore("—")
            return TYPE_ORDER.firstOrNull { front.contains(it) } ?: "Other"
        }

        fun sections(entries: List<DeckEntryEntity>): List<DeckSection> {
            val (main, side) = entries.partition { it.board == Board.MAIN }
            val grouped = main.groupBy { primaryType(it.typeLine) }
            val ordered = (TYPE_ORDER + "Other").mapNotNull { t ->
                grouped[t]?.let { list ->
                    val title = when (t) {
                        "Sorcery" -> "Sorceries"
                        "Other" -> "Other"
                        else -> "${t}s"
                    }
                    DeckSection(title, list.sortedWith(compareBy({ it.cmc }, { it.name })))
                }
            }
            return if (side.isEmpty()) ordered else ordered + DeckSection("Sideboard", side.sortedWith(compareBy({ it.cmc }, { it.name })))
        }
    }
}
