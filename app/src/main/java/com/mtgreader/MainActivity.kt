package com.mtgreader

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.mtgreader.ui.deck.DeckScreen
import com.mtgreader.ui.decks.DecksScreen
import com.mtgreader.ui.scanner.ScannerScreen
import com.mtgreader.ui.settings.SettingsScreen
import com.mtgreader.ui.theme.MtgReaderTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { MtgReaderTheme { AppNavigation() } }
    }
}

@Composable
private fun AppNavigation() {
    val nav = rememberNavController()
    NavHost(navController = nav, startDestination = "decks") {
        composable("decks") {
            DecksScreen(
                onOpenDeck = { nav.navigate("deck/$it") },
                onNewScan = { nav.navigate("scan/0") },
                onSettings = { nav.navigate("settings") },
            )
        }
        composable("scan/{deckId}", arguments = listOf(navArgument("deckId") { type = NavType.LongType })) { entry ->
            val initial = entry.arguments?.getLong("deckId") ?: 0L
            ScannerScreen(
                deckId = initial,
                onBack = { nav.popBackStack() },
                onDone = { deckId, hasCards ->
                    if (initial > 0 || !hasCards) {
                        nav.popBackStack()
                    } else {
                        nav.navigate("deck/$deckId") { popUpTo("decks") }
                    }
                },
                onOpenSettings = { nav.navigate("settings") },
            )
        }
        composable("deck/{deckId}", arguments = listOf(navArgument("deckId") { type = NavType.LongType })) { entry ->
            val deckId = entry.arguments?.getLong("deckId") ?: 0L
            DeckScreen(deckId = deckId, onBack = { nav.popBackStack() }, onScanMore = { nav.navigate("scan/$deckId") })
        }
        composable("settings") { SettingsScreen(onBack = { nav.popBackStack() }) }
    }
}
