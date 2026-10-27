package my.ums.nunulo

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import io.github.jan.supabase.auth.handleDeeplinks
import my.ums.nunulo.ui.NunuLoNavHost
import my.ums.nunulo.ui.theme.NunuLoTheme

class MainActivity : ComponentActivity() {
    private val container get() = (application as NunuLoApp).container

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        handleAuthLink(intent)
        setContent {
            NunuLoTheme { NunuLoNavHost() }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleAuthLink(intent)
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
