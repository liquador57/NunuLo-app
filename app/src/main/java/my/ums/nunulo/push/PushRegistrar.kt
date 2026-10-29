package my.ums.nunulo.push

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

// Push-notification setup: links this phone's Firebase (FCM) token to the signed-in Supabase account and
// creates the Android notification channel. Called from NunuLoApp, sign-in/sign-out and NunuLoMessagingService.

private const val TAG = "NunuLo"

/** Android notification channel id used for every NunuLo push. */
const val PUSH_CHANNEL = "sightings"

/**
 * Links this phone's FCM token to the signed-in account so the `send-push` function can reach it.
 * Without google-services.json Firebase is not set up, and every call here does nothing.
 */
class PushRegistrar(private val context: Context, private val supabase: SupabaseClient) {

    /** True when Firebase was set up at build time (google-services.json present). */
    private val enabled get() = FirebaseApp.getApps(context).isNotEmpty()

    /** Sends this phone's current FCM token to Supabase for the signed-in user; failures are only logged. */
    suspend fun register() {
        if (!enabled || supabase.auth.currentUserOrNull() == null) return
        runCatching { send(FirebaseMessaging.getInstance().token.await()) }
            .onFailure { Log.w(TAG, "Push registration failed", it) }
    }

    /** Stores [token] for the signed-in user through the `register_device_token` database function. */
    suspend fun send(token: String) {
        supabase.postgrest.rpc("register_device_token", buildJsonObject { put("p_token", token) })
    }

    /** Before sign-out: stop pushes to this phone for the old account. */
    suspend fun unregister() {
        if (!enabled) return
        runCatching {
            val token = FirebaseMessaging.getInstance().token.await()
            supabase.postgrest.rpc("unregister_device_token", buildJsonObject { put("p_token", token) })
            FirebaseMessaging.getInstance().deleteToken().await()
        }.onFailure { Log.w(TAG, "Push unregister failed", it) }
    }

    companion object {
        /** Creates the notification channel (required on Android 8+; calling it again is harmless). */
        fun createChannel(context: Context) {
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(
                NotificationChannel(PUSH_CHANNEL, "Sightings and reviews", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Expert decisions on your sightings, and new sightings to review"
                }
            )
        }
    }
}
