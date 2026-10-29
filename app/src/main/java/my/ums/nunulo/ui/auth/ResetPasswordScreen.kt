package my.ums.nunulo.ui.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import my.ums.nunulo.data.repository.AuthRepository
import my.ums.nunulo.ui.components.PrimaryButton
import my.ums.nunulo.ui.components.ScreenHeader
import my.ums.nunulo.ui.theme.NunuColors

// "Choose a new password" screen, opened when the user taps the link in the password-reset email.
// The ViewModel and the screen are small, so both live in this one file.

/** Opened from the password-reset email link (the link signs the user in for this one step). */
class ResetPasswordViewModel(private val auth: AuthRepository) : ViewModel() {
    var password by mutableStateOf("")
    var confirm by mutableStateOf("")
    var error by mutableStateOf<String?>(null)
        private set
    var busy by mutableStateOf(false)
        private set

    /** Checks the two fields match and are long enough, then saves the new password with Supabase Auth. */
    fun save(onDone: () -> Unit) {
        error = when {
            password.length < MIN_PASSWORD_LENGTH -> "Password must be at least 8 characters."
            password != confirm -> "The two passwords do not match."
            else -> null
        }
        if (error != null) return
        busy = true
        viewModelScope.launch {
            auth.updatePassword(password)
                .onSuccess { onDone() }
                .onFailure { error = "Could not change the password. The link may have expired; request a new one." }
            busy = false
        }
    }
}

/** Two password fields and a Save button. [onDone] runs after the password was changed. */
@Composable
fun ResetPasswordScreen(vm: ResetPasswordViewModel, onDone: () -> Unit) {
    Column(
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize().padding(20.dp),
    ) {
        ScreenHeader("Choose a new password")
        PasswordField(vm.password, { vm.password = it }, "New password")
        PasswordField(vm.confirm, { vm.confirm = it }, "Type it again")
        vm.error?.let { Text(it, color = NunuColors.Danger, fontSize = 14.sp) }
        PrimaryButton(if (vm.busy) "Saving…" else "Save password", onClick = { vm.save(onDone) }, enabled = !vm.busy)
    }
}

/** Single-line field that hides what is typed and shows a password keyboard. */
@Composable
private fun PasswordField(value: String, onValueChange: (String) -> Unit, label: String) {
    OutlinedTextField(
        value, onValueChange, label = { Text(label) }, singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth(),
    )
}
