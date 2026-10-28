package my.ums.nunulo

import android.content.Context
import my.ums.nunulo.data.local.NunuLoDatabase
import my.ums.nunulo.data.remote.createNunuLoSupabase
import my.ums.nunulo.data.repository.AdminRepository
import my.ums.nunulo.data.repository.AuthRepository
import my.ums.nunulo.data.repository.ConsentStore
import my.ums.nunulo.data.repository.IdentifyRepository
import my.ums.nunulo.data.repository.LibraryRepository
import my.ums.nunulo.data.repository.LocationProvider
import my.ums.nunulo.data.repository.MapRepository
import my.ums.nunulo.data.repository.ProgressRepository
import my.ums.nunulo.data.repository.NotificationRepository
import my.ums.nunulo.data.repository.ReviewRepository
import my.ums.nunulo.data.repository.SightingDraft
import my.ums.nunulo.data.repository.SightingRepository

/** Creates the app's shared objects once (simple manual dependency injection). */
class AppContainer(context: Context) {
    val supabase = createNunuLoSupabase()
    private val database = NunuLoDatabase.create(context)

    val libraryRepository = LibraryRepository(database.libraryDao(), supabase)
    val authRepository = AuthRepository(supabase)
    val identifyRepository = IdentifyRepository(context, supabase)
    val locationProvider = LocationProvider(context)
    val consentStore = ConsentStore(context)
    val sightingRepository = SightingRepository(context, supabase, database.pendingSightingDao(), libraryRepository)
    val reviewRepository = ReviewRepository(supabase)
    val notificationRepository = NotificationRepository(supabase)
    val adminRepository = AdminRepository(supabase)
    val mapRepository = MapRepository(supabase)
    val progressRepository = ProgressRepository(supabase)
    val pushRegistrar = my.ums.nunulo.push.PushRegistrar(context, supabase)
    val workspaceRepository = my.ums.nunulo.data.repository.WorkspaceRepository(context, database.workspaceDao(), supabase)

    /** Set when a push notification is tapped: open the Notifications screen. */
    val openNotifications = kotlinx.coroutines.flow.MutableStateFlow(false)

    /** Set when the app is opened from a password-reset email link. */
    val passwordRecovery = kotlinx.coroutines.flow.MutableStateFlow(false)

    /** Hand-off from the identify result to the "Log a sighting" screen. */
    var sightingDraft: SightingDraft? = null
}
