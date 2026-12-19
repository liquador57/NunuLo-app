package my.ums.nunulo.ui

import my.ums.nunulo.ui.theme.Motion
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import my.ums.nunulo.ui.components.LocalSetNameMode
import my.ums.nunulo.ui.components.LocalNameMode
import androidx.compose.runtime.CompositionLocalProvider
import my.ums.nunulo.ui.sightings.SightingDetailViewModel
import my.ums.nunulo.ui.sightings.SightingDetailScreen
import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import kotlinx.coroutines.delay
import my.ums.nunulo.AppContainer
import my.ums.nunulo.NunuLoApp
import my.ums.nunulo.ui.admin.AdminScreen
import my.ums.nunulo.ui.admin.AdminViewModel
import my.ums.nunulo.ui.admin.PlantEditScreen
import my.ums.nunulo.ui.admin.PlantEditViewModel
import my.ums.nunulo.ui.auth.ResetPasswordScreen
import my.ums.nunulo.ui.auth.ResetPasswordViewModel
import my.ums.nunulo.ui.auth.SignInScreen
import my.ums.nunulo.ui.auth.SignInViewModel
import my.ums.nunulo.ui.components.ScreenHeader
import my.ums.nunulo.ui.expert.ExpertApplyScreen
import my.ums.nunulo.ui.expert.ExpertApplyViewModel
import my.ums.nunulo.ui.expert.ExpertQueueScreen
import my.ums.nunulo.ui.expert.ExpertQueueViewModel
import my.ums.nunulo.ui.expert.ExpertReviewScreen
import my.ums.nunulo.ui.expert.ExpertReviewViewModel
import my.ums.nunulo.ui.home.HomeActions
import my.ums.nunulo.ui.home.HomeData
import my.ums.nunulo.ui.home.HomeScreen
import my.ums.nunulo.ui.identify.IdentifyScreen
import my.ums.nunulo.ui.identify.IdentifyViewModel
import my.ums.nunulo.ui.library.LibraryScreen
import my.ums.nunulo.ui.library.LibraryViewModel
import my.ums.nunulo.ui.library.PlantProfileScreen
import my.ums.nunulo.ui.library.PlantViewModel
import my.ums.nunulo.ui.map.MapScreen
import my.ums.nunulo.ui.map.MapViewModel
import my.ums.nunulo.ui.me.MeScreen
import my.ums.nunulo.ui.me.ProgressScreen
import my.ums.nunulo.ui.me.ProgressViewModel
import my.ums.nunulo.ui.me.SavedScreen
import my.ums.nunulo.ui.me.SavedViewModel
import my.ums.nunulo.ui.onboarding.ConsentScreen
import my.ums.nunulo.ui.sightings.LogSightingScreen
import my.ums.nunulo.ui.sightings.LogSightingViewModel
import my.ums.nunulo.ui.sightings.MySightingsScreen
import my.ums.nunulo.ui.sightings.MySightingsViewModel
import my.ums.nunulo.ui.sightings.NotificationsScreen
import my.ums.nunulo.ui.sightings.NotificationsViewModel
import my.ums.nunulo.ui.theme.NunuColors

// The app's map of screens. Every screen has a route (a string like "plant/42"); this file says which composable
// and ViewModel each route shows, draws the bottom tab bar, and wires app-wide side effects (badge refresh,
// push permission, links opened from notifications or the password-reset email).

/** Every navigation route in the app. Routes with `{id}` take a plant or sighting id; use the helper functions. */
object Routes {
    const val CONSENT = "consent"
    const val SIGN_IN = "signin"
    const val HOME = "home"
    const val LIBRARY = "library"
    const val IDENTIFY = "identify"
    const val MAP = "map"
    const val ME = "me"
    const val PLANT = "plant/{id}"
    const val LOG_SIGHTING = "log"
    const val MY_SIGHTINGS = "mysightings"
    const val NOTIFICATIONS = "notifications"
    const val EXPERT = "expert"
    const val EXPERT_REVIEW = "expert/{id}"
    const val ADMIN = "admin"
    const val ADMIN_PLANT = "admin/plant/{id}"
    const val PROGRESS = "progress"
    const val RESET_PASSWORD = "reset"
    const val SAVED = "saved"
    /** Me → Apply to review as an expert. */
    const val EXPERT_APPLY = "apply-expert"
    fun plant(id: Long) = "plant/$id"
    fun expertReview(id: Long) = "expert/$id"
    const val SIGHTING = "sighting/{id}"
    fun sighting(id: Long) = "sighting/$id"
    /** id = -1 creates a new plant. */
    fun adminPlant(id: Long) = "admin/plant/$id"
}

