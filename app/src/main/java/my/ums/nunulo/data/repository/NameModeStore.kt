package my.ums.nunulo.data.repository

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

// Remembers the plant-name setting on this phone. It is a device preference, not an account one: it stays after
// sign-out, like a language setting would.

/** The chosen [NameMode], saved in SharedPreferences and shared with every screen as a [StateFlow]. */
class NameModeStore(context: Context) {
    private val prefs = context.getSharedPreferences("nunulo_prefs", Context.MODE_PRIVATE)
    private val _mode = MutableStateFlow(NameMode.fromKey(prefs.getString(KEY, null)))

    /** The current setting; English until the user picks another. */
    val mode: StateFlow<NameMode> = _mode.asStateFlow()

    /** Saves [mode] and tells every screen at once. */
    fun set(mode: NameMode) {
        prefs.edit { putString(KEY, mode.key) }
        _mode.value = mode
    }

    private companion object {
        const val KEY = "plant_name_mode"
    }
}
