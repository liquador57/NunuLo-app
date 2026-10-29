package my.ums.nunulo.ui.auth

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import my.ums.nunulo.data.repository.AuthRepository

// State and actions for SignInScreen: sign in, create an account, or request a password-reset email.
// Fields use Compose mutableStateOf so the screen redraws when they change.

/** Minimum password length, checked in the app before asking Supabase (also used by ResetPasswordViewModel). */
internal const val MIN_PASSWORD_LENGTH = 8

/**
 * ViewModel for [SignInScreen]. [error] and [info] are the red / green messages under the form;
 * only this class can change them (`private set`).
 */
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

    /** Switches between "Sign in" and "Create account" and clears old messages. */
    fun toggleMode() {
        isRegister = !isRegister
        error = null
        info = null
    }

    /**
     * Validates the form, then signs in or creates the account. [onSignedIn] runs only when the user is now
     * signed in; a new account that still needs email confirmation shows an info message instead.
     */
    fun submit(onSignedIn: () -> Unit) {
        val validationError = validate()
        error = validationError
        if (validationError != null) return
        busy = true
        info = null
        viewModelScope.launch {
            if (isRegister) {
                auth.signUp(displayName, email, password)
                    .onSuccess { signedIn ->
                        if (signedIn) {
                            onSignedIn()
                        } else {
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
    }

    /** Emails a password-reset link to the address typed in the email field. */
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

    /** The first problem with the form, or null if it can be sent. */
    private fun validate(): String? = when {
        isRegister && displayName.isBlank() -> "Enter your name."
        !email.contains('@') -> "Enter a valid email address."
        password.length < MIN_PASSWORD_LENGTH -> "Password must be at least 8 characters."
        else -> null
    }

    /** Turns a Supabase error into a short message the user can act on (raw SDK messages are too technical). */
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