/** How often the notification / review badges are refreshed while the app is open. */
private const val BADGE_REFRESH_INTERVAL_MS = 60_000L

/** Android 13 (API 33) is the first version that needs runtime permission to show notifications. */
private const val NOTIFICATION_PERMISSION_SDK = 33

/** The icon drawn above each tab word. Which tabs a role gets is decided in NavRules.kt ([tabSpecsFor]). */
private fun tabIcon(label: String): ImageVector = when (label) {
    "Home" -> Icons.Filled.Home
    "Library" -> Icons.AutoMirrored.Filled.MenuBook
    "Scan" -> Icons.Filled.PhotoCamera
    "Review" -> Icons.Filled.FactCheck
    "Manage" -> Icons.Filled.Settings
    "Map" -> Icons.Filled.Map
    else -> Icons.Filled.Person
}

/**
 * Root of the UI: creates the app-wide [AppViewModel], starts the app-wide side effects, and shows the
 * bottom tab bar (only on the five tab screens) around the navigation graph.
 */
@Composable
fun NunuLoNavHost() {
    val container = (LocalContext.current.applicationContext as NunuLoApp).container
    val appVm: AppViewModel = viewModel {
        AppViewModel(
            container.authRepository, container.libraryRepository, container.workspaceRepository,
            container.notificationRepository, container.reviewRepository, container.pushRegistrar,
            container.sightingRepository, container.adminRepository, container.expertRepository,
        )
    }

    val nameMode by container.nameModeStore.mode.collectAsStateWithLifecycle()

    BadgeRefreshEffects(appVm)
    PushPermissionEffect(appVm)

    val nav = rememberNavController()
    ExternalLinkEffects(container, nav)

    val backStack by nav.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    // The tabs depend on who is signed in: experts get Review, admins get Manage, everyone else gets Scan.
    val session by appVm.session.collectAsStateWithLifecycle()
    val waiting by appVm.waiting.collectAsStateWithLifecycle()
    val tabs = tabSpecsFor(session.profile?.role.takeIf { session.signedIn })
    val showTabs = tabs.any { it.route == currentRoute }

    CompositionLocalProvider(
        LocalNameMode provides nameMode,
        LocalSetNameMode provides container.nameModeStore::set,
    ) {
    Scaffold(
        containerColor = NunuColors.Page,
        bottomBar = {
            if (showTabs) {
                BottomTabBar(tabs, currentRoute, reviewBadge = waiting ?: 0, onSelect = { route -> nav.navigateTab(route) })
            }
        },
    ) { padding ->
        NunuLoGraph(nav, container, appVm, Modifier.padding(padding))
    }
    }
}

/** Badges: refresh on resume (also retry a failed library download) and every minute while the app is open. */
@Composable
private fun BadgeRefreshEffects(appVm: AppViewModel) {
    LifecycleResumeEffect(Unit) {
        appVm.refreshBadges()
        appVm.refreshLibraryIfFailed()
        onPauseOrDispose {}
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(BADGE_REFRESH_INTERVAL_MS)
            appVm.refreshBadges()
        }
    }
}

/**
 * Ask for notification permission (Android 13+) once signed in, then register this phone for push.
 * Push is registered whatever the user answers; without permission the phone simply shows nothing.
 */
@Composable
private fun PushPermissionEffect(appVm: AppViewModel) {
    val session by appVm.session.collectAsStateWithLifecycle()
    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        appVm.registerPush()
    }
    LaunchedEffect(session.signedIn) {
        if (!session.signedIn) return@LaunchedEffect
        if (Build.VERSION.SDK_INT >= NOTIFICATION_PERMISSION_SDK) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            appVm.registerPush()
        }
    }
}

