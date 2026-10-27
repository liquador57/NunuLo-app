package my.ums.nunulo

import android.app.Application
import my.ums.nunulo.work.SightingUploadWorker

class NunuLoApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        // OpenStreetMap's tile servers require an identifying user agent.
        org.osmdroid.config.Configuration.getInstance().userAgentValue = BuildConfig.APPLICATION_ID
        // Resume any sightings that were queued while offline.
        SightingUploadWorker.enqueue(this)
    }
}
