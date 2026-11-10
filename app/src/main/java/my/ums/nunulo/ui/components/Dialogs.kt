package my.ums.nunulo.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import my.ums.nunulo.ui.theme.NunuColors
import my.ums.nunulo.ui.theme.NunuSpace
import my.ums.nunulo.ui.theme.NunuType

// The two shared pop-ups: a confirmation before anything is lost (Nielsen heuristics 3 and 5) and a short help
// sheet behind a "?" button (heuristic 10).

/**
 * Asks before a destructive action. [lossText] says exactly what will be lost; [confirmLabel] names the action
 * ("Delete", "Withdraw"), never just "OK". While [busy] the buttons are disabled so it cannot be sent twice.
 */
@Composable
fun ConfirmDialog(
    title: String,
    lossText: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    busy: Boolean = false,
    dismissLabel: String = "Cancel",
) {
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(title, style = NunuType.heading) },
        text = { Text(lossText, style = NunuType.body) },
        confirmButton = {
            TextButton(enabled = !busy, onClick = onConfirm) {
                Text(if (busy) "Working…" else confirmLabel, color = NunuColors.Danger, style = NunuType.body)
            }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = onDismiss) { Text(dismissLabel, style = NunuType.body) }
        },
    )
}

/** A "?" icon that opens a bottom sheet with a [title] and a few short [lines] explaining the screen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HelpButton(title: String, lines: List<String>) {
    var open by remember { mutableStateOf(false) }
    IconButton(onClick = { open = true }) {
        Icon(Icons.AutoMirrored.Filled.HelpOutline, contentDescription = "Help: $title")
    }
    if (open) {
        ModalBottomSheet(onDismissRequest = { open = false }, containerColor = NunuColors.Surface) {
            Column(
                verticalArrangement = Arrangement.spacedBy(NunuSpace.m),
                modifier = Modifier.fillMaxWidth().padding(horizontal = NunuSpace.xl).navigationBarsPadding(),
            ) {
                Text(title, style = NunuType.heading)
                lines.forEach { line ->
                    Row(horizontalArrangement = Arrangement.spacedBy(NunuSpace.s)) {
                        Text("•", style = NunuType.body, color = NunuColors.Primary)
                        Text(line, style = NunuType.body)
                    }
                }
                PrimaryButton("Got it", onClick = { open = false }, modifier = Modifier.padding(bottom = NunuSpace.l))
            }
        }
    }
}