/** Opens a screen when the app was started from outside: a tapped push notification or a password-reset link. */
@Composable
private fun ExternalLinkEffects(container: AppContainer, nav: NavHostController) {
    // A push notification was tapped: show the notifications list (then clear the flag so it only happens once).
    val openNotifications by container.openNotifications.collectAsStateWithLifecycle()
    LaunchedEffect(openNotifications) {
        if (openNotifications) {
            container.openNotifications.value = false
            nav.navigate(Routes.NOTIFICATIONS) { launchSingleTop = true }
        }
    }
    // A password-reset link was opened: ask for the new password.
    val recovery by container.passwordRecovery.collectAsStateWithLifecycle()
    LaunchedEffect(recovery) {
        if (recovery) nav.navigate(Routes.RESET_PASSWORD) { launchSingleTop = true }
    }
}

/** The bottom bar. The Review tab carries [reviewBadge], the number of sightings waiting for the expert. */
@Composable
private fun BottomTabBar(tabs: List<TabSpec>, currentRoute: String?, reviewBadge: Int, onSelect: (String) -> Unit) {
    NavigationBar(containerColor = NunuColors.Surface) {
        tabs.forEach { tab ->
            NavigationBarItem(
                selected = currentRoute == tab.route,
                onClick = { onSelect(tab.route) },
                icon = {
                    BadgedBox(badge = {
                        if (tab.label == "Review" && reviewBadge > 0) Badge { Text(reviewBadge.toString()) }
                    }) { Icon(tabIcon(tab.label), contentDescription = tab.label) }
                },
                label = { Text(tab.label) },
            )
        }
    }
}

/**
 * The navigation graph: one `composable(route)` entry per screen. Each entry builds its screen's ViewModel with
 * the repositories it needs from [container] (manual dependency injection, no Hilt).
 */
