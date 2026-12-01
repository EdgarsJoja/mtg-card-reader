package com.mtgreader.ui.scanner

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mtgreader.AppContainer
import com.mtgreader.data.db.Board
import com.mtgreader.scan.Detection
import com.mtgreader.scan.OcrLine
import com.mtgreader.scan.ScanSession
import com.mtgreader.scan.TextRegionExtractor
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ScanStatus { LOADING, READY, PAUSED, NO_DATA }

data class RecentScan(val key: Long, val entryId: Long, val name: String, val image: String?, val set: String, val board: Board)

data class ScannerUiState(
    val status: ScanStatus = ScanStatus.LOADING,
    val deckId: Long = 0,
    val deckName: String = "",
    val count: Int = 0,
    /** Card name recognized in the current frame, if any. */
    val liveName: String? = null,
    /** True when [liveName] is the card that was just saved. */
    val liveSaved: Boolean = false,
    val resolving: Int = 0,
    val recent: List<RecentScan> = emptyList(),
    val board: Board = Board.MAIN,
    val torch: Boolean = false,
    val sound: Boolean = true,
    val haptics: Boolean = true,
)

sealed interface ScanEvent {
    /** A card was committed by the state machine (fired immediately, before lookup). */
    data class Detected(val name: String) : ScanEvent
    data class Saved(val name: String) : ScanEvent
    data class LookupFailed(val name: String) : ScanEvent
}

class ScannerViewModel(private val c: AppContainer, initialDeckId: Long) : ViewModel() {

    private val _state = MutableStateFlow(ScannerUiState())
    val state: StateFlow<ScannerUiState> = _state

    private val _events = MutableSharedFlow<ScanEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<ScanEvent> = _events

    private val session = ScanSession()
    @Volatile private var extractor: TextRegionExtractor? = null
    private val commits = Channel<Pair<Detection, Board>>(Channel.UNLIMITED)
    private val undoStack = ArrayDeque<RecentScan>()
    private var nextKey = 0L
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
        val (committed, saved) = synchronized(session) {
            val commit = session.onFrame(detection, SystemClock.elapsedRealtime())
            commit to (detection != null && detection.name == session.lockedName)
        }
        val live = detection?.name
        if (live != _state.value.liveName || saved != _state.value.liveSaved) {
            _state.update { it.copy(liveName = live, liveSaved = saved) }
        }
        if (committed != null) {
            _events.tryEmit(ScanEvent.Detected(committed.name))
            commits.trySend(committed to _state.value.board)
        }
    }

    private suspend fun processCommits() {
        for ((detection, board) in commits) {
            _state.update { it.copy(resolving = it.resolving + 1) }
            val card = runCatching { c.cards.resolve(detection) }.getOrNull()
            if (card == null) {
                _events.emit(ScanEvent.LookupFailed(detection.name))
            } else {
                val entryId = c.decks.addCard(deckId, card, board)
                val scan = RecentScan(nextKey++, entryId, card.name, card.imageSmall, card.setCode.uppercase(), board)
                undoStack.addLast(scan)
                _state.update { it.copy(recent = (listOf(scan) + it.recent).take(MAX_RECENT)) }
                _events.emit(ScanEvent.Saved(card.name))
            }
            _state.update { it.copy(resolving = it.resolving - 1) }
        }
    }

    fun undo() {
        val last = undoStack.removeLastOrNull() ?: return
        viewModelScope.launch {
            c.decks.adjust(last.entryId, -1)
            _state.update { s -> s.copy(recent = s.recent.filterNot { it.key == last.key }) }
        }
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
    fun toggleTorch() = _state.update { it.copy(torch = !it.torch) }

    override fun onCleared() {
        commits.close()
        if (createdDeck && deckId > 0) {
            val id = deckId
            c.appScope.launch { c.decks.deleteIfEmpty(id) }
        }
    }

    companion object {
        private const val MAX_RECENT = 30
    }
}
