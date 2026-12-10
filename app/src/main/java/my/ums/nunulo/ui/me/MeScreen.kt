package my.ums.nunulo.ui.me

import androidx.compose.foundation.layout.fillMaxWidth
import my.ums.nunulo.ui.components.NameModePicker
import my.ums.nunulo.ui.components.LocalSetNameMode
import my.ums.nunulo.ui.components.LocalNameMode
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.WorkspacePremium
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
import androidx.compose.ui.unit.dp
import my.ums.nunulo.BuildConfig
import my.ums.nunulo.data.remote.ProfileDto
import my.ums.nunulo.ui.SessionUi
import my.ums.nunulo.ui.components.ConfirmDialog
import my.ums.nunulo.ui.components.MenuGroup
import my.ums.nunulo.ui.components.MenuRow
import my.ums.nunulo.ui.components.PrimaryButton
import my.ums.nunulo.ui.components.ScreenHeader
import my.ums.nunulo.ui.components.SectionCard
import my.ums.nunulo.ui.theme.NunuColors
import my.ums.nunulo.ui.theme.NunuSpace
import my.ums.nunulo.ui.theme.NunuType

// "Me" tab: the user's profile and three groups of labelled rows (My activity, Account, About), so every
// feature is found by reading, not by remembering (Nielsen heuristic 6). It has no ViewModel of its own: the nav
// host passes in the session and callbacks from AppViewModel, and this screen only keeps dialog state.

/**
 * Shows one of three versions: full profile (signed in and profile loaded), a short offline version (signed in
 * but the profile could not load), or a guest prompt.
 *
 * Dialog state is kept here with `remember` and passed down to stateless dialogs ("state hoisting"), so the
 * dialogs are simple to read and the state survives while the screen is shown.
 *
 * [onApplyExpert] is null for experts and admins, who have no use for the application row.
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
    onCuration: () -> Unit,
    onApplyExpert: (() -> Unit)? = null,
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
        ConfirmDialog(
            title = "Delete your account?",
            lossText = "This permanently deletes your account, photos, sightings, local names, claims, points " +
                "and badges. It cannot be undone.",
            confirmLabel = "Delete everything",
            busy = deleting,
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
        verticalArrangement = Arrangement.spacedBy(NunuSpace.m),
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
            MenuGroup("My activity") {
                MenuRow(Icons.Filled.Eco, "My sightings", onClick = onMySightings)
                MenuRow(Icons.Filled.Bookmark, "Saved plants and notes", onClick = onSaved)
                MenuRow(Icons.Filled.EmojiEvents, "Badges and leaderboard", onClick = onProgress)
                MenuRow(
                    Icons.Filled.Notifications, "Notifications",
                    badge = if (unread > 0) "$unread new" else null, onClick = onNotifications,
                )
                // Experts have no Manage tab, so their way into library curation lives here.
                if (profile.role == "expert") {
                    MenuRow(Icons.AutoMirrored.Filled.MenuBook, "Library curation", "Edit and sign off plant entries", onClick = onCuration)
                }
            }
            MenuGroup("Settings") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(NunuSpace.m),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = NunuSpace.l, vertical = NunuSpace.s),
                ) {
                    Text("Plant names", style = NunuType.body, modifier = Modifier.weight(1f))
                    NameModePicker(LocalNameMode.current, LocalSetNameMode.current, compact = true)
                }
            }
            MenuGroup("Account") {
                if (onApplyExpert != null) {
                    MenuRow(Icons.Filled.WorkspacePremium, "Apply to review as an expert", onClick = onApplyExpert)
                }
                MenuRow(Icons.AutoMirrored.Filled.Logout, "Sign out", showChevron = false, onClick = onSignOut)
                MenuRow(
                    Icons.Filled.Delete, "Delete my account and data",
                    tint = NunuColors.Danger, showChevron = false, onClick = { confirmDelete = true },
                )
            }
            deleteError?.let { Text(it, color = NunuColors.Danger, style = NunuType.small) }
        } else if (session.signedIn) {
            // Signed in, but the profile could not be loaded (offline after a fresh start).
            Text(
                "You are signed in. Your profile and points load when you are back online.",
                color = NunuColors.TextSecondary, style = NunuType.body,
            )
            MenuGroup("My activity") {
                MenuRow(Icons.Filled.Eco, "My sightings", onClick = onMySightings)
            }
            MenuGroup("Account") {
                MenuRow(Icons.AutoMirrored.Filled.Logout, "Sign out", showChevron = false, onClick = onSignOut)
            }
        } else {
            Text("You are browsing as a guest.", color = NunuColors.TextSecondary, style = NunuType.body)
            PrimaryButton("Sign in or create an account", onClick = onSignIn)
        }

        MenuGroup("About") {
            MenuRow(
                Icons.Filled.CloudDownload, "Offline library · $plantCount plants",
                subtitle = if (syncing) "Syncing…" else "Tap to sync now",
                showChevron = false, onClick = { if (!syncing) onSync() },
            )
            MenuRow(
                Icons.Filled.Info, "Not medical advice",
                subtitle = "NunuLo shows what published research says. Always consult a qualified practitioner.",
                showChevron = false, onClick = {},
            )
        }
        Text(
            "NunuLo ${BuildConfig.VERSION_NAME} · Universiti Malaysia Sabah FYP",
            color = NunuColors.TextSecondary, style = NunuType.small,
        )
    }
}

/** The user's initials in a circle, their name, role and points, and a pencil to edit the name. */
@Composable
private fun ProfileCard(profile: ProfileDto, onEditName: () -> Unit) {
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(NunuSpace.m)) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(48.dp).background(NunuColors.PrimarySoft, CircleShape),
            ) { Text(initialsOf(profile.displayName), color = NunuColors.Primary, style = NunuType.bodyStrong) }
            Column(Modifier.weight(1f)) {
                Text(profile.displayName, style = NunuType.heading)
                Text(
                    "${profile.role.replaceFirstChar { it.uppercase() }} · ${profile.reputationPoints} points",
                    style = NunuType.small, color = NunuColors.TextSecondary,
                )
            }
            IconButton(onClick = onEditName) {
                Icon(Icons.Filled.Edit, contentDescription = "Edit name")
            }
        }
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
                error?.let { Text(it, color = NunuColors.Danger, style = NunuType.small) }
            }
        },
        confirmButton = { TextButton(onClick = onSave) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