@Composable
private fun NunuLoGraph(nav: NavHostController, container: AppContainer, appVm: AppViewModel, modifier: Modifier) {
    val session by appVm.session.collectAsStateWithLifecycle()
    val unread by appVm.unread.collectAsStateWithLifecycle()
    val waiting by appVm.waiting.collectAsStateWithLifecycle()
    val plantCount by appVm.plantCount.collectAsStateWithLifecycle()
    val syncing by appVm.syncing.collectAsStateWithLifecycle()
    val syncError by appVm.syncError.collectAsStateWithLifecycle()
    val sightingSummary by appVm.sightingSummary.collectAsStateWithLifecycle()
    val ownWaiting by appVm.ownWaiting.collectAsStateWithLifecycle()
    val namesWaiting by appVm.namesWaiting.collectAsStateWithLifecycle()
    val claimsWaiting by appVm.claimsWaiting.collectAsStateWithLifecycle()
    val plantsAwaitingReview by appVm.plantsAwaitingReview.collectAsStateWithLifecycle()
    val pendingApplications by appVm.pendingApplications.collectAsStateWithLifecycle()
    val credits by appVm.credits.collectAsStateWithLifecycle()

    val slidePx = with(LocalDensity.current) { Motion.SLIDE_DP.dp.roundToPx() }
    NavHost(
        navController = nav,
        // The safety notice is shown only until it has been accepted once on this device.
        startDestination = if (container.consentStore.hasAccepted) Routes.HOME else Routes.CONSENT,
        modifier = modifier,
        // Screens fade in with a short rise; going back reverses it, faster. Tabs only crossfade (see Motion.kt).
        enterTransition = {
            if (isTabSwitch(initialState.destination.route, targetState.destination.route)) fadeIn(tween(Motion.TAB))
            else fadeIn(tween(Motion.SCREEN_IN, easing = Motion.EnterEasing)) +
                slideInVertically(tween(Motion.SCREEN_IN, easing = Motion.EnterEasing)) { slidePx }
        },
        exitTransition = { fadeOut(tween(Motion.TAB)) },
        popEnterTransition = { fadeIn(tween(Motion.TAB)) },
        popExitTransition = {
            if (isTabSwitch(initialState.destination.route, targetState.destination.route)) fadeOut(tween(Motion.TAB))
            else fadeOut(tween(Motion.SCREEN_OUT, easing = Motion.ExitEasing)) +
                slideOutVertically(tween(Motion.SCREEN_OUT, easing = Motion.ExitEasing)) { slidePx }
        },
    ) {
        composable(Routes.CONSENT) {
            ConsentScreen(onAccept = {
                container.consentStore.accept()
                nav.navigate(Routes.HOME) { popUpTo(Routes.CONSENT) { inclusive = true } }
            })
        }
        composable(Routes.SIGN_IN) {
            val vm: SignInViewModel = viewModel { SignInViewModel(container.authRepository) }
            SignInScreen(vm, onSignedIn = { nav.popBackStack() }, onBack = { nav.popBackStack() })
        }
        composable(Routes.HOME) {
            // Coming back from notifications or a review: the numbers may have just changed.
            LaunchedEffect(Unit) { appVm.refreshBadges() }
            // Scan is a tab for citizens and guests, and an ordinary screen for experts and admins.
            val scanIsTab = session.profile?.role.let { !session.signedIn || (it != "expert" && it != "admin") }
            HomeScreen(
                HomeData(
                    session = session, plantCount = plantCount, syncError = syncError, unread = unread,
                    summary = sightingSummary, waiting = waiting,
                    namesWaiting = namesWaiting, claimsWaiting = claimsWaiting, ownWaiting = ownWaiting,
                    plantsAwaitingReview = plantsAwaitingReview,
                    pendingApplications = pendingApplications, credits = credits,
                ),
                HomeActions(
                    onScan = { if (scanIsTab) nav.navigateTab(Routes.IDENTIFY) else nav.navigate(Routes.IDENTIFY) },
                    onLibrary = { nav.navigateTab(Routes.LIBRARY) },
                    onMap = { nav.navigateTab(Routes.MAP) },
                    onSignIn = { nav.navigate(Routes.SIGN_IN) },
                    onNotifications = { nav.navigate(Routes.NOTIFICATIONS) },
                    onMySightings = { nav.navigate(Routes.MY_SIGHTINGS) },
                    onReviewQueue = { nav.navigate(Routes.EXPERT) },
                    onCuration = { nav.navigate(Routes.ADMIN) },
                    onManage = { nav.navigate(Routes.ADMIN) },
                ),
            )
        }
        composable(Routes.LIBRARY) {
            val vm: LibraryViewModel = viewModel {
                LibraryViewModel(container.libraryRepository, container.workspaceRepository)
            }
            LibraryScreen(vm, onOpenPlant = { nav.navigate(Routes.plant(it)) })
        }
        composable(Routes.PLANT, arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
            val id = entry.arguments?.getLong("id") ?: 0L
            val vm: PlantViewModel = viewModel {
                PlantViewModel(container.libraryRepository, id, container.workspaceRepository)
            }
            PlantProfileScreen(
                vm, onBack = { nav.popBackStack() }, onSignIn = { nav.navigate(Routes.SIGN_IN) },
                onSeeOnMap = { plantId ->
                    container.mapFocusPlant.value = plantId
                    nav.navigateTab(Routes.MAP)
                },
            )
        }
        composable(Routes.SAVED) {
            val vm: SavedViewModel = viewModel { SavedViewModel(container.workspaceRepository) }
            SavedScreen(vm, onBack = { nav.popBackStack() }, onOpenPlant = { nav.navigate(Routes.plant(it)) })
        }
        composable(Routes.IDENTIFY) {
            val vm: IdentifyViewModel = viewModel {
                IdentifyViewModel(container.identifyRepository, container.libraryRepository, container.locationProvider)
            }
            IdentifyScreen(
                vm,
                signedIn = session.signedIn,
                onBack = { nav.navigateTab(Routes.HOME) },
                onSignIn = { nav.navigate(Routes.SIGN_IN) },
                onOpenPlant = { nav.navigate(Routes.plant(it)) },
                onSearchLibrary = { nav.navigateTab(Routes.LIBRARY) },
                onLogSighting = { draft ->
                    // Routes only carry simple strings/numbers, so the draft object is handed over via the container.
                    container.sightingDraft = draft
                    nav.navigate(Routes.LOG_SIGHTING)
                },
            )
        }
        composable(Routes.LOG_SIGHTING) {
            val draft = container.sightingDraft
            if (draft == null) {
                ComingSoon("Log a sighting", "Identify a plant first.")
            } else {
                val vm: LogSightingViewModel = viewModel {
                    LogSightingViewModel(draft, container.sightingRepository)
                }
                LogSightingScreen(vm, onBack = { nav.popBackStack() }, onDone = {
                    container.sightingDraft = null
                    nav.navigate(Routes.MY_SIGHTINGS) { popUpTo(Routes.IDENTIFY) }
                })
            }
        }
        composable(Routes.MY_SIGHTINGS) { entry ->
            val vm: MySightingsViewModel = viewModel { MySightingsViewModel(container.sightingRepository) }
            // Set by "Sighting details" after a withdrawal, so this screen can say what happened.
            val withdrawn by entry.savedStateHandle.getStateFlow(WITHDRAWN_KEY, false).collectAsStateWithLifecycle()
            LaunchedEffect(withdrawn) {
                if (withdrawn) {
                    vm.notice("Sighting withdrawn. Its 10 points were removed.")
                    entry.savedStateHandle[WITHDRAWN_KEY] = false
                }
            }
            MySightingsScreen(vm, onBack = { nav.popBackStack() }, onOpenSighting = {
                vm.notice(null)
                nav.navigate(Routes.sighting(it))
            })
        }
        composable(Routes.SIGHTING, arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
            val id = entry.arguments?.getLong("id") ?: 0L
            val vm: SightingDetailViewModel = viewModel { SightingDetailViewModel(id, container.sightingRepository) }
            SightingDetailScreen(
                vm, onBack = { nav.popBackStack() },
                onOpenPlant = { nav.navigate(Routes.plant(it)) },
                onWithdrawn = {
                    nav.previousBackStackEntry?.savedStateHandle?.set(WITHDRAWN_KEY, true)
                    nav.popBackStack()
                },
            )
        }
        composable(Routes.NOTIFICATIONS) {
            val vm: NotificationsViewModel = viewModel { NotificationsViewModel(container.notificationRepository) }
            NotificationsScreen(vm, onBack = { nav.popBackStack() })
        }
        composable(Routes.EXPERT) {
            val vm: ExpertQueueViewModel = viewModel {
                ExpertQueueViewModel(container.reviewRepository, container.libraryRepository, container.sightingRepository)
            }
            ExpertQueueScreen(
                vm, canReview = session.profile?.role == "expert", onBack = { nav.popBackStack() },
                onOpenSighting = { nav.navigate(Routes.expertReview(it)) },
                onMySightings = { nav.navigate(Routes.MY_SIGHTINGS) },
            )
        }
        composable(Routes.EXPERT_REVIEW, arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
            val id = entry.arguments?.getLong("id") ?: 0L
            val vm: ExpertReviewViewModel = viewModel {
                ExpertReviewViewModel(id, container.reviewRepository, container.sightingRepository, container.libraryRepository)
            }
            ExpertReviewScreen(vm, onBack = { nav.popBackStack() })
        }
        composable(Routes.ADMIN) {
            val isAdmin = session.profile?.role == "admin"
            val vm: AdminViewModel = viewModel {
                AdminViewModel(
                    container.adminRepository, container.libraryRepository, container.expertRepository,
                    container.authRepository.currentUserId(), isAdmin,
                )
            }
            AdminScreen(
                vm, onBack = { nav.popBackStack() },
                onEditPlant = { nav.navigate(Routes.adminPlant(it)) },
                onNewPlant = { nav.navigate(Routes.adminPlant(-1)) },
            )
        }
        composable(Routes.ADMIN_PLANT, arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
            // -1 (or any id <= 0) means "new plant", passed on as null.
            val id = entry.arguments?.getLong("id")?.takeIf { it > 0 }
            val vm: PlantEditViewModel = viewModel {
                PlantEditViewModel(id, container.adminRepository, container.libraryRepository, container.expertRepository)
            }
            PlantEditScreen(
                vm, isNew = id == null, canDelete = session.profile?.role == "admin",
                // The database decides who may really sign off; this only hides the button from everyone else.
                canSignOff = session.profile?.role == "expert",
                onBack = { nav.popBackStack() },
            )
        }
        composable(Routes.MAP) {
            val vm: MapViewModel = viewModel { MapViewModel(container.mapRepository, container.libraryRepository) }
            // "See it on the map" on a plant profile leaves the plant's id here; the map filters to it once.
            val focus by container.mapFocusPlant.collectAsStateWithLifecycle()
            LaunchedEffect(focus) {
                focus?.let {
                    vm.choosePlant(it)
                    container.mapFocusPlant.value = null
                }
            }
            MapScreen(vm, onOpenPlant = { nav.navigate(Routes.plant(it)) })
        }
        composable(Routes.PROGRESS) {
            val vm: ProgressViewModel = viewModel { ProgressViewModel(container.progressRepository) }
            ProgressScreen(vm, onBack = { nav.popBackStack() })
        }
        composable(Routes.RESET_PASSWORD) {
            val vm: ResetPasswordViewModel = viewModel { ResetPasswordViewModel(container.authRepository) }
            ResetPasswordScreen(vm, onDone = {
                container.passwordRecovery.value = false
                nav.navigateTab(Routes.ME)
            })
        }
        composable(Routes.ME) {
            MeScreen(
                session = session, plantCount = plantCount, syncing = syncing,
                onSync = appVm::refreshLibrary,
                onSignIn = { nav.navigate(Routes.SIGN_IN) },
                onSignOut = {
                    container.sightingRepository.clearCache()
                    appVm.signOut()
                },
                onSaved = { nav.navigate(Routes.SAVED) },
                onRefreshProfile = appVm::reloadProfile,
                onRename = appVm::rename,
                onMySightings = { nav.navigate(Routes.MY_SIGHTINGS) },
                onProgress = { nav.navigate(Routes.PROGRESS) },
                onNotifications = { nav.navigate(Routes.NOTIFICATIONS) },
                unread = unread,
                onDeleteAccount = { onResult ->
                    appVm.deleteAccount { ok ->
                        if (ok) container.sightingRepository.clearCache()
                        onResult(ok)
                    }
                },
                onCuration = { nav.navigate(Routes.ADMIN) },
                // Experts and admins have nothing to apply for, so the row is hidden for them.
                onApplyExpert = if (session.profile?.role == "citizen") {
                    { nav.navigate(Routes.EXPERT_APPLY) }
                } else null,
            )
        }
        composable(Routes.EXPERT_APPLY) {
            val vm: ExpertApplyViewModel = viewModel { ExpertApplyViewModel(container.expertRepository) }
            ExpertApplyScreen(vm, onBack = {
                // An approval changes the role, so re-read the profile on the way out.
                appVm.reloadProfile()
                nav.popBackStack()
            })
        }
    }
}

/**
 * Bottom-tab navigation that keeps one copy of each tab on the back stack.
 * - popUpTo(start destination) { saveState = true }: clear every screen above the start screen, but remember
 *   their state (scroll position, opened plant) so the tab can come back to it later.
 * - launchSingleTop: tapping the tab you are already on does not stack a second copy of it.
 * - restoreState: when returning to a tab, bring back the state saved when you left it.
 * Result: Back does not replay every tab switch. (On the very first launch the start destination is the consent
 * screen, which has already been removed, so there is nothing to pop back to and Back simply leaves the app.)
 */
private fun NavHostController.navigateTab(route: String) = navigate(route) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = true
}

/** Placeholder shown when a screen is opened without the data it needs (e.g. Log a sighting with no draft). */
@Composable
private fun ComingSoon(title: String, message: String) {
    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScreenHeader(title)
        Text(message, color = NunuColors.TextSecondary)
    }
}

/** Saved-state key "Sighting details" sets on "My sightings" after a successful withdrawal. */
private const val WITHDRAWN_KEY = "sighting_withdrawn"
