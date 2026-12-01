package com.mtgreader

import android.content.Context
import com.mtgreader.data.CardRepository
import com.mtgreader.data.DeckRepository
import com.mtgreader.data.SettingsRepository
import com.mtgreader.data.db.AppDatabase
import com.mtgreader.data.scryfall.ScryfallClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Dispatchers

/** Manual dependency container, created once in [MtgReaderApp]. */
class AppContainer(context: Context) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val db = AppDatabase.create(context)
    val scryfall = ScryfallClient()
    val settings = SettingsRepository(context)
    val cards = CardRepository(db.cardDao(), scryfall, context.filesDir)
    val decks = DeckRepository(db.deckDao())
}
