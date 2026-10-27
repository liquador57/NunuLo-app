package my.ums.nunulo.work

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import my.ums.nunulo.NunuLoApp
import java.util.concurrent.TimeUnit

/** Uploads queued sightings once the phone has internet; Android retries it if it fails. */
class SightingUploadWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val repo = (applicationContext as NunuLoApp).container.sightingRepository
        return if (repo.uploadPending()) Result.success() else Result.retry()
    }

    companion object {
        private const val NAME = "upload_sightings"

        fun enqueue(context: Context) {
            val request = OneTimeWorkRequestBuilder<SightingUploadWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
        }
    }
}
