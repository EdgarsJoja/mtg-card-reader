package com.mtgreader.ui.scanner

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mtgreader.AppContainer
import com.mtgreader.data.db.Board
import com.mtgreader.data.db.CardEntity
import com.mtgreader.scan.Detection
import com.mtgreader.scan.Lighting
import com.mtgreader.scan.LightingFilter
import com.mtgreader.scan.LightingHint
import com.mtgreader.scan.LightingSample
import com.mtgreader.scan.OcrLine
import com.mtgreader.scan.ScanSession
import com.mtgreader.scan.TextRegionExtractor
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ScanStatus { LOADING, READY, PAUSED, NO_DATA }

data class RecentScan(
    val key: Long,
    val entryId: Long,
    val name: String,
    val image: String?,
    val set: String,
    val board: Board,
    /** Comma separated WUBRG letters. */
    val colors: String,
)

/** "Did you mean…?" offer for a save whose OCR match was not confident. */
data class Suggestion(val scan: RecentScan, val alternatives: List<String>)

data class ScannerUiState(
    val status: ScanStatus = ScanStatus.LOADING,
    val deckId: Long = 0,
    val deckName: String = "",
    val count: Int = 0,
    /** Card name recognized in the current frame, if any. */
    val liveName: String? = null,
    /** True when [liveName] is the card that was just saved. */
    val liveSaved: Boolean = false,
    /** Votes the leading (not yet saved) card has in the recent frames, and how many are needed. */
    val liveVotes: Int = 0,
    val votesNeeded: Int = 3,
    val resolving: Int = 0,
    val recent: List<RecentScan> = emptyList(),
    val suggestion: Suggestion? = null,
    val board: Board = Board.MAIN,
    val torch: Boolean = false,
    val sound: Boolean = true,
    /** Persistent "too dark" / "glare" hint, NONE when lighting is fine. */
    val lighting: LightingHint = LightingHint.NONE,
    val haptics: Boolean = true,
)

sealed interface ScanEvent {
    /** A card was committed by the state machine (fired immediately, before lookup). */
    data class Detected(val name: String) : ScanEvent
    data class Saved(val scan: RecentScan) : ScanEvent
    data class LookupFailed(val name: String) : ScanEvent
}

