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

/**
 * Offline start with an expired token: the SDK cannot refresh it and reports RefreshFailure, but the session is still
 * stored and the SDK keeps retrying. The user stays signed in so offline sightings still work.
 */
internal fun offlineSession(status: SessionStatus, previous: SessionUi): SessionUi? = when (status) {
    is SessionStatus.RefreshFailure -> previous.copy(loading = false, signedIn = true)
    else -> null
}

/** App-wide state: who is signed in, and whether the offline library is synced. */
class AppViewModel(
    private val auth: AuthRepository,
    private val library: LibraryRepository,
    private val workspace: my.ums.nunulo.data.repository.WorkspaceRepository,
    private val notifications: my.ums.nunulo.data.repository.NotificationRepository,
    private val reviews: my.ums.nunulo.data.repository.ReviewRepository,
    private val push: my.ums.nunulo.push.PushRegistrar,
) : ViewModel() {

    private val _unread = MutableStateFlow(0)
    /** Unread notifications, for the bell badge. */
    val unread: StateFlow<Int> = _unread.asStateFlow()

    private val _waiting = MutableStateFlow<Int?>(null)
    /** Sightings waiting for review (experts and admins only; null for everyone else). */
    val waiting: StateFlow<Int?> = _waiting.asStateFlow()

    /** Refreshes the badges; called on resume and every minute while the app is open. */
    fun refreshBadges() {
        viewModelScope.launch {
            val s = _session.value
            if (!s.signedIn) { _unread.value = 0; _waiting.value = null; return@launch }
            notifications.unreadCount().onSuccess { _unread.value = it }
            val role = s.profile?.role
            _waiting.value = if (role == "expert" || role == "admin") reviews.pendingSightings().getOrNull()?.size else null
        }
    }

    /** After sign-in (and once notification permission is answered): link this phone for push. */
    fun registerPush() {
        viewModelScope.launch { push.register() }
    }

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
                        // Don't hold up the session collector with network calls.
                        viewModelScope.launch { workspace.sync() }
                        refreshBadges()
                    }
                    is SessionStatus.NotAuthenticated -> {
                        _session.value = SessionUi(loading = false, signedIn = false)
                        // Expired or revoked session: the old account's bookmarks must not stay on the phone.
                        workspace.wipeIfAccountData()
                    }
                    is SessionStatus.RefreshFailure -> _session.value = offlineSession(status, _session.value)!!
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
            // A failed first download (e.g. a DNS hiccup at start-up) is retried instead of leaving the library empty.
            _syncError.value = my.ums.nunulo.data.repository.retrying(listOf(3_000L, 10_000L, 30_000L)) {
                library.refresh().getOrThrow()
            }.isFailure
            _syncing.value = false
        }
    }

    /** On returning to the app: try again if the last library download failed. */
    fun refreshLibraryIfFailed() {
        if (_syncError.value || plantCount.value == 0) refreshLibrary()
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
            push.unregister()
            auth.signOut()
            refreshBadges()
        }
    }

    fun deleteAccount(onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val ok = auth.deleteAccount().isSuccess
            if (ok) workspace.wipe()
            onResult(ok)
        }
    }
}
