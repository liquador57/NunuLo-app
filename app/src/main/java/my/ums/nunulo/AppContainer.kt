package my.ums.nunulo

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import my.ums.nunulo.data.local.NunuLoDatabase
import my.ums.nunulo.data.remote.createNunuLoSupabase
import my.ums.nunulo.data.repository.AdminRepository
import my.ums.nunulo.data.repository.AuthRepository
import my.ums.nunulo.data.repository.ProfileStore
import my.ums.nunulo.data.repository.ConsentStore
import my.ums.nunulo.data.repository.ExpertRepository
import my.ums.nunulo.data.repository.IdentifyRepository
import my.ums.nunulo.data.repository.LibraryRepository
import my.ums.nunulo.data.repository.LocationProvider
import my.ums.nunulo.data.repository.MapRepository
import my.ums.nunulo.data.repository.NameModeStore
import my.ums.nunulo.data.repository.NotificationRepository
import my.ums.nunulo.data.repository.ProgressRepository
import my.ums.nunulo.data.repository.ReviewRepository
import my.ums.nunulo.data.repository.SightingDraft
import my.ums.nunulo.data.repository.SightingRepository
import my.ums.nunulo.data.repository.WorkspaceRepository
import my.ums.nunulo.push.PushRegistrar

// App-wide wiring: builds the Supabase client, the Room database and every repository exactly once.
// NunuLoApp owns the single instance; ViewModels, the upload worker and the push service get objects from it.

/**
 * Creates the app's shared objects once (simple manual dependency injection).
 * Chosen over a DI library (Hilt/Koin) because the app is small: one class shows every dependency in one place.
 */
class AppContainer(context: Context) {
    val supabase = createNunuLoSupabase()
    private val database = NunuLoDatabase.create(context)

    val libraryRepository = LibraryRepository(database.libraryDao(), supabase)
    val authRepository = AuthRepository(supabase, ProfileStore(context))
    val identifyRepository = IdentifyRepository(context, supabase)
    val locationProvider = LocationProvider(context)
    val consentStore = ConsentStore(context)
    /** The plant-name setting (English by default), shared by every screen that names a plant. */
    val nameModeStore = NameModeStore(context)
    val sightingRepository = SightingRepository(context, supabase, database.pendingSightingDao(), libraryRepository)
    val reviewRepository = ReviewRepository(supabase)
    val notificationRepository = NotificationRepository(supabase)
    val adminRepository = AdminRepository(supabase)
    val expertRepository = ExpertRepository(supabase)
    val mapRepository = MapRepository(supabase)
    val progressRepository = ProgressRepository(supabase)
    val pushRegistrar = PushRegistrar(context, supabase)
    val workspaceRepository = WorkspaceRepository(context, database.workspaceDao(), supabase)

    /** Set when a push notification is tapped: open the Notifications screen. */
    val openNotifications = MutableStateFlow(false)

    /** Set when the app is opened from a password-reset email link. */
    val passwordRecovery = MutableStateFlow(false)

    /** Set by "See it on the map" on a plant profile; the map screen filters to this plant once, then clears it. */
    val mapFocusPlant = MutableStateFlow<Long?>(null)

    /** Hand-off from the identify result to the "Log a sighting" screen. */
    var sightingDraft: SightingDraft? = null
}
