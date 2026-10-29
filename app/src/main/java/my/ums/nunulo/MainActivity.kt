package my.ums.nunulo

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import io.github.jan.supabase.auth.handleDeeplinks
import my.ums.nunulo.ui.NunuLoNavHost
import my.ums.nunulo.ui.theme.NunuLoTheme

// The app's only Activity: shows the Compose UI (NunuLoNavHost) and handles links that open the app
// (nunulo://auth sign-in and password-reset links, and taps on push notifications).

/** Single-Activity app: every screen is a Compose destination inside [NunuLoNavHost]. */
class MainActivity : ComponentActivity() {
    private val container get() = (application as NunuLoApp).container

    companion object {
        /** Set by a tapped push notification: the screen to open. */
        const val EXTRA_ROUTE = "route"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        handleAuthLink(intent)
        handlePushRoute(intent)
        setContent {
            NunuLoTheme { NunuLoNavHost() }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleAuthLink(intent)
        handlePushRoute(intent)
    }

    /** FCM puts the message's data (route = "notifications") into the launch intent when a push is tapped. */
    private fun handlePushRoute(intent: Intent?) {
        if (intent?.getStringExtra(EXTRA_ROUTE) == "notifications") container.openNotifications.value = true
    }

    /** Signs in from a nunulo://auth link; a password-reset link then opens the new-password screen. */
    private fun handleAuthLink(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme != "nunulo") return
        val isRecovery = data.path == "/reset" || data.fragment.orEmpty().contains("type=recovery")
        container.supabase.handleDeeplinks(intent) {
            if (isRecovery) container.passwordRecovery.value = true
        }
    }
}
