package my.ums.nunulo.data.repository

import android.content.Context
import androidx.core.content.edit
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import my.ums.nunulo.data.remote.ProfileDto

// Small local store (SharedPreferences) for the signed-in user's profile, so the app knows their name and role offline.

/**
 * Remembers the signed-in user's last known profile on this phone. It only decides which screens are shown;
 * what a user may actually do is always checked by the server, so an old role here gives no extra rights.
 */
class ProfileStore(context: Context) {
    private val prefs = context.getSharedPreferences("nunulo_prefs", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    /** The saved profile, or null when there is none (or it was saved by a version that stored it differently). */
    fun load(): ProfileDto? =
        prefs.getString(KEY, null)?.let { text -> runCatching { json.decodeFromString<ProfileDto>(text) }.getOrNull() }

    fun save(profile: ProfileDto) = prefs.edit { putString(KEY, json.encodeToString(profile)) }

    /** Called on sign-out, so the next user of this phone never sees the previous one's name. */
    fun clear() = prefs.edit { remove(KEY) }

    private companion object {
        const val KEY = "signed_in_profile"
    }
}
