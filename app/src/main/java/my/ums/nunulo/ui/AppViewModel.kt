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
import my.ums.nunulo.data.repository.NotificationRepository
import my.ums.nunulo.data.repository.AdminRepository
import my.ums.nunulo.data.repository.ExpertRepository
import my.ums.nunulo.data.repository.ReviewRepository
import my.ums.nunulo.data.repository.SightingRepository
import my.ums.nunulo.ui.admin.describeUsage
import my.ums.nunulo.data.repository.WorkspaceRepository
import my.ums.nunulo.data.repository.retrying
import my.ums.nunulo.push.PushRegistrar
import my.ums.nunulo.ui.me.validateDisplayName

// App-wide ViewModel, created once in NunuLoNavHost and shared by every screen. It tracks who is signed in,
// the notification / review badges, and whether the offline plant library has been downloaded.

/**
 * What the UI needs to know about the current user.
 * [loading] is true until the auth SDK reports a status other than Initializing (so we don't flash "Sign in" on start-up).
 */
data class SessionUi(
    val loading: Boolean = true,
    val signedIn: Boolean = false,
    val profile: ProfileDto? = null,
)

/**
 * Offline start with an expired token: the SDK cannot refresh it and reports RefreshFailure, but the session is still
 * stored and the SDK keeps retrying. The user stays signed in so offline sightings still work.
 * Returns null for any other status (kept separate from the ViewModel so it can be unit-tested).
 */
internal fun offlineSession(status: SessionStatus, previous: SessionUi): SessionUi? = when (status) {
    is SessionStatus.RefreshFailure -> previous.copy(loading = false, signedIn = true)
    else -> null
}

/**
 * The profile to show for user [uid]: the one just [fetched], else the [current] one, else the one [saved] on the
 * phone (an offline start). Another account's profile is never used. [uid] is null while an expired token waits for
 * the network; the saved profile is removed on sign-out, so it can only belong to this user.
 */
internal fun profileToShow(uid: String?, fetched: ProfileDto?, current: ProfileDto?, saved: ProfileDto?): ProfileDto? =
    listOfNotNull(fetched, current, saved).firstOrNull { uid == null || it.id == uid }

/** Delays between library download attempts at start-up: 3 s, then 10 s, then 30 s. */
private val LIBRARY_RETRY_DELAYS_MS = listOf(3_000L, 10_000L, 30_000L)

