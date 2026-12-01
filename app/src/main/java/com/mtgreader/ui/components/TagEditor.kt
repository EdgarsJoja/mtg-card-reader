package com.mtgreader.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp

/** Pick existing tags or add new ones for a deck. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TagEditorDialog(current: List<String>, allTags: List<String>, onDismiss: () -> Unit, onSave: (List<String>) -> Unit) {
    val selected = remember { mutableStateListOf<String>().apply { addAll(current) } }
    val known = remember(allTags) { mutableStateListOf<String>().apply { addAll((allTags + current).distinctBy { it.lowercase() }) } }
    var text by remember { mutableStateOf("") }

    fun add() {
        val t = text.trim()
        if (t.isEmpty()) return
        val existing = known.firstOrNull { it.equals(t, ignoreCase = true) }
        val tag = existing ?: t.also { known += it }
        if (selected.none { it.equals(tag, ignoreCase = true) }) selected += tag
        text = ""
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tags") },
        text = {
            Column {
                if (known.isEmpty()) {
                    Text("No tags yet. Add one, e.g. \"Commander\" or \"For trade\".", style = MaterialTheme.typography.bodySmall)
                } else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        known.forEach { tag ->
                            val on = selected.any { it.equals(tag, ignoreCase = true) }
                            FilterChip(
                                selected = on,
                                onClick = { if (on) selected.removeAll { it.equals(tag, ignoreCase = true) } else selected += tag },
                                label = { Text(tag) },
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it.take(30) },
                        singleLine = true,
                        label = { Text("New tag") },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { add() }),
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    TextButton(onClick = { add() }, enabled = text.isNotBlank()) { Text("Add") }
                }
            }
        },
        confirmButton = { TextButton(onClick = { add(); onSave(selected.toList()) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

