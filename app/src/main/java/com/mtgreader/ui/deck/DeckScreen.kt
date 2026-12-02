package com.mtgreader.ui.deck

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.Style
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.mtgreader.data.ImageUrls
import com.mtgreader.data.db.Board
import com.mtgreader.data.db.DeckEntryEntity
import com.mtgreader.export.DeckExporter
import com.mtgreader.export.ExportFormat
import com.mtgreader.ui.components.CardImage
import com.mtgreader.ui.components.CardShape
import com.mtgreader.ui.components.ColorPips
import com.mtgreader.ui.components.ManaCost
import com.mtgreader.ui.components.appViewModel
import com.mtgreader.ui.decks.RenameDialog
import kotlinx.coroutines.launch
import java.util.Locale
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material3.ExtendedFloatingActionButton
import com.mtgreader.ui.components.AddCardSheet
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Percent
import androidx.compose.material.icons.filled.WarningAmber
import com.mtgreader.decks.DrawOdds
import com.mtgreader.decks.Format
import com.mtgreader.decks.FormatResult
import com.mtgreader.decks.LegalityStatus
import com.mtgreader.ui.components.TagEditorDialog

private val EdgePadding = 16.dp
private val HeroHeight = 300.dp

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun DeckScreen(deckId: Long, onBack: () -> Unit, onScanMore: () -> Unit, openAdd: Boolean = false) {
    val vm = appViewModel(key = "deck-$deckId") { DeckViewModel(it, deckId) }
    val state by vm.state.collectAsStateWithLifecycle()
    // "New deck" opens straight into the add sheet; such a deck is discarded if left empty.
    var adding by rememberSaveable { mutableStateOf(openAdd) }
    val exit = {
        if (openAdd) vm.deleteIfEmpty()
        onBack()
    }
    var viewerId by remember { mutableStateOf<Long?>(null) }
    // Only the card being opened/closed takes part in the shared-element transition; registering
    // every thumbnail as a shared element makes list layout noticeably slower.
    var sharedId by remember { mutableStateOf<Long?>(null) }
    var printingFor by remember { mutableStateOf<DeckEntryEntity?>(null) }
    val gridState = rememberLazyGridState()
    val onPlay by vm.onPlay.collectAsStateWithLifecycle()

    /** Odds of drawing at least one copy of this card (all printings in the main deck). */
    fun oddsFor(e: DeckEntryEntity): String? {
        if (e.board != Board.MAIN || state.main < 7) return null
        val copies = state.mainCopiesByName[e.name] ?: 0
        return formatCardOdds(state.main, copies, onPlay)
    }

    SharedTransitionLayout {
        AnimatedContent(
            targetState = viewerId,
            transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(220)) },
            label = "viewer",
        ) { openId ->
            if (openId == null) {
                DeckContent(
                    vm = vm,
                    state = state,
                    gridState = gridState,
                    animatedScope = this@AnimatedContent,
                    onBack = exit,
                    onAddCard = { adding = true },
                    onScanMore = onScanMore,
                    sharedId = sharedId,
                    onOpen = { sharedId = it.id; viewerId = it.id },
                    onOpenCard = { name -> state.ordered.firstOrNull { it.name == name }?.let { sharedId = it.id; viewerId = it.id } },
                )
            } else {
                CardViewer(
                    entries = state.ordered,
                    startIndex = state.ordered.indexOfFirst { it.id == openId },
                    animatedScope = this@AnimatedContent,
                    onClose = { current -> sharedId = current?.id; viewerId = null },
                    onPlus = vm::increment,
                    onMinus = vm::decrement,
                    onMove = { vm.moveTo(it, if (it.board == Board.MAIN) Board.SIDE else Board.MAIN) },
                    onPrinting = { printingFor = it; vm.loadPrintings(it) },
                    onRemove = vm::remove,
                    odds = ::oddsFor,
                    printingsOf = vm::printingsOf,
                    onPlay = onPlay,
                    onTogglePlay = { vm.onPlay.value = it },
                )
            }
        }
    }

    printingFor?.let { entry -> PrintingSheet(vm, entry, onDismiss = { printingFor = null }) }

    BackHandler(enabled = openAdd && viewerId == null && !adding) { exit() }

    if (adding) {
        val notice by vm.notice.collectAsStateWithLifecycle()
        val board by vm.addBoard.collectAsStateWithLifecycle()
        AddCardSheet(
            search = vm.search,
            onAdd = { name, copies -> vm.addByName(name, copies) },
            onDismiss = { adding = false; vm.clearNotice() },
            title = "Add cards",
            inDeck = vm::copiesOf,
            board = board,
            onBoardChange = { vm.addBoard.value = it },
            notice = notice,
            onUndo = vm::undoAdd,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalSharedTransitionApi::class)
@Composable
private fun SharedTransitionScope.DeckContent(
    vm: DeckViewModel,
    state: DeckUiState,
    gridState: LazyGridState,
    animatedScope: AnimatedVisibilityScope,
    onBack: () -> Unit,
    onAddCard: () -> Unit,
    onScanMore: () -> Unit,
    sharedId: Long?,
    onOpen: (DeckEntryEntity) -> Unit,
    onOpenCard: (String) -> Unit,
) {
    var grid by rememberSaveable { mutableStateOf(false) }
    var editingTags by remember { mutableStateOf(false) }
    var formatSheet by remember { mutableStateOf<FormatResult?>(null) }
    var sectionOdds by remember { mutableStateOf<DeckSection?>(null) }
    val formats by vm.formats.collectAsStateWithLifecycle()
    val tags by vm.tags.collectAsStateWithLifecycle()
    val allTags by vm.allTags.collectAsStateWithLifecycle()
    val onPlay by vm.onPlay.collectAsStateWithLifecycle()
    var menu by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var exporting by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val barHeightPx = with(density) { 112.dp.toPx() }
    val heroPx = with(density) { HeroHeight.toPx() }

    // The bar floats transparently over the hero art and turns solid once the hero scrolls away.
    val solidBar by remember {
        derivedStateOf { gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > heroPx - barHeightPx }
    }
    val barColor by animateColorAsState(if (solidBar) MaterialTheme.colorScheme.surface else Color.Transparent, label = "bar")
    val barContent by animateColorAsState(if (solidBar) MaterialTheme.colorScheme.onSurface else Color.White, label = "barContent")
    val titleAlpha by animateFloatAsState(if (solidBar) 1f else 0f, label = "title")
    // The FAB shrinks to an icon once the user scrolls into the card list.
    val fabCollapsed by remember { derivedStateOf { gridState.firstVisibleItemIndex > 2 } }

    // Item indices of section headers, for the "jump to section" chips.
    val hasCards = state.sections.isNotEmpty()
    val headerIndex = remember(state.sections, state.stats) {
        // hero, stats, formats, draw odds, jump chips
        var idx = if (hasCards) 5 else 2
        state.sections.associate { s -> (s.title to idx).also { idx += 1 + s.entries.size } }
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) { Box(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            state = gridState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = EdgePadding, end = EdgePadding, bottom = 40.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(if (grid) 14.dp else 0.dp),
        ) {
            fullWidth("hero") {
                Hero(state, tags, Modifier.bleed(EdgePadding), onRename = { renaming = true }, onEditTags = { editingTags = true })
            }
            if (hasCards) {
                fullWidth("stats") {
                    state.stats?.let { DeckStatsCard(it, Modifier.padding(top = 4.dp)) }
                }
                fullWidth("formats") {
                    FormatsRow(formats, Modifier.bleed(EdgePadding), onOpen = { formatSheet = it })
                }
                fullWidth("odds") {
                    val stats = state.stats
                    if (stats != null) {
                        DrawOddsCard(
                            deckSize = state.main,
                            lands = stats.lands,
                            maxSpellValue = stats.curve.indexOfLast { it > 0 }.coerceAtLeast(1),
                            onPlay = onPlay,
                            onTogglePlay = { vm.onPlay.value = it },
                        )
                    }
                }
                fullWidth("jump") {
                    Row(
                        Modifier.bleed(EdgePadding).horizontalScroll(rememberScrollState()).padding(horizontal = EdgePadding, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        state.sections.forEach { section ->
                            AssistChip(
                                onClick = {
                                    scope.launch {
                                        gridState.animateScrollToItem(headerIndex.getValue(section.title))
                                        gridState.animateScrollBy(-barHeightPx)
                                    }
                                },
                                label = { Text("${section.title} ${section.count}") },
                            )
                        }
                    }
                }
            } else if (state.loaded) {
                fullWidth("empty") {
                    Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Outlined.Style, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(8.dp))
                        Text("This deck is empty", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = onScanMore) {
                                Icon(Icons.Default.CameraAlt, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Scan cards")
                            }
                            OutlinedButton(onClick = onAddCard) {
                                Icon(Icons.Default.Keyboard, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Add by name")
                            }
                        }
                    }
                }
            }
            state.sections.forEach { section ->
                fullWidth("h-${section.title}") {
                    val canOdds = section.title != "Sideboard" && state.main >= 7
                    Row(
                        Modifier.padding(top = 12.dp).clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = canOdds) { sectionOdds = section }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "${section.title} · ${section.count}",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        if (canOdds) {
                            Spacer(Modifier.width(6.dp))
                            Icon(Icons.Default.Percent, "Draw odds", Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
                if (grid) {
                    items(section.entries, key = { it.id }) { e ->
                        GridCard(e, animatedScope, shared = e.id == sharedId, onClick = { onOpen(e) }, modifier = Modifier.animateItem())
                    }
                } else {
                    items(section.entries, key = { it.id }, span = { GridItemSpan(maxLineSpan) }) { e ->
                        EntryRow(
                            e, animatedScope, shared = e.id == sharedId,
                            onClick = { onOpen(e) },
                            onPlus = { vm.increment(e) },
                            onMinus = { vm.decrement(e) },
                            printings = state.printingGroups[e.id]?.size ?: 1,
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
            }
        }

        TopAppBar(
            title = { Text(state.name, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.graphicsLayer { alpha = titleAlpha }) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            actions = {
                IconButton(onClick = { grid = !grid }) {
                    Icon(if (grid) Icons.AutoMirrored.Filled.ViewList else Icons.Default.GridView, if (grid) "List view" else "Grid view")
                }
                IconButton(onClick = onScanMore) { Icon(Icons.Default.CameraAlt, "Scan more cards") }
                IconButton(onClick = { exporting = true }, enabled = hasCards) { Icon(Icons.Default.IosShare, "Export") }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "More") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Rename") }, leadingIcon = { Icon(Icons.Default.Edit, null) }, onClick = { menu = false; renaming = true })
                        DropdownMenuItem(text = { Text("Tags") }, leadingIcon = { Icon(Icons.AutoMirrored.Filled.Label, null) }, onClick = { menu = false; editingTags = true })
                        DropdownMenuItem(text = { Text("Delete deck") }, leadingIcon = { Icon(Icons.Default.Delete, null) }, onClick = { menu = false; deleting = true })
                    }
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = barColor,
                navigationIconContentColor = barContent,
                actionIconContentColor = barContent,
                titleContentColor = barContent,
            ),
        )

        if (hasCards) {
            ExtendedFloatingActionButton(
                onClick = onAddCard,
                expanded = !fabCollapsed,
                icon = { Icon(Icons.Default.Add, null) },
                text = { Text("Add card") },
                modifier = Modifier.align(Alignment.BottomEnd).windowInsetsPadding(WindowInsets.navigationBars).padding(16.dp),
            )
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.navigationBars))
    } }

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
    if (editingTags) {
        TagEditorDialog(tags, allTags, onDismiss = { editingTags = false }) { vm.setTags(it); editingTags = false }
    }
    formatSheet?.let { r ->
        FormatSheet(r, onDismiss = { formatSheet = null }, onCard = { name -> formatSheet = null; onOpenCard(name) })
    }
    sectionOdds?.let { section ->
        AlertDialog(
            onDismissRequest = { sectionOdds = null },
            title = { Text("Any of ${section.title}") },
            text = {
                Column {
                    Text("${section.count} cards in ${state.main}, ${if (onPlay) "on the play" else "on the draw"}:")
                    Spacer(Modifier.height(8.dp))
                    DrawOdds.cardOdds(state.main, section.count, onPlay).forEach { (label, p) ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                            Text(if (label == "Hand") "Opening hand" else "By turn ${label.drop(1)}", Modifier.weight(1f))
                            Text(pct(p), fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { sectionOdds = null }) { Text("Close") } },
        )
    }
    if (exporting) ExportSheet(vm, state.name, onDismiss = { exporting = false }, onMessage = { msg -> scope.launch { snackbar.showSnackbar(msg) } })
}

private fun androidx.compose.foundation.lazy.grid.LazyGridScope.fullWidth(key: String, content: @Composable () -> Unit) =
    item(key = key, span = { GridItemSpan(maxLineSpan) }) { content() }

/** Lets a full-width grid item ignore the grid's horizontal content padding (edge-to-edge). */
private fun Modifier.bleed(horizontal: Dp) = layout { measurable, constraints ->
    val extra = (horizontal * 2).roundToPx()
    val width = constraints.maxWidth + extra
    val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
    layout(constraints.maxWidth, placeable.height) { placeable.place(-extra / 2, 0) }
}

@Composable
private fun Hero(state: DeckUiState, tags: List<String>, modifier: Modifier, onRename: () -> Unit, onEditTags: () -> Unit) {
    val surface = MaterialTheme.colorScheme.surface
    Box(modifier.fillMaxWidth().height(HeroHeight)) {
        val art = ImageUrls.artCrop(state.keyCard?.imageNormal)
        if (art != null) {
            AsyncImage(model = art, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
        } else {
            Box(
                Modifier.matchParentSize().background(
                    Brush.linearGradient(listOf(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.tertiaryContainer)),
                ),
            )
        }
        Box(
            Modifier.matchParentSize().background(
                Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 0.55f),
                    0.3f to Color.Transparent,
                    0.62f to surface.copy(alpha = 0.55f),
                    1f to surface,
                ),
            ),
        )
        Column(Modifier.align(Alignment.BottomStart).padding(horizontal = EdgePadding, vertical = 8.dp)) {
            Text(
                state.name,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clickable(onClick = onRename),
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (state.colors.isNotEmpty()) ColorPips(state.colors)
                HeroPill("${state.main} main")
                if (state.side > 0) HeroPill("${state.side} side")
                if (state.priceUsd > 0) HeroPill(String.format(Locale.US, "$%.2f", state.priceUsd))
            }
            if (tags.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Row(
                    Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onEditTags),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    tags.forEach { TagPill(it) }
                }
            }
            state.keyCard?.let {
                Spacer(Modifier.height(4.dp))
                Text(
                    "Art: ${it.name}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun HeroPill(text: String) {
    Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.secondaryContainer) {
        Text(text, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun SharedTransitionScope.EntryRow(
    entry: DeckEntryEntity,
    animatedScope: AnimatedVisibilityScope,
    shared: Boolean,
    onClick: () -> Unit,
    onPlus: () -> Unit,
    onMinus: () -> Unit,
    printings: Int = 1,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CardImage(
            entry.imageSmall, entry.name,
            Modifier
                .then(sharedCard(shared, entry.id, animatedScope))
                .width(44.dp).height(62.dp),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${entry.quantity}×", fontWeight = FontWeight.Bold, modifier = Modifier.padding(end = 6.dp))
                Text(entry.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
            }
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ManaCost(entry.manaCost, size = 14.dp)
                Text(
                    if (printings > 1) "$printings printings" else "${entry.setCode.uppercase()} #${entry.collectorNumber}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        IconButton(onClick = onMinus) { Icon(Icons.Default.Remove, "Remove one") }
        IconButton(onClick = onPlus) { Icon(Icons.Default.Add, "Add one") }
    }
}

/** Shared-element modifier for the one card that is animating to/from the viewer; a no-op otherwise. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun SharedTransitionScope.sharedCard(enabled: Boolean, id: Long, animatedScope: AnimatedVisibilityScope): Modifier =
    if (enabled) {
        Modifier.sharedElement(rememberSharedContentState("card-$id"), animatedVisibilityScope = animatedScope)
    } else {
        Modifier
    }

/** Card image in "binder" view; extra copies peek out behind it like a small stack. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun SharedTransitionScope.GridCard(
    entry: DeckEntryEntity,
    animatedScope: AnimatedVisibilityScope,
    shared: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = CardShape
    Column(modifier.clickable(onClick = onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(63f / 88f)) {
            val layers = (entry.quantity - 1).coerceIn(0, 2)
            for (i in layers downTo 1) {
                Box(
                    Modifier
                        .matchParentSize()
                        .graphicsLayer {
                            translationX = (4 * i).dp.toPx()
                            translationY = (-3 * i).dp.toPx()
                            rotationZ = 3f * i
                        }
                        .clip(shape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape),
                )
            }
            CardImage(
                entry.imageNormal ?: entry.imageSmall, entry.name,
                Modifier
                    .then(sharedCard(shared, entry.id, animatedScope))
                    .matchParentSize(),
            )
            if (entry.quantity > 1) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    shadowElevation = 3.dp,
                    modifier = Modifier.align(Alignment.BottomEnd).offset(x = 4.dp, y = 4.dp),
                ) {
                    Text(
                        "×${entry.quantity}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(entry.name, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PrintingSheet(vm: DeckViewModel, entry: DeckEntryEntity, onDismiss: () -> Unit) {
    val printings by vm.printings.collectAsStateWithLifecycle()
    val grouped = remember(entry) { vm.printingsOf(entry) != null }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Choose printing · ${entry.name}", style = MaterialTheme.typography.titleMedium)
            if (grouped) {
                Text(
                    "Applies to all ${entry.quantity} copies",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(12.dp))
            val list = printings
            when {
                list == null -> CircularProgressIndicator(Modifier.padding(24.dp))
                list.isEmpty() -> Text("No other printings found (offline?)", Modifier.padding(24.dp))
                else -> LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 8.dp)) {
                    items(list, key = { it.id }) { card ->
                        val selected = !grouped && card.id == entry.cardId
                        Column(
                            Modifier.width(110.dp).clickable { vm.changePrinting(entry, card); onDismiss() },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            CardImage(
                                card.imageSmall, card.name,
                                Modifier.width(110.dp).height(153.dp).then(
                                    if (selected) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, CardShape) else Modifier,
                                ),
                            )
                            Text(
                                "${card.setCode.uppercase()} #${card.collectorNumber}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            )
                            Text(card.setName, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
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

@Composable
private fun TagPill(tag: String) {
    Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.tertiaryContainer, contentColor = MaterialTheme.colorScheme.onTertiaryContainer) {
        Text("#$tag", style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
    }
}

/** One chip per format; status is shown by icon and text, never colour alone. */
@Composable
private fun FormatsRow(results: List<FormatResult>?, modifier: Modifier, onOpen: (FormatResult) -> Unit) {
    Row(
        modifier.horizontalScroll(rememberScrollState()).padding(horizontal = EdgePadding, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (results == null) {
            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
            Text("Checking formats…", style = MaterialTheme.typography.labelMedium)
            return@Row
        }
        results.forEach { r ->
            AssistChip(
                onClick = { onOpen(r) },
                label = {
                    Text(
                        when (r.status) {
                            LegalityStatus.LEGAL -> r.format.label
                            LegalityStatus.ISSUES -> "${r.format.label} · ${r.issues.size}"
                            LegalityStatus.UNKNOWN -> "${r.format.label} · ?"
                        },
                    )
                },
                leadingIcon = {
                    when (r.status) {
                        LegalityStatus.LEGAL -> Icon(Icons.Default.CheckCircle, "Legal", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                        LegalityStatus.ISSUES -> Icon(Icons.Default.WarningAmber, "Not legal", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.error)
                        LegalityStatus.UNKNOWN -> Icon(Icons.AutoMirrored.Filled.HelpOutline, "Unknown", Modifier.size(18.dp))
                    }
                },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FormatSheet(r: FormatResult, onDismiss: () -> Unit, onCard: (String) -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).navigationBarsPadding()) {
            Text(
                when (r.status) {
                    LegalityStatus.LEGAL -> "Legal in ${r.format.label}"
                    LegalityStatus.ISSUES -> "${r.format.label}: ${r.issues.size} issue" + if (r.issues.size == 1) "" else "s"
                    LegalityStatus.UNKNOWN -> "${r.format.label}: couldn't verify every card"
                },
                style = MaterialTheme.typography.titleLarge,
            )
            Spacer(Modifier.height(12.dp))
            r.issues.forEach { issue ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = issue.cardName != null) { issue.cardName?.let(onCard) }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Default.WarningAmber, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.width(10.dp))
                    Text(issue.message, style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (r.unknownCards.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "No legality data for: ${r.unknownCards.joinToString()}. Connect to the internet or update offline data.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (r.format == Format.COMMANDER) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "Commander color identity isn't checked yet. Main and sideboard together are treated as the 100 cards.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
