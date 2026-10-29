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

// Background job (WorkManager) that runs the offline sighting upload queue in SightingRepository.

private const val RETRY_BACKOFF_SECONDS = 30L

/**
 * Uploads queued sightings once the phone has internet; Android retries it if it fails.
 * WorkManager is used because it survives the app being closed or the phone restarting, waits for a network
 * connection by itself, and retries with exponential back-off (30 s, 60 s, 120 s, ...).
 */
class SightingUploadWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val repo = (applicationContext as NunuLoApp).container.sightingRepository
        return if (repo.uploadPending()) Result.success() else Result.retry()
    }

    companion object {
        private const val NAME = "upload_sightings"

        /**
         * Schedules an upload run. It is "unique work" with APPEND_OR_REPLACE, so calling this many times queues
         * runs one after another under one name instead of starting several uploads in parallel.
         */
        fun enqueue(context: Context) {
            val request = OneTimeWorkRequestBuilder<SightingUploadWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, RETRY_BACKOFF_SECONDS, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
        }
    }
}