/** App-wide state: who is signed in, the badge counts, and whether the offline library is synced. */
class AppViewModel(
    private val auth: AuthRepository,
    private val library: LibraryRepository,
    private val workspace: WorkspaceRepository,
    private val notifications: NotificationRepository,
    private val reviews: ReviewRepository,
    private val push: PushRegistrar,
    private val sightings: SightingRepository,
    private val admin: AdminRepository,
    private val experts: ExpertRepository,
) : ViewModel() {

    // --- Session ---

    private val _session = MutableStateFlow(SessionUi())
    val session: StateFlow<SessionUi> = _session.asStateFlow()

    // --- Badges ---

    private val _unread = MutableStateFlow(0)
    /** Unread notifications, for the bell badge. */
    val unread: StateFlow<Int> = _unread.asStateFlow()

    private val _waiting = MutableStateFlow<Int?>(null)
    /** Sightings waiting for review (experts and admins only; null for everyone else). */
    val waiting: StateFlow<Int?> = _waiting.asStateFlow()

    // --- Home numbers by role (see ui/home/HomeScreen.kt) ---

    private val _sightingSummary = MutableStateFlow<SightingSummary?>(null)
    /** Citizen Home: the user's sightings by status; null when signed out or not loaded yet. */
    val sightingSummary: StateFlow<SightingSummary?> = _sightingSummary.asStateFlow()

    private val _ownWaiting = MutableStateFlow(0)
    /** Expert Home: the expert's own sightings, which only another expert can review. */
    val ownWaiting: StateFlow<Int> = _ownWaiting.asStateFlow()

    private val _namesWaiting = MutableStateFlow<Int?>(null)
    /** Expert Home: local names waiting for a decision; null until it has loaded. */
    val namesWaiting: StateFlow<Int?> = _namesWaiting.asStateFlow()

    private val _claimsWaiting = MutableStateFlow<Int?>(null)
    /** Expert Home: traditional-use claims waiting for a label; null until it has loaded. */
    val claimsWaiting: StateFlow<Int?> = _claimsWaiting.asStateFlow()

    /** Expert Home: library entries with no expert sign-off yet (read from the offline library). */
    val plantsAwaitingReview: StateFlow<Int> =
        library.awaitingReviewCount.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    private val _pendingApplications = MutableStateFlow<Int?>(null)
    /** Admin Home: expert applications waiting for a decision; null until it has loaded. */
    val pendingApplications: StateFlow<Int?> = _pendingApplications.asStateFlow()

    private val _credits = MutableStateFlow<String?>(null)
    /** Admin Home: the Plant.id balance as one line; null until it has loaded. */
    val credits: StateFlow<String?> = _credits.asStateFlow()

    // --- Offline library ---

    /** Number of plants in the local Room library; 0 means it has never been downloaded. */
    val plantCount: StateFlow<Int> =
        library.plantCount.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    private val _syncing = MutableStateFlow(false)
    /** True while the library is downloading (stops a second download starting at the same time). */
    val syncing: StateFlow<Boolean> = _syncing.asStateFlow()

    private val _syncError = MutableStateFlow(false)
    /** True if the last library download failed after all retries. */
    val syncError: StateFlow<Boolean> = _syncError.asStateFlow()

    init {
        viewModelScope.launch {
            auth.sessionStatus.collect { status -> onSessionStatus(status) }
        }
        refreshLibrary()
    }

    /**
     * Reacts to the Supabase auth SDK's session status:
     * - Authenticated: a valid session exists (signed in now, or restored from storage on start-up).
     * - NotAuthenticated: nobody is signed in (signed out, never signed in, or the session expired / was revoked).
     * - RefreshFailure: a stored session exists but the token could not be refreshed, usually because the phone
     *   is offline. We keep the user signed in (see [offlineSession]).
     * - Anything else (Initializing): still loading, so nothing changes yet.
     */
    private suspend fun onSessionStatus(status: SessionStatus) {
        when (status) {
            is SessionStatus.Authenticated -> {
                // Show the profile we already know first: offline the server cannot be asked, and without the role an
                // expert or admin would be shown as a guest with the citizen's tabs.
                val uid = auth.currentUserId()
                val known = profileToShow(uid, null, _session.value.profile, auth.savedProfile())
                if (known != null) _session.value = SessionUi(loading = false, signedIn = true, profile = known)
                _session.value = SessionUi(loading = false, signedIn = true, profile = auth.profile().getOrNull() ?: known)
                // Don't hold up the session collector with network calls.
                viewModelScope.launch { workspace.sync() }
                refreshBadges()
            }
            is SessionStatus.NotAuthenticated -> {
                _session.value = SessionUi(loading = false, signedIn = false)
                auth.forgetSavedProfile()
                // Expired or revoked session: the old account's bookmarks must not stay on the phone.
                workspace.wipeIfAccountData()
            }
            // offlineSession always returns a value for RefreshFailure.
            is SessionStatus.RefreshFailure -> offlineSession(status, _session.value)?.let {
                _session.value = it.copy(profile = profileToShow(auth.currentUserId(), null, it.profile, auth.savedProfile()))
            }
            else -> Unit
        }
    }

    /** Refreshes the badges; called on resume and every minute while the app is open. */
    fun refreshBadges() {
        viewModelScope.launch {
            val s = _session.value
            if (!s.signedIn) {
                _unread.value = 0
                _waiting.value = null
                _ownWaiting.value = 0
                _namesWaiting.value = null
                _claimsWaiting.value = null
                _pendingApplications.value = null
                _sightingSummary.value = null
                return@launch
            }
            // The profile may have failed to load at sign-in (offline, or the server was down). Without it the
            // role is unknown, so experts and admins would lose their tabs; try again until it loads.
            if (s.profile == null) {
                auth.profile().getOrNull()?.let { p -> _session.value = _session.value.copy(profile = p) }
            }
            notifications.unreadCount().onSuccess { _unread.value = it }
            val role = _session.value.profile?.role
            val canReview = role == "expert" || role == "admin"
            // A failed request (offline) keeps the last number: an unknown queue must not look like an empty one.
            if (canReview) reviews.pendingSightings().onSuccess { _waiting.value = it.size } else _waiting.value = null
            refreshHomeNumbers(role)
        }
    }

    /** Loads only the numbers the signed-in [role]'s Home shows, so no role pays for another's requests. */
    private suspend fun refreshHomeNumbers(role: String?) {
        when (role) {
            "expert" -> {
                reviews.pendingNames().onSuccess { _namesWaiting.value = it.size }
                reviews.ownWaiting().onSuccess { _ownWaiting.value = it.sightings }
                reviews.unlabelledClaims().onSuccess { _claimsWaiting.value = it.size }
            }
            "admin" -> {
                experts.applications().onSuccess { list -> _pendingApplications.value = list.count { it.status == "pending" } }
                admin.plantIdUsage()
                    .onSuccess { _credits.value = describeUsage(it) }
                    .onFailure { _credits.value = "Could not check Plant.id credits." }
            }
            else -> {
                // Offline, fall back to the list saved on the phone so Home still shows the numbers.
                val mine = sightings.mySightings().getOrNull() ?: sightings.cachedMySightings()
                _sightingSummary.value = mine?.let { list -> summariseSightings(list.map { it.row.status }) }
            }
        }
    }

    /** After sign-in (and once notification permission is answered): link this phone for push. */
    fun registerPush() {
        viewModelScope.launch { push.register() }
    }

    /** Downloads the plant library into Room. Ignored if a download is already running. */
    fun refreshLibrary() {
        if (_syncing.value) return
        viewModelScope.launch {
            _syncing.value = true
            // A failed first download (e.g. a DNS hiccup at start-up) is retried instead of leaving the library empty.
            _syncError.value = retrying(LIBRARY_RETRY_DELAYS_MS) {
                library.refresh().getOrThrow()
            }.isFailure
            _syncing.value = false
        }
    }

    /** On returning to the app: try again if the last library download failed. */
    fun refreshLibraryIfFailed() {
        if (_syncError.value || plantCount.value == 0) refreshLibrary()
    }

    /** Re-reads the signed-in user's profile from the server (does nothing when signed out). */
    fun reloadProfile() {
        viewModelScope.launch {
            if (!_session.value.signedIn) return@launch
            auth.profile().getOrNull()?.let { _session.value = _session.value.copy(profile = it) }
        }
    }

    /** Saves a new display name; [onResult] gets an error message, or null on success. */
    fun rename(name: String, onResult: (String?) -> Unit) {
        val validationError = validateDisplayName(name)
        if (validationError != null) {
            onResult(validationError)
            return
        }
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

    /** Deletes the account on the server; only if that worked is the local workspace wiped. */
    fun deleteAccount(onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val ok = auth.deleteAccount().isSuccess
            if (ok) workspace.wipe()
            onResult(ok)
        }
    }
}
