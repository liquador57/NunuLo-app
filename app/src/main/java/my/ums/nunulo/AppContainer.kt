package my.ums.nunulo

import android.content.Context
import my.ums.nunulo.data.local.NunuLoDatabase
import my.ums.nunulo.data.remote.PlantIdService
import my.ums.nunulo.data.remote.createNunuLoSupabase
import my.ums.nunulo.data.repository.AdminRepository
import my.ums.nunulo.data.repository.AuthRepository
import my.ums.nunulo.data.repository.ConsentStore
import my.ums.nunulo.data.repository.IdentifyRepository
import my.ums.nunulo.data.repository.LibraryRepository
import my.ums.nunulo.data.repository.LocationProvider
import my.ums.nunulo.data.repository.NotificationRepository
import my.ums.nunulo.data.repository.ReviewRepository
import my.ums.nunulo.data.repository.SightingDraft
import my.ums.nunulo.data.repository.SightingRepository

/** Creates the app's shared objects once (simple manual dependency injection). */
class AppContainer(context: Context) {
    private val supabase = createNunuLoSupabase()
    private val database = NunuLoDatabase.create(context)

    val libraryRepository = LibraryRepository(database.libraryDao(), supabase)
    val authRepository = AuthRepository(supabase)
    val identifyRepository = IdentifyRepository(PlantIdService.create(), BuildConfig.PLANT_ID_API_KEY)
    val locationProvider = LocationProvider(context)
    val consentStore = ConsentStore(context)
    val sightingRepository = SightingRepository(context, supabase, database.pendingSightingDao(), libraryRepository)
    val reviewRepository = ReviewRepository(supabase)
    val notificationRepository = NotificationRepository(supabase)
    val adminRepository = AdminRepository(supabase)

    /** Hand-off from the identify result to the "Log a sighting" screen. */
    var sightingDraft: SightingDraft? = null
}
