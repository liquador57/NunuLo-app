package my.ums.nunulo

import android.content.Context
import my.ums.nunulo.data.local.NunuLoDatabase
import my.ums.nunulo.data.remote.PlantIdService
import my.ums.nunulo.data.remote.createNunuLoSupabase
import my.ums.nunulo.data.repository.AuthRepository
import my.ums.nunulo.data.repository.ConsentStore
import my.ums.nunulo.data.repository.IdentifyRepository
import my.ums.nunulo.data.repository.LibraryRepository
import my.ums.nunulo.data.repository.LocationProvider

/** Creates the app's shared objects once (simple manual dependency injection). */
class AppContainer(context: Context) {
    private val supabase = createNunuLoSupabase()
    private val database = NunuLoDatabase.create(context)

    val libraryRepository = LibraryRepository(database.libraryDao(), supabase)
    val authRepository = AuthRepository(supabase)
    val identifyRepository = IdentifyRepository(PlantIdService.create(), BuildConfig.PLANT_ID_API_KEY)
    val locationProvider = LocationProvider(context)
    val consentStore = ConsentStore(context)
}
