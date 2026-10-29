package my.ums.nunulo.ui.me

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import my.ums.nunulo.BuildConfig
import my.ums.nunulo.data.remote.ProfileDto
import my.ums.nunulo.ui.SessionUi
import my.ums.nunulo.ui.components.Callout
import my.ums.nunulo.ui.components.LabelValue
import my.ums.nunulo.ui.components.PrimaryButton
import my.ums.nunulo.ui.components.ScreenHeader
import my.ums.nunulo.ui.components.SecondaryButton
import my.ums.nunulo.ui.components.SectionCard
import my.ums.nunulo.ui.theme.NunuColors

// "Me" tab: the user's profile, links to their own areas (sightings, saved, badges, notifications), role-based
// links for experts/admins, offline-library sync and account deletion. It has no ViewModel of its own: the nav host
// passes in the session and callbacks from AppViewModel, and this screen only keeps dialog state.

/**
 * Shows one of three versions: full profile (signed in and profile loaded), a short offline version (signed in
 * but the profile could not load), or a guest prompt.
 *
 * Dialog state is kept here with `remember` and passed down to stateless dialogs ("state hoisting"), so the
 * dialogs are simple to read and the state survives while the screen is shown.
 */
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
    // Points change when an expert reviews a sighting, so reload on every visit (key Unit = once per visit).
    LaunchedEffect(Unit) { onRefreshProfile() }
    var confirmDelete by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var deleteError by remember { mutableStateOf<String?>(null) }
    var renaming by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var renameError by remember { mutableStateOf<String?>(null) }

    if (renaming) {
        RenameDialog(
            name = newName,
            error = renameError,
            onNameChange = { newName = it },
            // onRename validates and saves; it calls back with an error message, or null on success.
            onSave = { onRename(newName) { err -> renameError = err; if (err == null) renaming = false } },
            onDismiss = { renaming = false },
        )
    }

    if (confirmDelete) {
        DeleteAccountDialog(
            deleting = deleting,
            onConfirm = {
                deleting = true
                onDeleteAccount { ok ->
                    deleting = false
                    confirmDelete = false
                    deleteError = if (ok) null else "Could not delete the account. Check your connection and try again."
                }
            },
            onDismiss = { confirmDelete = false },
        )
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
    ) {
        ScreenHeader("Me")
        val profile = session.profile
        if (session.signedIn && profile != null) {
            ProfileCard(profile, onEditName = {
                newName = profile.displayName
                renameError = null
                renaming = true
            })
            PrimaryButton("My sightings", onClick = onMySightings)
            SecondaryButton("Saved plants and notes", onClick = onSaved)
            SecondaryButton("Badges and leaderboard", onClick = onProgress)
            SecondaryButton(if (unread > 0) "Notifications ($unread new)" else "Notifications", onClick = onNotifications)
            RoleLinks(profile.role, onExpertQueue, onAdmin)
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

@Composable
private fun ProfileCard(profile: ProfileDto, onEditName: () -> Unit) {
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(profile.displayName, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            IconButton(onClick = onEditName) {
                Icon(Icons.Filled.Edit, contentDescription = "Edit name")
            }
        }
        LabelValue("Role", profile.role.replaceFirstChar { it.uppercase() })
        LabelValue("Points", profile.reputationPoints.toString())
    }
}

/**
 * Extra links by role. Hiding a button is only a convenience; the real protection is the role checks on the
 * Supabase side (row-level security policies), which refuse expert/admin actions from normal users.
 */
@Composable
private fun RoleLinks(role: String, onExpertQueue: () -> Unit, onAdmin: () -> Unit) {
    if (role == "expert" || role == "admin") {
        SecondaryButton("Expert review queue", onClick = onExpertQueue)
    }
    if (role == "admin") {
        SecondaryButton("Admin: library and roles", onClick = onAdmin)
    } else if (role == "expert") {
        SecondaryButton("Library: add plants and sources", onClick = onAdmin)
    }
}

@Composable
private fun RenameDialog(
    name: String,
    error: String?,
    onNameChange: (String) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Your name") },
        text = {
            Column {
                OutlinedTextField(
                    name, onNameChange, singleLine = true,
                    label = { Text("Display name") }, isError = error != null,
                )
                error?.let { Text(it, color = NunuColors.Danger, fontSize = 13.sp) }
            }
        },
        confirmButton = { TextButton(onClick = onSave) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Confirmation before deleting the account. While [deleting], the dialog cannot be dismissed or pressed again. */
@Composable
private fun DeleteAccountDialog(deleting: Boolean, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = { if (!deleting) onDismiss() },
        title = { Text("Delete your account?") },
        text = {
            Text(
                "This permanently deletes your account, photos, sightings, local names, claims, points and badges. " +
                    "It cannot be undone.",
            )
        },
        confirmButton = {
            TextButton(enabled = !deleting, onClick = onConfirm) {
                Text(if (deleting) "Deleting…" else "Delete everything", color = NunuColors.Danger)
            }
        },
        dismissButton = { TextButton(enabled = !deleting, onClick = onDismiss) { Text("Cancel") } },
    )
}
