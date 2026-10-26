package my.ums.nunulo.data.repository

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.postgrest.from
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import my.ums.nunulo.data.remote.ProfileDto

/**
 * Sign-in through Supabase Auth. The user's role (citizen / expert / admin)
 * is read from the profiles table; it is never chosen in the app.
 */
class AuthRepository(private val supabase: SupabaseClient) {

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
        supabase.auth.signUpWith(Email) {
            this.email = email.trim()
            this.password = password
            data = buildJsonObject { put("display_name", displayName.trim()) }
        }
        supabase.auth.currentSessionOrNull() != null
    }

    suspend fun signOut(): Result<Unit> = runCatching { supabase.auth.signOut() }

    suspend fun profile(): Result<ProfileDto?> = runCatching {
        val uid = currentUserId() ?: return@runCatching null
        supabase.from("profiles").select {
            filter { eq("id", uid) }
        }.decodeSingleOrNull<ProfileDto>()
    }
}
