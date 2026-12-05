package my.ums.nunulo.data.repository

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.auth.user.UserInfo
import io.github.jan.supabase.functions.functions
import io.github.jan.supabase.postgrest.from
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import my.ums.nunulo.data.remote.AUTH_REDIRECT
import my.ums.nunulo.data.remote.AUTH_RESET_REDIRECT
import my.ums.nunulo.data.remote.ProfileDto

// Repository layer for accounts: sign-in, sign-up, password reset, profile and account deletion (Supabase Auth).

/**
 * Sign-in through Supabase Auth. The user's role (citizen / expert / admin)
 * is read from the profiles table; it is never chosen in the app.
 */
class AuthRepository(private val supabase: SupabaseClient, private val profileStore: ProfileStore) {

    val sessionStatus: StateFlow<SessionStatus> = supabase.auth.sessionStatus

    fun currentUserId(): String? = supabase.auth.currentUserOrNull()?.id

    suspend fun signIn(email: String, password: String): Result<Unit> = runCatching {
        supabase.auth.signInWith(Email) {
            this.email = email.trim()
            this.password = password
        }
    }

    /** Returns true if the user is signed in straight away, false if email confirmation is needed. */
    suspend fun signUp(displayName: String, email: String, password: String): Result<Boolean> = runCatching {
        // The confirmation email opens the app (nunulo://auth). Supabase only honours this if it is in
        // Auth → URL Configuration → Redirect URLs; otherwise it falls back to the Site URL.
        supabase.auth.signUpWith(Email, redirectUrl = AUTH_REDIRECT) {
            this.email = email.trim()
            this.password = password
            data = buildJsonObject { put("display_name", displayName.trim()) }
        }
        supabase.auth.currentSessionOrNull() != null
    }

    suspend fun updateDisplayName(name: String): Result<Unit> = runCatching {
        val uid = currentUserId() ?: error("Not signed in")
        supabase.from("profiles").update({ set("display_name", name.trim()) }) { filter { eq("id", uid) } }
    }

    suspend fun signOut(): Result<Unit> = runCatching { supabase.auth.signOut() }

    /** Emails a reset link that opens the app (nunulo://auth) on the "new password" screen. */
    suspend fun sendPasswordReset(email: String): Result<Unit> = runCatching {
        supabase.auth.resetPasswordForEmail(email.trim(), redirectUrl = AUTH_RESET_REDIRECT)
    }

    suspend fun updatePassword(newPassword: String): Result<UserInfo> = runCatching {
        supabase.auth.updateUser { password = newPassword }
    }

    /** Deletes the account, its photos and all its records on the server (PDPA), then signs out. */
    suspend fun deleteAccount(): Result<Unit> = runCatching {
        supabase.functions.invoke("delete-account")
        runCatching { supabase.auth.signOut() }
        // The server session is gone; make sure the local one is too.
        supabase.auth.clearSession()
    }

    suspend fun profile(): Result<ProfileDto?> = runCatching {
        val uid = currentUserId() ?: return@runCatching null
        supabase.from("profiles").select {
            filter { eq("id", uid) }
        }.decodeSingleOrNull<ProfileDto>()?.also(profileStore::save)
    }

    /** The profile as it was last loaded on this phone, for when the server cannot be reached. */
    fun savedProfile(): ProfileDto? = profileStore.load()

    fun forgetSavedProfile() = profileStore.clear()
}
