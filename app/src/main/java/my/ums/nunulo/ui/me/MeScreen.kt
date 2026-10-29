package my.ums.nunulo.ui.me

import androidx.compose.material.icons.filled.Edit
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
    onSaved: () -> Unit,
    onRefreshProfile: () -> Unit,
    onRename: (name: String, onResult: (String?) -> Unit) -> Unit,
    onMySightings: () -> Unit,
    onProgress: () -> Unit,
    onNotifications: () -> Unit,
    unread: Int = 0,
    onDeleteAccount: (onResult: (Boolean) -> Unit) -> Unit,
    onExpertQueue: () -> Unit,
    onAdmin: () -> Unit,
) {
    // Points change when an expert reviews a sighting, so reload on every visit.
    LaunchedEffect(Unit) { onRefreshProfile() }
    var confirmDelete by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var deleteError by remember { mutableStateOf<String?>(null) }
    var renaming by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var renameError by remember { mutableStateOf<String?>(null) }

    if (renaming) {
        AlertDialog(
            onDismissRequest = { renaming = false },
            title = { Text("Your name") },
            text = {
                androidx.compose.foundation.layout.Column {
                    androidx.compose.material3.OutlinedTextField(newName, { newName = it }, singleLine = true,
                        label = { Text("Display name") }, isError = renameError != null)
                    renameError?.let { Text(it, color = NunuColors.Danger, fontSize = 13.sp) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onRename(newName) { err -> renameError = err; if (err == null) renaming = false }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { renaming = false }) { Text("Cancel") } },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { if (!deleting) confirmDelete = false },
            title = { Text("Delete your account?") },
            text = {
                Text("This permanently deletes your account, photos, sightings, local names, claims, points and badges. " +
                    "It cannot be undone.")
            },
            confirmButton = {
                TextButton(enabled = !deleting, onClick = {
                    deleting = true
                    onDeleteAccount { ok ->
                        deleting = false
                        confirmDelete = false
                        deleteError = if (ok) null else "Could not delete the account. Check your connection and try again."
                    }
                }) { Text(if (deleting) "Deleting…" else "Delete everything", color = NunuColors.Danger) }
            },
            dismissButton = { TextButton(enabled = !deleting, onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
    ) {
        ScreenHeader("Me")
        val profile = session.profile
        if (session.signedIn && profile != null) {
            SectionCard {
                androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text(profile.displayName, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    androidx.compose.material3.IconButton(onClick = {
                        newName = profile.displayName; renameError = null; renaming = true
                    }) {
                        androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Filled.Edit, contentDescription = "Edit name")
                    }
                }
                LabelValue("Role", profile.role.replaceFirstChar { it.uppercase() })
                LabelValue("Points", profile.reputationPoints.toString())
            }
            PrimaryButton("My sightings", onClick = onMySightings)
            SecondaryButton("Saved plants and notes", onClick = onSaved)
            SecondaryButton("Badges and leaderboard", onClick = onProgress)
            SecondaryButton(if (unread > 0) "Notifications ($unread new)" else "Notifications", onClick = onNotifications)
            if (profile.role == "expert" || profile.role == "admin") {
                SecondaryButton("Expert review queue", onClick = onExpertQueue)
            }
            if (profile.role == "admin") {
                SecondaryButton("Admin: library and roles", onClick = onAdmin)
            } else if (profile.role == "expert") {
                SecondaryButton("Library: add plants and sources", onClick = onAdmin)
            }
            SecondaryButton("Sign out", onClick = onSignOut)
            TextButton(onClick = { confirmDelete = true }) { Text("Delete my account and data", color = NunuColors.Danger) }
            deleteError?.let { Text(it, color = NunuColors.Danger, fontSize = 14.sp) }
        } else if (session.signedIn) {
            // Signed in, but the profile could not be loaded (offline after a fresh start).
            Text("You are signed in. Your profile and points load when you are back online.", color = NunuColors.TextSecondary)
            PrimaryButton("My sightings", onClick = onMySightings)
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
