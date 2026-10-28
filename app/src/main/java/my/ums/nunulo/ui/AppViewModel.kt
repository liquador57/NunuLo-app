package my.ums.nunulo.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.jan.supabase.auth.status.SessionStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import my.ums.nunulo.data.remote.ProfileDto
import my.ums.nunulo.data.repository.AuthRepository
import my.ums.nunulo.data.repository.LibraryRepository

data class SessionUi(
    val loading: Boolean = true,
    val signedIn: Boolean = false,
    val profile: ProfileDto? = null,
)

/** App-wide state: who is signed in, and whether the offline library is synced. */
class AppViewModel(
    private val auth: AuthRepository,
    private val library: LibraryRepository,
    private val workspace: my.ums.nunulo.data.repository.WorkspaceRepository,
) : ViewModel() {

    private val _session = MutableStateFlow(SessionUi())
    val session: StateFlow<SessionUi> = _session.asStateFlow()

    val plantCount: StateFlow<Int> =
        library.plantCount.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    private val _syncing = MutableStateFlow(false)
    val syncing: StateFlow<Boolean> = _syncing.asStateFlow()

    private val _syncError = MutableStateFlow(false)
    val syncError: StateFlow<Boolean> = _syncError.asStateFlow()

    init {
        viewModelScope.launch {
            auth.sessionStatus.collect { status ->
                when (status) {
                    // Offline the profile can't load; keep the one we already have.
                    is SessionStatus.Authenticated -> {
                        _session.value = SessionUi(
                            loading = false, signedIn = true,
                            profile = auth.profile().getOrNull() ?: _session.value.profile,
                        )
                        workspace.sync()
                    }
                    is SessionStatus.NotAuthenticated ->
                        _session.value = SessionUi(loading = false, signedIn = false)
                    else -> Unit
                }
            }
        }
        refreshLibrary()
    }

    fun refreshLibrary() {
        if (_syncing.value) return
        viewModelScope.launch {
            _syncing.value = true
            _syncError.value = library.refresh().isFailure
            _syncing.value = false
        }
    }

    fun reloadProfile() {
        viewModelScope.launch {
            if (!_session.value.signedIn) return@launch
            auth.profile().getOrNull()?.let { _session.value = _session.value.copy(profile = it) }
        }
    }

    /** Saves a new display name; [onResult] gets an error message, or null on success. */
    fun rename(name: String, onResult: (String?) -> Unit) {
        my.ums.nunulo.ui.me.validateDisplayName(name)?.let { onResult(it); return }
        viewModelScope.launch {
            auth.updateDisplayName(name)
                .onSuccess { reloadProfile(); onResult(null) }
                .onFailure { onResult("Could not save your name. Check your connection.") }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            // Upload unsynced bookmarks first, then remove this account's workspace from the phone.
            workspace.signOutCleanup()
            auth.signOut()
        }
    }

    fun deleteAccount(onResult: (Boolean) -> Unit) {
        viewModelScope.launch { onResult(auth.deleteAccount().isSuccess) }
    }
}