@OptIn(FlowPreview::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class ScannerViewModel(private val c: AppContainer, initialDeckId: Long) : ViewModel() {

    private val _state = MutableStateFlow(ScannerUiState())
    val state: StateFlow<ScannerUiState> = _state

    private val _events = MutableSharedFlow<ScanEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<ScanEvent> = _events

    /** Manual search query and its results. */
    val query = MutableStateFlow("")
    val searchResults: StateFlow<List<String>> = query
        .debounce(150)
        .mapLatest { q -> if (q.trim().length < 2) emptyList() else c.cards.searchNames(q.trim()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val session = ScanSession()
    private val lightingFilter = LightingFilter()
    @Volatile private var extractor: TextRegionExtractor? = null
    private val commits = Channel<Pair<Detection, Board>>(Channel.UNLIMITED)
    private val undoStack = ArrayDeque<RecentScan>()
    private var nextKey = 0L
    private var suggestionTimeout: Job? = null
    private val createdDeck = initialDeckId <= 0
    private var deckId = initialDeckId

    init {
        viewModelScope.launch {
            if (deckId <= 0) deckId = c.decks.createDeck()
            _state.update { it.copy(deckId = deckId) }
            launch { c.decks.deck(deckId).collect { d -> _state.update { it.copy(deckName = d?.name.orEmpty()) } } }
            launch { c.decks.count(deckId).collect { n -> _state.update { it.copy(count = n) } } }
            launch {
                c.settings.settings.collect { s ->
                    session.sensitivity = s.sensitivity
                    _state.update { it.copy(sound = s.sound, haptics = s.haptics) }
                }
            }
            launch { processCommits() }
            loadIndex()
        }
    }

    fun loadIndex() {
        viewModelScope.launch {
            _state.update { it.copy(status = ScanStatus.LOADING) }
            val index = c.cards.nameIndex()
            extractor = index?.let { TextRegionExtractor(it) }
            _state.update { it.copy(status = if (index == null) ScanStatus.NO_DATA else ScanStatus.READY) }
        }
    }

    /** Called on the camera analysis thread for every recognized frame. */
    fun onFrame(lines: List<OcrLine>, width: Int, height: Int) {
        val ex = extractor ?: return
        if (_state.value.status != ScanStatus.READY) return
        val detection = ex.extract(lines, width, height)
        var votes = 0
        var live: String? = null
        val (committed, saved) = synchronized(session) {
            val commit = session.onFrame(detection, SystemClock.elapsedRealtime())
            // On a frame where OCR missed, keep showing the card that is still being voted on.
            val lead = session.progress()
            live = detection?.name ?: lead?.first
            votes = lead?.takeIf { it.first == live }?.second ?: 0
            commit to (live != null && live == session.lockedName)
        }
        val needed = session.sensitivity.framesRequired
        val st = _state.value
        if (live != st.liveName || saved != st.liveSaved || votes != st.liveVotes || needed != st.votesNeeded) {
            _state.update { it.copy(liveName = live, liveSaved = saved, liveVotes = votes, votesNeeded = needed) }
        }
        if (committed != null) commit(committed)
    }

    /** Called on the analysis thread with each frame's brightness. */
    fun onLighting(sample: LightingSample) {
        val hint = synchronized(lightingFilter) { lightingFilter.update(Lighting.classify(sample)) }
        // With the torch on, a dark scene is the best we can do; don't nag.
        val shown = if (hint == LightingHint.DARK && _state.value.torch) LightingHint.NONE else hint
        if (shown != _state.value.lighting) _state.update { it.copy(lighting = shown) }
    }

    /** Saves the card currently being read without waiting for the vote (tap on the status chip). */
    fun commitNow() {
        if (_state.value.status != ScanStatus.READY) return
        val detection = synchronized(session) {
            session.leading()?.also { session.lock(it.name) }
        } ?: return
        _state.update { it.copy(liveSaved = true, liveVotes = 0) }
        commit(detection)
    }

    private fun commit(detection: Detection) {
        _events.tryEmit(ScanEvent.Detected(detection.name))
        commits.trySend(detection to _state.value.board)
    }

    private suspend fun processCommits() {
        for ((detection, board) in commits) {
            _state.update { it.copy(resolving = it.resolving + 1) }
            val card = runCatching { c.cards.resolve(detection) }.getOrNull()
            if (card == null) {
                _events.emit(ScanEvent.LookupFailed(detection.name))
            } else {
                val scan = save(card, board)
                if (detection.score < CONFIDENT) {
                    val alts = c.cards.alternatives(detection.raw, card.name)
                    if (alts.isNotEmpty()) showSuggestion(Suggestion(scan, alts))
                }
            }
            _state.update { it.copy(resolving = it.resolving - 1) }
        }
    }

    private suspend fun save(card: CardEntity, board: Board): RecentScan {
        val entryId = c.decks.addCard(deckId, card, board)
        val scan = RecentScan(nextKey++, entryId, card.name, card.imageSmall, card.setCode.uppercase(), board, card.colors)
        undoStack.addLast(scan)
        _state.update { s ->
            s.copy(
                recent = (listOf(scan) + s.recent).take(MAX_RECENT),
                // A newer save makes an older suggestion stale.
                suggestion = s.suggestion?.takeIf { it.scan.key == scan.key },
            )
        }
        _events.emit(ScanEvent.Saved(scan))
        return scan
    }

    private fun showSuggestion(s: Suggestion) {
        _state.update { it.copy(suggestion = s) }
        suggestionTimeout?.cancel()
        suggestionTimeout = viewModelScope.launch {
            delay(SUGGESTION_MS)
            _state.update { st -> st.copy(suggestion = st.suggestion?.takeIf { it.scan.key != s.scan.key }) }
        }
    }

    fun dismissSuggestion() = _state.update { it.copy(suggestion = null) }

    /** Replaces the uncertain save with the chosen alternative name. */
    fun acceptSuggestion(name: String) {
        val s = _state.value.suggestion ?: return
        _state.update { it.copy(suggestion = null) }
        viewModelScope.launch {
            removeScan(s.scan)
            addByName(name, s.scan.board)
        }
    }

    /** Adds a card picked from manual search. */
    fun addManual(name: String) {
        _events.tryEmit(ScanEvent.Detected(name))
        viewModelScope.launch { addByName(name, _state.value.board) }
    }

    private suspend fun addByName(name: String, board: Board) {
        _state.update { it.copy(resolving = it.resolving + 1) }
        val card = runCatching { c.cards.resolve(Detection(name, 1.0)) }.getOrNull()
        if (card == null) _events.emit(ScanEvent.LookupFailed(name)) else save(card, board)
        _state.update { it.copy(resolving = it.resolving - 1) }
    }

    private suspend fun removeScan(scan: RecentScan) {
        undoStack.remove(scan)
        c.decks.adjust(scan.entryId, -1)
        _state.update { s -> s.copy(recent = s.recent.filterNot { it.key == scan.key }) }
    }

    fun undo() {
        val last = undoStack.lastOrNull() ?: return
        _state.update { s -> s.copy(suggestion = s.suggestion?.takeIf { it.scan.key != last.key }) }
        viewModelScope.launch { removeScan(last) }
        synchronized(session) { session.reset() }
    }

    fun togglePause() {
        _state.update {
            when (it.status) {
                ScanStatus.READY -> it.copy(status = ScanStatus.PAUSED, liveName = null, liveSaved = false)
                ScanStatus.PAUSED -> it.copy(status = ScanStatus.READY)
                else -> it
            }
        }
        synchronized(session) { session.reset() }
    }

    fun setBoard(board: Board) = _state.update { it.copy(board = board) }
    fun toggleTorch() = _state.update { it.copy(torch = !it.torch, lighting = if (!it.torch && it.lighting == LightingHint.DARK) LightingHint.NONE else it.lighting) }

    override fun onCleared() {
        commits.close()
        if (createdDeck && deckId > 0) {
            val id = deckId
            c.appScope.launch { c.decks.deleteIfEmpty(id) }
        }
    }

    companion object {
        private const val MAX_RECENT = 30
        private const val CONFIDENT = 0.9
        private const val SUGGESTION_MS = 4500L
    }
}
