package my.ums.nunulo.data.repository

import android.content.Context
import androidx.core.content.edit

// Small local store (SharedPreferences) for the one-time safety notice / consent screen.

/** Remembers on this device that the safety notice and consent were accepted. */
class ConsentStore(context: Context) {
    private val prefs = context.getSharedPreferences("nunulo_prefs", Context.MODE_PRIVATE)

    val hasAccepted: Boolean get() = prefs.getBoolean(KEY, false)

    fun accept() = prefs.edit { putBoolean(KEY, true) }

    private companion object {
        const val KEY = "consent_accepted_v1"
    }
}
