package my.ums.nunulo

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import okhttp3.OkHttpClient
import my.ums.nunulo.work.SightingUploadWorker

class NunuLoApp : Application(), SingletonImageLoader.Factory {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        my.ums.nunulo.push.PushRegistrar.createChannel(this)
        // OpenStreetMap's tile servers require an identifying user agent.
        org.osmdroid.config.Configuration.getInstance().userAgentValue = BuildConfig.APPLICATION_ID
        // Resume any sightings that were queued while offline.
        SightingUploadWorker.enqueue(this)
    }

    /** Plant photos come from Wikimedia Commons, which asks every app to identify itself. */
    override fun newImageLoader(context: PlatformContext): ImageLoader {
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                chain.proceed(chain.request().newBuilder()
                    .header("User-Agent", "NunuLo/${BuildConfig.VERSION_NAME} (Android; UMS final-year project)")
                    .build())
            }
            .build()
        return ImageLoader.Builder(context)
            .components { add(OkHttpNetworkFetcherFactory(callFactory = { client })) }
            .build()
    }
}
