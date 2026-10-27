package my.ums.nunulo.ui.auth

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import my.ums.nunulo.data.repository.AuthRepository

class SignInViewModel(private val auth: AuthRepository) : ViewModel() {
    var isRegister by mutableStateOf(false)
    var displayName by mutableStateOf("")
    var email by mutableStateOf("")
    var password by mutableStateOf("")
    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var info by mutableStateOf<String?>(null)
        private set

    fun toggleMode() {
        isRegister = !isRegister
        error = null
        info = null
    }

    fun submit(onSignedIn: () -> Unit) {
        error = validate() ?: run {
            busy = true
            info = null
            viewModelScope.launch {
                if (isRegister) {
                    auth.signUp(displayName, email, password)
                        .onSuccess { signedIn ->
                            if (signedIn) onSignedIn()
                            else {
                                info = "Account created. Check your email to confirm it, then sign in."
                                isRegister = false
                            }
                        }
                        .onFailure { error = friendly(it) }
                } else {
                    auth.signIn(email, password)
                        .onSuccess { onSignedIn() }
                        .onFailure { error = friendly(it) }
                }
                busy = false
            }
            null
        }
    }

    fun forgotPassword() {
        info = null
        if (!email.contains('@')) {
            error = "Enter your email above first, then tap \"Forgot password\"."
            return
        }
        error = null
        busy = true
        viewModelScope.launch {
            auth.sendPasswordReset(email)
                .onSuccess { info = "If that email has an account, a reset link is on its way. Open it on this phone." }
                .onFailure { error = friendly(it) }
            busy = false
        }
    }

    private fun validate(): String? = when {
        isRegister && displayName.isBlank() -> "Enter your name."
        !email.contains('@') -> "Enter a valid email address."
        password.length < 6 -> "Password must be at least 6 characters."
        else -> null
    }

    private fun friendly(t: Throwable): String {
        val msg = t.message.orEmpty()
        return when {
            msg.contains("Invalid login", ignoreCase = true) -> "Wrong email or password."
            msg.contains("Email not confirmed", ignoreCase = true) -> "Confirm your email first, then sign in."
            msg.contains("already registered", ignoreCase = true) -> "An account with this email already exists."
            msg.contains("Unable to resolve host", ignoreCase = true) -> "No internet connection."
            else -> "Something went wrong. Please try again."
        }
    }
}
