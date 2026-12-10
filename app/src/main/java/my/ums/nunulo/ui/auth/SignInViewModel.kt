package my.ums.nunulo.ui.auth

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import my.ums.nunulo.data.repository.AuthRepository
import my.ums.nunulo.ui.me.validateDisplayName

// State and actions for SignInScreen: sign in, create an account, or request a password-reset email.
// Fields use Compose mutableStateOf so the screen redraws when they change.

/** Minimum password length, checked in the app before asking Supabase (also used by ResetPasswordViewModel). */
internal const val MIN_PASSWORD_LENGTH = 8

/** The message for each sign-in field that is wrong; null means that field is fine. */
data class SignInErrors(val name: String? = null, val email: String? = null, val password: String? = null) {
    val none get() = name == null && email == null && password == null
}

/**
 * Checks the sign-in form and reports every wrong field at once, so the user can fix them in one go.
 * A name is only needed when creating an account ([isRegister]).
 */
fun signInErrors(isRegister: Boolean, name: String, email: String, password: String) = SignInErrors(
    name = if (isRegister) validateDisplayName(name) else null, // the same rule as renaming later
    email = if (!email.contains('@')) "Enter a valid email address, like name@example.com." else null,
    password = if (password.length < MIN_PASSWORD_LENGTH) "Use at least $MIN_PASSWORD_LENGTH characters." else null,
)

/**
 * ViewModel for [SignInScreen]. [fieldErrors] are shown beside the fields; [error] and [info] are the red / green
 * messages under the form (for problems that are not about one field, such as a wrong password);
 * only this class can change them (`private set`).
 */
class SignInViewModel(private val auth: AuthRepository) : ViewModel() {
    var isRegister by mutableStateOf(false)
    var displayName by mutableStateOf("")
    var email by mutableStateOf("")
    var password by mutableStateOf("")
    var busy by mutableStateOf(false)
        private set
    var fieldErrors by mutableStateOf(SignInErrors())
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var info by mutableStateOf<String?>(null)
        private set

    /** Switches between "Sign in" and "Create account" and clears old messages. */
    fun toggleMode() {
        isRegister = !isRegister
        fieldErrors = SignInErrors()
        error = null
        info = null
    }

    /**
     * Validates the form, then signs in or creates the account. [onSignedIn] runs only when the user is now
     * signed in; a new account that still needs email confirmation shows an info message instead.
     */
    fun submit(onSignedIn: () -> Unit) {
        fieldErrors = signInErrors(isRegister, displayName, email, password)
        error = null
        if (!fieldErrors.none) return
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
            fieldErrors = SignInErrors(email = "Enter your email here first, then tap \"Forgot password\".")
            return
        }
        fieldErrors = SignInErrors()
        error = null
        busy = true
        viewModelScope.launch {
            auth.sendPasswordReset(email)
                .onSuccess { info = "If that email has an account, a reset link is on its way. Open it on this phone." }
                .onFailure { error = friendly(it) }
            busy = false
        }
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
