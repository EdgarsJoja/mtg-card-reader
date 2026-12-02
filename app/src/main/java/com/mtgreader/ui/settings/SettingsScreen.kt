package com.mtgreader.ui.settings

import android.Manifest
import android.os.Build
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DarkMode as DarkModeIcon
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import com.mtgreader.data.AppTheme
import com.mtgreader.data.DarkMode
import com.mtgreader.ui.theme.ManaPalette
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.mtgreader.AppContainer
import com.mtgreader.data.Settings
import com.mtgreader.data.scryfall.BulkDownloadWorker
import com.mtgreader.scan.Sensitivity
import com.mtgreader.ui.components.appViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

data class DownloadState(val running: Boolean, val progress: Int, val error: String?)

class SettingsViewModel(private val c: AppContainer, context: Context) : ViewModel() {
    val settings = c.settings.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), Settings())

    val download = WorkManager.getInstance(context).getWorkInfosForUniqueWorkFlow(BulkDownloadWorker.WORK_NAME)
        .map { infos ->
            val info = infos.firstOrNull()
            when (info?.state) {
                WorkInfo.State.RUNNING, WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED ->
                    DownloadState(true, info.progress.getInt(BulkDownloadWorker.KEY_PROGRESS, 0), null)
                WorkInfo.State.FAILED -> DownloadState(false, 0, info.outputData.getString(BulkDownloadWorker.KEY_ERROR) ?: "Download failed")
                else -> DownloadState(false, 0, null)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DownloadState(false, 0, null))

    fun setTheme(t: AppTheme) = viewModelScope.launch { c.settings.setTheme(t) }
    fun setDarkMode(m: DarkMode) = viewModelScope.launch { c.settings.setDarkMode(m) }
    fun setSensitivity(s: Sensitivity) = viewModelScope.launch { c.settings.setSensitivity(s) }
    fun setSound(on: Boolean) = viewModelScope.launch { c.settings.setSound(on) }
    fun setHaptics(on: Boolean) = viewModelScope.launch { c.settings.setHaptics(on) }
    fun setGroupBasicLands(on: Boolean) = viewModelScope.launch { c.settings.setGroupBasicLands(on) }
    fun setWifiOnly(on: Boolean) = viewModelScope.launch { c.settings.setWifiOnly(on) }

    fun startDownload(context: Context) = BulkDownloadWorker.enqueue(context.applicationContext, settings.value.wifiOnlyDownload)
    fun cancelDownload(context: Context) = BulkDownloadWorker.cancel(context.applicationContext)

    fun deleteOfflineData() = viewModelScope.launch {
        c.db.cardDao().deleteAllBulk()
        c.settings.setOfflineData(null)
        c.cards.invalidateIndex()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val vm = appViewModel { SettingsViewModel(it, context.applicationContext) }
    val s by vm.settings.collectAsStateWithLifecycle()
    val dl by vm.download.collectAsStateWithLifecycle()
    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { vm.startDownload(context) }

    fun download() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            vm.startDownload(context)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            AppearanceCard(s.theme, s.darkMode, onTheme = vm::setTheme, onDarkMode = vm::setDarkMode)

            ElevatedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("Offline card data", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    val offline = s.offline
                    Text(
                        if (offline == null) {
                            "Not downloaded. Cards are looked up online via Scryfall (results are cached)."
                        } else {
                            "${"%,d".format(offline.cardCount)} printings · Scryfall data from ${offline.scryfallUpdatedAt.take(10)}\n" +
                                "Imported " + DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(offline.importedAt)) +
                                ". Scanning works without internet."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Download is roughly 500 MB (streamed, not stored); the local database takes about 60 MB.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                    if (dl.running) {
                        LinearProgressIndicator(progress = { dl.progress / 100f }, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(6.dp))
                        Row {
                            Text(if (dl.progress == 0) "Waiting for network…" else "Downloading & importing… ${dl.progress}%", Modifier.weight(1f))
                            TextButton(onClick = { vm.cancelDownload(context) }) { Text("Cancel") }
                        }
                    } else {
                        dl.error?.let {
                            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                            Spacer(Modifier.height(8.dp))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { download() }) {
                                Icon(if (offline == null) Icons.Default.CloudDownload else Icons.Default.Refresh, null)
                                Spacer(Modifier.width(6.dp))
                                Text(if (offline == null) "Download" else "Update")
                            }
                            if (offline != null) {
                                OutlinedButton(onClick = vm::deleteOfflineData) {
                                    Icon(Icons.Default.Delete, null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Delete")
                                }
                            }
                        }
                    }
                    ListItem(
                        headlineContent = { Text("Download on Wi-Fi only") },
                        trailingContent = { Switch(checked = s.wifiOnlyDownload, onCheckedChange = vm::setWifiOnly) },
                    )
                }
            }

            ElevatedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("Scanning", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "How long a card must be steady before it's saved, and how long it must leave the view before the same card counts again.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        Sensitivity.entries.forEachIndexed { i, opt ->
                            SegmentedButton(
                                selected = s.sensitivity == opt,
                                onClick = { vm.setSensitivity(opt) },
                                shape = SegmentedButtonDefaults.itemShape(i, Sensitivity.entries.size),
                            ) { Text(opt.label) }
                        }
                    }
                    ListItem(
                        headlineContent = { Text("Sound on scan") },
                        trailingContent = { Switch(checked = s.sound, onCheckedChange = vm::setSound) },
                    )
                    ListItem(
                        headlineContent = { Text("Vibrate on scan") },
                        trailingContent = { Switch(checked = s.haptics, onCheckedChange = vm::setHaptics) },
                    )
                    ListItem(
                        headlineContent = { Text("Group basic lands") },
                        supportingContent = { Text("Show one row per basic land regardless of printing") },
                        trailingContent = { Switch(checked = s.groupBasicLands, onCheckedChange = vm::setGroupBasicLands) },
                    )
                }
            }

            Text(
                "Card data and images © Wizards of the Coast, provided by Scryfall. This app is not affiliated with either.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}


@Composable
private fun AppearanceCard(theme: AppTheme, darkMode: DarkMode, onTheme: (AppTheme) -> Unit, onDarkMode: (DarkMode) -> Unit) {
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = 16.dp)) {
            Text("Appearance", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 16.dp))
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                AppTheme.entries.forEach { t ->
                    ThemeSwatch(t, selected = t == theme, onClick = { onTheme(t) })
                }
            }
            if (theme == AppTheme.DEFAULT) {
                Text(
                    "Uses your wallpaper colors on Android 12+",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            Spacer(Modifier.height(12.dp))
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                DarkMode.entries.forEachIndexed { i, m ->
                    SegmentedButton(
                        selected = darkMode == m,
                        onClick = { onDarkMode(m) },
                        shape = SegmentedButtonDefaults.itemShape(i, DarkMode.entries.size),
                        icon = {},
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                when (m) {
                                    DarkMode.SYSTEM -> Icons.Default.BrightnessAuto
                                    DarkMode.LIGHT -> Icons.Default.LightMode
                                    DarkMode.DARK -> Icons.Default.DarkModeIcon
                                },
                                null,
                                Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(m.label)
                        }
                    }
                }
            }
        }
    }
}

