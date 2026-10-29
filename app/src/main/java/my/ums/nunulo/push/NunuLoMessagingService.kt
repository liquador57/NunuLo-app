package my.ums.nunulo.push

import android.Manifest
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import my.ums.nunulo.MainActivity
import my.ums.nunulo.NunuLoApp
import my.ums.nunulo.R

// Firebase Cloud Messaging (FCM) service, started by Android when a push or a new device token arrives.
// Firebase is used only for push delivery; all app data stays in Supabase.

/** Receives FCM pushes (sent by the `send-push` Edge Function) and new tokens. */
class NunuLoMessagingService : FirebaseMessagingService() {
    /** Background scope for network calls; SupervisorJob so one failed call does not cancel the others. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Firebase gave this phone a new token: link it to the signed-in account again. */
    override fun onNewToken(token: String) {
        val container = (application as NunuLoApp).container
        scope.launch { runCatching { container.pushRegistrar.register() } }
    }

    /** Shown while the app is open (when it is closed, Android shows the notification itself). */
    override fun onMessageReceived(message: RemoteMessage) {
        val n = message.notification ?: return
        // Android 13 (API 33) and later need the POST_NOTIFICATIONS permission to show a notification.
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        ) return
        // Tapping the notification opens MainActivity, which then shows the Notifications screen.
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).putExtra(MainActivity.EXTRA_ROUTE, "notifications")
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(this, PUSH_CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(n.title)
            .setContentText(n.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(n.body))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(this).notify(message.messageId.hashCode(), notification)
    }
}
