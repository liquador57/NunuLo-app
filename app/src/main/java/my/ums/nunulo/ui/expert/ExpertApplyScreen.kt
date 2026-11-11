package my.ums.nunulo.ui.expert

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import my.ums.nunulo.data.remote.ExpertForm
import my.ums.nunulo.data.remote.ExpertProfileDto
import my.ums.nunulo.data.repository.ExpertRepository
import my.ums.nunulo.ui.components.Callout
import my.ums.nunulo.ui.components.ConfirmDialog
import my.ums.nunulo.ui.components.LoadState
import my.ums.nunulo.ui.components.PrimaryButton
import my.ums.nunulo.ui.components.ScreenHeader
import my.ums.nunulo.ui.components.StateView
import my.ums.nunulo.ui.theme.NunuColors
import my.ums.nunulo.ui.theme.NunuSpace
import my.ums.nunulo.ui.theme.NunuType

// "Apply to review as an expert" (Me → Account). The applicant states their credentials; an admin then checks
// them and approves or rejects. Nothing here can make someone an expert: only the admin's decision does.

/** An empty form, used before the applicant has typed anything. */
val EMPTY_EXPERT_FORM = ExpertForm("", "", "", "", "", "")

/** Loads the user's existing application (if any) and sends a new or corrected one. */
class ExpertApplyViewModel(private val experts: ExpertRepository) : ViewModel() {
    /** The user's current application: Content(null) means they have never applied. */
    var state by mutableStateOf<LoadState<ExpertProfileDto?>>(LoadState.Loading)
        private set
    var form by mutableStateOf(EMPTY_EXPERT_FORM)
    /** A validation or sending problem, shown above the button. */
    var error by mutableStateOf<String?>(null)
        private set
    var sending by mutableStateOf(false)
        private set

    fun load() {
        viewModelScope.launch {
            state = LoadState.Loading
            experts.myApplication()
                .onSuccess { existing ->
                    state = LoadState.Content(existing)
                    // After a rejection the old answers are put back so only the weak part needs fixing.
                    if (existing != null) form = ExpertForm(
                        existing.title.orEmpty(), existing.fullName, existing.qualification, existing.affiliation,
                        existing.specialty.orEmpty(), existing.evidence.orEmpty(),
                    )
                }
                .onFailure { state = LoadState.Error("Could not load your application. Check your connection.") }
        }
    }

    /** True once the applicant has typed something, so leaving the screen asks first. */
    fun hasUnsentText(): Boolean {
        val existing = (state as? LoadState.Content)?.value
        return existing == null && form != EMPTY_EXPERT_FORM
    }

    fun send() {
        error = validateExpertForm(form)
        if (error != null) return
        viewModelScope.launch {
            sending = true
            experts.submit(form)
                .onSuccess { load() }
                .onFailure { error = "Could not send the application. Check your connection and try again." }
            sending = false
        }
    }
}

@Composable
fun ExpertApplyScreen(vm: ExpertApplyViewModel, onBack: () -> Unit) {
    LaunchedEffect(Unit) { vm.load() }
    var confirmLeave by remember { mutableStateOf(false) }
    val leave = { if (vm.hasUnsentText()) confirmLeave = true else onBack() }
    // The system Back button asks the same question as the arrow, so typed text is never lost by accident.
    BackHandler(onBack = leave)

    if (confirmLeave) {
        ConfirmDialog(
            title = "Leave without sending?",
            lossText = "What you typed in the application will be lost.",
            confirmLabel = "Leave",
            dismissLabel = "Keep editing",
            onConfirm = { confirmLeave = false; onBack() },
            onDismiss = { confirmLeave = false },
        )
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(NunuSpace.m),
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
    ) {
        ScreenHeader("Expert application", onBack = leave)
        StateView(vm.state, onRetry = vm::load) { existing ->
            Column(verticalArrangement = Arrangement.spacedBy(NunuSpace.m)) {
                when (existing?.status) {
                    "pending" -> Callout(
                        Icons.Filled.Schedule, "Waiting for an admin",
                        "Your application was sent. An admin will check your credentials. You can correct it below.",
                        NunuColors.WarningSoft, NunuColors.Warning,
                    )
                    "approved" -> Callout(
                        Icons.Filled.CheckCircle, "Approved",
                        "You can review sightings and sign off library entries.",
                        NunuColors.SuccessSoft, NunuColors.Success,
                    )
                    "rejected" -> Callout(
                        Icons.Filled.Warning, "Not approved",
                        (existing.verificationNote ?: "No reason was given.") + " You can correct your details and apply again.",
                        NunuColors.DangerSoft, NunuColors.Danger,
                    )
                    "revoked" -> Callout(
                        Icons.Filled.Warning, "No longer an expert",
                        "An admin moved this account back to citizen. Contact the admin to apply again.",
                        NunuColors.DangerSoft, NunuColors.Danger,
                    )
                }
                // Approved and revoked applications are decided; only new, pending or rejected ones can be edited.
                if (existing?.status != "approved" && existing?.status != "revoked") {
                    Callout(
                        Icons.Filled.Info, null,
                        "Shown publicly when you confirm something: title, name, qualification and affiliation. " +
                            "Only admins see your proof.",
                        NunuColors.InfoSoft, NunuColors.Info,
                    )
                    ExpertFormFields(vm.form, onChange = { vm.form = it })
                    vm.error?.let { Text(it, color = NunuColors.Danger, style = NunuType.small) }
                    PrimaryButton(
                        if (vm.sending) "Sending…" else if (existing == null) "Send application" else "Send corrected application",
                        onClick = vm::send, enabled = !vm.sending,
                    )
                }
            }
        }
    }
}

/**
 * The six fields of an expert application. Used by the applicant here and by an admin entering an expert's
 * details for them. Required fields are marked with a star.
 */
@Composable
fun ExpertFormFields(form: ExpertForm, onChange: (ExpertForm) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(NunuSpace.s)) {
        OutlinedTextField(
            form.title, { onChange(form.copy(title = it)) }, label = { Text("Title") },
            placeholder = { Text("Dr") }, singleLine = true, modifier = Modifier.width(96.dp),
        )
        OutlinedTextField(
            form.fullName, { onChange(form.copy(fullName = it)) }, label = { Text("Full name *") },
            singleLine = true, modifier = Modifier.weight(1f),
        )
    }
    OutlinedTextField(
        form.qualification, { onChange(form.copy(qualification = it)) }, label = { Text("Qualification *") },
        placeholder = { Text("PhD Botany") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
        form.affiliation, { onChange(form.copy(affiliation = it)) }, label = { Text("Where you work or study *") },
        singleLine = true, modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
        form.specialty, { onChange(form.copy(specialty = it)) }, label = { Text("Specialty") },
        placeholder = { Text("Ethnobotany") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
        form.evidence, { onChange(form.copy(evidence = it)) }, label = { Text("Proof (staff page link or similar)") },
        singleLine = true, modifier = Modifier.fillMaxWidth(),
    )
}
