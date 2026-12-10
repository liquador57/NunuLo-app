package my.ums.nunulo.ui.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Science
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import my.ums.nunulo.data.remote.ExpertForm
import my.ums.nunulo.data.remote.ExpertProfileDto
import my.ums.nunulo.data.remote.ProfileDto
import my.ums.nunulo.ui.components.IconPill
import my.ums.nunulo.ui.components.PrimaryButton
import my.ums.nunulo.ui.components.SecondaryButton
import my.ums.nunulo.ui.components.SectionCard
import my.ums.nunulo.ui.expert.DEMO_EXPERT_LABEL
import my.ums.nunulo.ui.expert.EMPTY_EXPERT_FORM
import my.ums.nunulo.ui.expert.EXPERT_NOTE_MAX
import my.ums.nunulo.ui.expert.ExpertFormFields
import my.ums.nunulo.ui.expert.expertByline
import my.ums.nunulo.ui.expert.validateExpertForm
import my.ums.nunulo.ui.theme.NunuColors
import my.ums.nunulo.ui.theme.NunuSpace
import my.ums.nunulo.ui.theme.NunuType

// Admin → Experts tab: every expert application, the approve/reject decision (which must say how the credentials
// were checked), and "Add an expert" for entering someone's details on their behalf.

/** Experts tab: waiting applications first, then the rest. */
internal fun LazyListScope.expertsTab(
    applications: List<ExpertProfileDto>,
    onDecide: (ExpertProfileDto, approve: Boolean) -> Unit,
    onAdd: () -> Unit,
) {
    if (applications.isEmpty()) {
        item {
            Text(
                "No expert applications yet. Experts can apply from Me → Apply to review as an expert, " +
                    "or you can enter their details for them.",
                color = NunuColors.TextSecondary, style = NunuType.body,
            )
        }
    }
    // "pending" sorts first so what needs a decision is always at the top.
    items(applications.sortedBy { if (it.status == "pending") 0 else 1 }, key = { it.userId }) { a ->
        ExpertApplicationCard(a, onDecide)
    }
    item { SecondaryButton("Add an expert", onClick = onAdd) }
}

@Composable
private fun ExpertApplicationCard(a: ExpertProfileDto, onDecide: (ExpertProfileDto, Boolean) -> Unit) {
    SectionCard {
        Row(horizontalArrangement = Arrangement.spacedBy(NunuSpace.s)) {
            Text(
                listOfNotNull(a.title, a.fullName).joinToString(" "),
                style = NunuType.bodyStrong, modifier = Modifier.weight(1f),
            )
            when (a.status) {
                "pending" -> IconPill(Icons.Filled.Schedule, "Waiting", NunuColors.WarningSoft, NunuColors.Warning)
                "approved" -> IconPill(Icons.Filled.CheckCircle, "Approved", NunuColors.SuccessSoft, NunuColors.Success)
                else -> IconPill(Icons.Filled.Block, a.status.replaceFirstChar { it.uppercase() }, NunuColors.DangerSoft, NunuColors.Danger)
            }
        }
        Text(
            listOfNotNull(a.qualification, a.affiliation, a.specialty).joinToString(" · "),
            style = NunuType.small, color = NunuColors.TextSecondary,
        )
        if (a.isDemo) {
            IconPill(Icons.Filled.Science, "Placeholder", NunuColors.InfoSoft, NunuColors.Info)
            Text("Shown everywhere as \"$DEMO_EXPERT_LABEL\".", style = NunuType.small, color = NunuColors.TextSecondary)
        } else {
            Text(
                "Shown as: ${expertByline(a.title, a.fullName, a.affiliation, false)}",
                style = NunuType.small, color = NunuColors.TextSecondary,
            )
        }
        Text("Proof (admins only): ${a.evidence ?: "none given"}", style = NunuType.small)
        if (a.enteredBy != null) Text("Entered by an admin on their behalf.", style = NunuType.small, color = NunuColors.TextSecondary)
        a.verificationNote?.let { Text("How it was checked: $it", style = NunuType.small) }
        if (a.status == "pending") {
            Row(horizontalArrangement = Arrangement.spacedBy(NunuSpace.s)) {
                PrimaryButton("Approve", onClick = { onDecide(a, true) }, modifier = Modifier.weight(1f))
                SecondaryButton("Reject", onClick = { onDecide(a, false) }, modifier = Modifier.weight(1f))
            }
        }
    }
}

/**
 * The approve/reject dialog. The note is required: an expert's status is only as good as the record of how it
 * was checked. The button stays disabled, with the reason shown, until something is written.
 */
@Composable
internal fun DecideExpertDialog(
    application: ExpertProfileDto,
    approve: Boolean,
    onConfirm: (note: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var note by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (approve) "Approve ${application.fullName}?" else "Reject ${application.fullName}?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(NunuSpace.s)) {
                Text(
                    if (approve) "They will be able to confirm sightings, approve local names, label claims and sign off library entries."
                    else "They will be told why, and can correct their details and apply again.",
                    style = NunuType.body,
                )
                OutlinedTextField(
                    note, { note = it.take(EXPERT_NOTE_MAX) },
                    label = { Text(if (approve) "How did you check these credentials?" else "Why is it not approved?") },
                    minLines = 2, modifier = Modifier.fillMaxWidth(),
                )
                if (note.isBlank()) {
                    Text("Write this before you continue.", style = NunuType.small, color = NunuColors.TextSecondary)
                }
            }
        },
        confirmButton = {
            TextButton(enabled = note.isNotBlank(), onClick = { onConfirm(note) }) {
                Text(if (approve) "Approve" else "Reject", color = if (approve) NunuColors.Primary else NunuColors.Danger)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/**
 * "Add an expert": the admin picks an existing account and fills in the same form the expert would. It creates a
 * waiting application, which the admin then approves with a note like any other. [candidates] are citizens only.
 */
@Composable
internal fun AddExpertDialog(
    candidates: List<ProfileDto>,
    onSave: (user: ProfileDto, form: ExpertForm, isDemo: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var user by remember { mutableStateOf<ProfileDto?>(null) }
    var form by remember { mutableStateOf(EMPTY_EXPERT_FORM) }
    var isDemo by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add an expert") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(NunuSpace.s),
                modifier = Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
            ) {
                Text("Whose account is it? They must have signed up first.", style = NunuType.small)
                if (candidates.isEmpty()) {
                    Text("No citizen accounts to choose from.", style = NunuType.small, color = NunuColors.TextSecondary)
                }
                candidates.forEach { c ->
                    FilterChip(user?.id == c.id, { user = c }, label = { Text(c.displayName) })
                }
                ExpertFormFields(form, onChange = { form = it })
                CheckRow("Demo placeholder account (not a real expert)", isDemo) { isDemo = it }
                error?.let { Text(it, color = NunuColors.Danger, style = NunuType.small) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val chosen = user
                error = if (chosen == null) "Choose the account first." else validateExpertForm(form)
                if (error == null && chosen != null) onSave(chosen, form, isDemo)
            }) { Text("Save as waiting") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
