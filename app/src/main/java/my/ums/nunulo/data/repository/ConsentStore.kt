package my.ums.nunulo.data.repository

import android.content.Context
import androidx.core.content.edit

/** Remembers on this device that the safety notice and consent were accepted. */
class ConsentStore(context: Context) {
    private val prefs = context.getSharedPreferences("nunulo_prefs", Context.MODE_PRIVATE)

    val hasAccepted: Boolean get() = prefs.getBoolean(KEY, false)

    fun accept() = prefs.edit { putBoolean(KEY, true) }

    private companion object {
        const val KEY = "consent_accepted_v1"
    }
}
