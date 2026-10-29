package my.ums.nunulo.data.remote

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.FlowType
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.functions.Functions
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.storage.Storage
import my.ums.nunulo.BuildConfig

/*
 * Builds the single Supabase client the whole app shares (created once in the app container and passed to every
 * repository). The URL and key come from BuildConfig, which reads them from local.properties at build time.
 */

/** Deep link that sign-up confirmation emails open (add it to Supabase Auth → URL Configuration → Redirect URLs). */
const val AUTH_REDIRECT = "nunulo://auth"
/** Password-reset links come back on their own path so the app knows to ask for a new password. */
const val AUTH_RESET_REDIRECT = "nunulo://auth/reset"

/** One shared Supabase client for auth, database, photo storage and Edge Functions. */
fun createNunuLoSupabase(): SupabaseClient = createSupabaseClient(
    supabaseUrl = BuildConfig.SUPABASE_URL,
    supabaseKey = BuildConfig.SUPABASE_KEY,
) {
    install(Auth) {
        scheme = "nunulo"
        host = "auth"
        // PKCE: a reset link is useless to any other app that also claims nunulo://
        flowType = FlowType.PKCE
    }
    install(Postgrest)
    install(Storage)
    install(Functions)
}