/** Round swatch split diagonally into the theme's primary and primary-container colours. */
@Composable
private fun ThemeSwatch(theme: AppTheme, selected: Boolean, onClick: () -> Unit) {
    val context = LocalContext.current
    val (main, container) = remember(theme) {
        ManaPalette.swatch(theme)?.let { (p, c) -> Color(p) to Color(c) }
            ?: if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                dynamicLightColorScheme(context).let { it.primary to it.primaryContainer }
            } else {
                Color(0xFF5B3FA8) to Color(0xFFE8DDFF)
            }
    }
    val ring = MaterialTheme.colorScheme.primary
    val ringWidth by animateDpAsState(if (selected) 3.dp else 0.dp, label = "ring")
    Column(
        Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp)
            .semantics { this.selected = selected },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(60.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(60.dp)) {
                val inset = 5.dp.toPx()
                val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
                drawArc(main, 135f, 180f, useCenter = true, topLeft = Offset(inset, inset), size = arcSize)
                drawArc(container, -45f, 180f, useCenter = true, topLeft = Offset(inset, inset), size = arcSize)
                if (ringWidth > 0.dp) drawCircle(ring, radius = size.minDimension / 2 - ringWidth.toPx() / 2, style = Stroke(ringWidth.toPx()))
            }
            if (selected) {
                Box(
                    Modifier.size(22.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surface),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Default.Check, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            theme.label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        )
    }
}
