package my.ums.nunulo.ui.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import my.ums.nunulo.ui.theme.NunuColors

// Small building blocks shared by the admin screens (admin home, sources tab and plant edit form):
// a labelled text field, a tappable checkbox row, a "are you sure?" dialog, and helpers for
// turning user input and database errors into what the app stores or shows.

/** The earliest publication year accepted for a source. */
internal const val EARLIEST_SOURCE_YEAR = 1800

/**
 * Refusal messages raised by database functions/triggers that are worth showing to the user as-is.
 * Anything else is replaced by a friendly fallback so raw SQL errors never reach the screen.
 */
private val KNOWN_DB_REFUSALS = listOf(
    "This plant has sightings",
    "A plant would be left without a source",
    "Only admins",
    "Only your own pending sightings",
    "The app needs at least one admin",
    "needs an approved expert application",
    "Only a credentialed expert",
    "already been decided",
    "cannot be made an expert",
    "Say how the credentials were checked",
)

/** The first line of a database error that matches a known refusal (e.g. raised by an RPC), or [fallback]. */
internal fun dbMessage(e: Throwable, fallback: String): String {
    val lines = e.message.orEmpty().lineSequence()
    val refusal = lines.firstOrNull { line -> KNOWN_DB_REFUSALS.any { it in line } }
    return refusal?.trim() ?: fallback
}

/** The trimmed text, or null when it is empty, so optional fields are stored as NULL rather than "". */
internal fun String.trimOrNull(): String? = trim().takeIf { it.isNotEmpty() }

/** A full-width text field with a label; [multi] lets it grow to several lines. */
@Composable
internal fun Field(label: String, value: String, multi: Boolean = false, onChange: (String) -> Unit) {
    OutlinedTextField(
        value,
        onChange,
        label = { Text(label) },
        singleLine = !multi,
        minLines = if (multi) 2 else 1,
        modifier = Modifier.fillMaxWidth(),
    )
}

/**
 * A checkbox with its label. The whole row is the touch target (toggleable with the Checkbox role),
 * which is easier to tap and reads correctly with a screen reader.
 */
@Composable
internal fun CheckRow(text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = onChange)
            .padding(vertical = 10.dp),
    ) {
        Checkbox(checked, onCheckedChange = null)
        Text(text, fontSize = 14.sp)
    }
}

/** A confirmation dialog for destructive actions; the confirm button is shown in the danger colour. */
@Composable
internal fun ConfirmDialog(title: String, text: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirm, color = NunuColors.Danger) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
