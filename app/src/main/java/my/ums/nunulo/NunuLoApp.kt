package my.ums.nunulo

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import my.ums.nunulo.data.repository.deleteOldDraftPhotos
import my.ums.nunulo.push.PushRegistrar
import my.ums.nunulo.work.SightingUploadWorker
import okhttp3.OkHttpClient
import org.osmdroid.config.Configuration
import kotlin.concurrent.thread

// The Application class: created once when the app process starts, before any screen.
// It builds the AppContainer and does one-time setup (push channel, map user agent, image loader, upload queue).

/**
 * App entry point (declared in AndroidManifest.xml). Holds the single [AppContainer] and also acts as Coil's
 * image-loader factory so every plant photo request carries the app's User-Agent.
 */
class NunuLoApp : Application(), SingletonImageLoader.Factory {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        PushRegistrar.createChannel(this)
        // OpenStreetMap's tile servers require an identifying user agent.
        Configuration.getInstance().userAgentValue = BuildConfig.APPLICATION_ID
        // Resume any sightings that were queued while offline.
        SightingUploadWorker.enqueue(this)
        // Disk work, so it stays off the main thread and does not slow the start.
        thread { deleteOldDraftPhotos(filesDir) }
    }

    /** Plant photos come from Wikimedia Commons, which asks every app to identify itself. */
    override fun newImageLoader(context: PlatformContext): ImageLoader {
        // Coil calls callFactory once, on its own background thread, when the first photo is downloaded; building
        // the OkHttp client there keeps that work off the main thread while the first screen is drawn.
        val client = {
            OkHttpClient.Builder()
                .addInterceptor { chain ->
                    chain.proceed(
                        chain.request().newBuilder()
                            .header(
                                "User-Agent", "NunuLo/${BuildConfig.VERSION_NAME} (Android; UMS final-year project)",
                            )
                            .build()
                    )
                }
                .build()
        }
        return ImageLoader.Builder(context)
            .components { add(OkHttpNetworkFetcherFactory(callFactory = client)) }
            .build()
    }
}
