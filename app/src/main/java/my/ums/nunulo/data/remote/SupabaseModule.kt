package my.ums.nunulo.data.remote

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.FlowType
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.functions.Functions
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.storage.Storage
import my.ums.nunulo.BuildConfig

/** Deep link that password-reset emails open (add it to Supabase Auth → URL Configuration). */
const val AUTH_REDIRECT = "nunulo://auth"

/** One shared Supabase client for auth, database, photo storage and Edge Functions. */
fun createNunuLoSupabase(): SupabaseClient = createSupabaseClient(
    supabaseUrl = BuildConfig.SUPABASE_URL,
    supabaseKey = BuildConfig.SUPABASE_KEY,
) {
    install(Auth) {
        scheme = "nunulo"
        host = "auth"
        flowType = FlowType.IMPLICIT
    }
    install(Postgrest)
    install(Storage)
    install(Functions)
}
