package com.mtgreader

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.mtgreader.data.AppTheme
import com.mtgreader.data.DarkMode
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import com.mtgreader.ui.deck.DeckScreen
import com.mtgreader.ui.decks.DecksScreen
import com.mtgreader.ui.scanner.ScannerScreen
import com.mtgreader.ui.settings.SettingsScreen
import com.mtgreader.ui.theme.MtgReaderTheme
import com.mtgreader.ui.theme.isDark

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Only theme-related settings: other settings writes (sort order, export format, …) must
        // not recompose the whole app through the theme.
        val appearance = (application as MtgReaderApp).container.settings.settings
            .map { it.theme to it.darkMode }
            .distinctUntilChanged()
        setContent {
            // Render nothing until settings are read (one frame) so the theme never flashes.
            val current by appearance.collectAsStateWithLifecycle<Pair<AppTheme, DarkMode>?>(initialValue = null)
            val s = current
            if (s != null) {
                val (theme, darkMode) = s
                val dark = isDark(darkMode)
                LaunchedEffect(dark) {
                    // Keep status/navigation bar icons readable when the app's dark mode differs from the system's.
                    val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                }
                MtgReaderTheme(theme = theme, darkMode = darkMode) {
                    // Root surface: every screen inherits onBackground as its default text/icon colour.
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { AppNavigation() }
                }
            }
        }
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
                onNewDeck = { nav.navigate("deck/$it?add=true") },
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
        composable(
            "deck/{deckId}?add={add}",
            arguments = listOf(
                navArgument("deckId") { type = NavType.LongType },
                navArgument("add") { type = NavType.BoolType; defaultValue = false },
            ),
        ) { entry ->
            val deckId = entry.arguments?.getLong("deckId") ?: 0L
            DeckScreen(
                deckId = deckId,
                openAdd = entry.arguments?.getBoolean("add") ?: false,
                onBack = { nav.popBackStack() },
                onScanMore = { nav.navigate("scan/$deckId") },
            )
        }
        composable("settings") { SettingsScreen(onBack = { nav.popBackStack() }) }
    }
}
