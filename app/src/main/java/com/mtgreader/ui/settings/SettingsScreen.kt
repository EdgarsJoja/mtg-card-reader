package com.mtgreader.ui.settings

import android.Manifest
import android.content.Context
import android.os.Build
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

    fun setSensitivity(s: Sensitivity) = viewModelScope.launch { c.settings.setSensitivity(s) }
    fun setSound(on: Boolean) = viewModelScope.launch { c.settings.setSound(on) }
    fun setHaptics(on: Boolean) = viewModelScope.launch { c.settings.setHaptics(on) }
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

