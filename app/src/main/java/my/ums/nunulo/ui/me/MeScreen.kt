package my.ums.nunulo.ui.me

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import my.ums.nunulo.BuildConfig
import my.ums.nunulo.ui.SessionUi
import my.ums.nunulo.ui.components.Callout
import my.ums.nunulo.ui.components.LabelValue
import my.ums.nunulo.ui.components.PrimaryButton
import my.ums.nunulo.ui.components.ScreenHeader
import my.ums.nunulo.ui.components.SecondaryButton
import my.ums.nunulo.ui.components.SectionCard
import my.ums.nunulo.ui.theme.NunuColors

@Composable
fun MeScreen(
    session: SessionUi,
    plantCount: Int,
    syncing: Boolean,
    onSync: () -> Unit,
    onSignIn: () -> Unit,
    onSignOut: () -> Unit,
    onRefreshProfile: () -> Unit,
    onMySightings: () -> Unit,
    onNotifications: () -> Unit,
    onExpertQueue: () -> Unit,
    onAdmin: () -> Unit,
) {
    // Points change when an expert reviews a sighting, so reload on every visit.
    LaunchedEffect(Unit) { onRefreshProfile() }

    Column(
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
    ) {
        ScreenHeader("Me")
        val profile = session.profile
        if (session.signedIn && profile != null) {
            SectionCard {
                Text(profile.displayName, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                LabelValue("Role", profile.role.replaceFirstChar { it.uppercase() })
                LabelValue("Points", profile.reputationPoints.toString())
            }
            PrimaryButton("My sightings", onClick = onMySightings)
            SecondaryButton("Notifications", onClick = onNotifications)
            if (profile.role == "expert" || profile.role == "admin") {
                SecondaryButton("Expert review queue", onClick = onExpertQueue)
            }
            if (profile.role == "admin") {
                SecondaryButton("Admin: library and roles", onClick = onAdmin)
            }
            SecondaryButton("Sign out", onClick = onSignOut)
        } else {
            Text("You are browsing as a guest.", color = NunuColors.TextSecondary)
            PrimaryButton("Sign in or create an account", onClick = onSignIn)
        }

        SectionCard {
            Text("Offline library", fontWeight = FontWeight.SemiBold)
            Text("$plantCount plants saved on this phone.", fontSize = 14.sp)
            SecondaryButton(if (syncing) "Syncing…" else "Sync library now", onClick = onSync, enabled = !syncing)
        }
        Callout(
            Icons.Filled.Info, "Not medical advice",
            "NunuLo shows what published research says. Always consult a qualified practitioner.",
            NunuColors.InfoSoft, NunuColors.Info,
        )
        Text("NunuLo ${BuildConfig.VERSION_NAME} · Universiti Malaysia Sabah FYP", color = NunuColors.TextSecondary, fontSize = 12.sp)
    }
}
