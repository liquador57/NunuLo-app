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

/** Opened from the password-reset email link (the link signs the user in for this one step). */
class ResetPasswordViewModel(private val auth: AuthRepository) : ViewModel() {
    var password by mutableStateOf("")
    var confirm by mutableStateOf("")
    var error by mutableStateOf<String?>(null)
        private set
    var busy by mutableStateOf(false)
        private set

    fun save(onDone: () -> Unit) {
        error = when {
            password.length < 6 -> "Password must be at least 6 characters."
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

@Composable
fun ResetPasswordScreen(vm: ResetPasswordViewModel, onDone: () -> Unit) {
    Column(
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize().padding(20.dp),
    ) {
        ScreenHeader("Choose a new password")
        OutlinedTextField(vm.password, { vm.password = it }, label = { Text("New password") }, singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth())
        OutlinedTextField(vm.confirm, { vm.confirm = it }, label = { Text("Type it again") }, singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth())
        vm.error?.let { Text(it, color = NunuColors.Danger, fontSize = 14.sp) }
        PrimaryButton(if (vm.busy) "Saving…" else "Save password", onClick = { vm.save(onDone) }, enabled = !vm.busy)
    }
}
