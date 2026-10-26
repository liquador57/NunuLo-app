package my.ums.nunulo

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import my.ums.nunulo.ui.NunuLoNavHost
import my.ums.nunulo.ui.theme.NunuLoTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            NunuLoTheme { NunuLoNavHost() }
        }
    }
}
