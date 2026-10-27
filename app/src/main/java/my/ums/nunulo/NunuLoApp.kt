package my.ums.nunulo

import android.app.Application
import my.ums.nunulo.work.SightingUploadWorker

class NunuLoApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        // Resume any sightings that were queued while offline.
        SightingUploadWorker.enqueue(this)
    }
}
