package my.ums.nunulo.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhotoCamera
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
import my.ums.nunulo.ui.expert.ExpertQueueScreen
import my.ums.nunulo.ui.expert.ExpertQueueViewModel
import my.ums.nunulo.ui.expert.ExpertReviewScreen
import my.ums.nunulo.ui.expert.ExpertReviewViewModel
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
import my.ums.nunulo.ui.onboarding.ConsentScreen
import my.ums.nunulo.ui.sightings.LogSightingScreen
import my.ums.nunulo.ui.sightings.LogSightingViewModel
import my.ums.nunulo.ui.sightings.MySightingsScreen
import my.ums.nunulo.ui.sightings.MySightingsViewModel
import my.ums.nunulo.ui.sightings.NotificationsScreen
import my.ums.nunulo.ui.sightings.NotificationsViewModel
import my.ums.nunulo.ui.theme.NunuColors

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
    fun plant(id: Long) = "plant/$id"
    fun expertReview(id: Long) = "expert/$id"
    /** id = -1 creates a new plant. */
    fun adminPlant(id: Long) = "admin/plant/$id"
}

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab(Routes.HOME, "Home", Icons.Filled.Home),
    Tab(Routes.LIBRARY, "Library", Icons.AutoMirrored.Filled.MenuBook),
    Tab(Routes.IDENTIFY, "Scan", Icons.Filled.PhotoCamera),
    Tab(Routes.MAP, "Map", Icons.Filled.Map),
    Tab(Routes.ME, "Me", Icons.Filled.Person),
)

@Composable
fun NunuLoNavHost() {
    val container = (LocalContext.current.applicationContext as NunuLoApp).container
    val appVm: AppViewModel = viewModel {
        AppViewModel(
            container.authRepository, container.libraryRepository, container.workspaceRepository,
            container.notificationRepository, container.reviewRepository, container.pushRegistrar,
        )
    }
    val session by appVm.session.collectAsStateWithLifecycle()
    val unread by appVm.unread.collectAsStateWithLifecycle()
    val waiting by appVm.waiting.collectAsStateWithLifecycle()

    // Badges: refresh on resume and every minute while the app is open.
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        appVm.refreshBadges()
        appVm.refreshLibraryIfFailed()
        onPauseOrDispose {}
    }
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(60_000)
            appVm.refreshBadges()
        }
    }

    // Ask for notification permission (Android 13+) once signed in, then register this phone for push.
    val notifPermission = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { appVm.registerPush() }
    LaunchedEffect(session.signedIn) {
        if (!session.signedIn) return@LaunchedEffect
        if (android.os.Build.VERSION.SDK_INT >= 33) notifPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        else appVm.registerPush()
    }
    val plantCount by appVm.plantCount.collectAsStateWithLifecycle()
    val syncing by appVm.syncing.collectAsStateWithLifecycle()
    val syncError by appVm.syncError.collectAsStateWithLifecycle()

    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val showTabs = tabs.any { it.route == currentRoute }

    // A password-reset link was opened: ask for the new password.
    val openNotifications by container.openNotifications.collectAsStateWithLifecycle()
    LaunchedEffect(openNotifications) {
        if (openNotifications) {
            container.openNotifications.value = false
            nav.navigate(Routes.NOTIFICATIONS) { launchSingleTop = true }
        }
    }
    val recovery by container.passwordRecovery.collectAsStateWithLifecycle()
    LaunchedEffect(recovery) {
        if (recovery) nav.navigate(Routes.RESET_PASSWORD) { launchSingleTop = true }
    }

    Scaffold(
        containerColor = NunuColors.Page,
        bottomBar = {
            if (showTabs) {
                NavigationBar(containerColor = NunuColors.Surface) {
                    tabs.forEach { tab ->
                        NavigationBarItem(
                            selected = currentRoute == tab.route,
                            onClick = { nav.navigateTab(tab.route) },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = nav,
            startDestination = if (container.consentStore.hasAccepted) Routes.HOME else Routes.CONSENT,
            modifier = Modifier.padding(padding),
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
                HomeScreen(
                    session = session, plantCount = plantCount, syncError = syncError,
                    onScan = { nav.navigateTab(Routes.IDENTIFY) },
                    onLibrary = { nav.navigateTab(Routes.LIBRARY) },
                    onMap = { nav.navigateTab(Routes.MAP) },
                    onSaved = { nav.navigate(Routes.SAVED) },
                    onSignIn = { nav.navigate(Routes.SIGN_IN) },
                    unread = unread, waiting = waiting,
                    onNotifications = { nav.navigate(Routes.NOTIFICATIONS) },
                    onReviewQueue = { nav.navigate(Routes.EXPERT) },
                )
            }
            composable(Routes.LIBRARY) {
                val vm: LibraryViewModel = viewModel { LibraryViewModel(container.libraryRepository, container.workspaceRepository) }
                LibraryScreen(vm, onOpenPlant = { nav.navigate(Routes.plant(it)) })
            }
            composable(Routes.PLANT, arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
                val id = entry.arguments?.getLong("id") ?: 0L
                val vm: PlantViewModel = viewModel { PlantViewModel(container.libraryRepository, id, container.workspaceRepository) }
                PlantProfileScreen(vm, onBack = { nav.popBackStack() }, onSignIn = { nav.navigate(Routes.SIGN_IN) })
            }
            composable(Routes.SAVED) {
                val vm: my.ums.nunulo.ui.me.SavedViewModel = viewModel { my.ums.nunulo.ui.me.SavedViewModel(container.workspaceRepository) }
                my.ums.nunulo.ui.me.SavedScreen(vm, onBack = { nav.popBackStack() }, onOpenPlant = { nav.navigate(Routes.plant(it)) })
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
                        LogSightingViewModel(draft, container.sightingRepository, container.locationProvider)
                    }
                    LogSightingScreen(vm, onBack = { nav.popBackStack() }, onDone = {
                        container.sightingDraft = null
                        nav.navigate(Routes.MY_SIGHTINGS) { popUpTo(Routes.IDENTIFY) }
                    })
                }
            }
            composable(Routes.MY_SIGHTINGS) {
                val vm: MySightingsViewModel = viewModel { MySightingsViewModel(container.sightingRepository) }
                MySightingsScreen(vm, onBack = { nav.popBackStack() })
            }
            composable(Routes.NOTIFICATIONS) {
                val vm: NotificationsViewModel = viewModel { NotificationsViewModel(container.notificationRepository) }
                NotificationsScreen(vm, onBack = { nav.popBackStack() })
            }
            composable(Routes.EXPERT) {
                val vm: ExpertQueueViewModel = viewModel { ExpertQueueViewModel(container.reviewRepository, container.libraryRepository) }
                ExpertQueueScreen(vm, onBack = { nav.popBackStack() }, onOpenSighting = { nav.navigate(Routes.expertReview(it)) })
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
                    AdminViewModel(container.adminRepository, container.libraryRepository, container.authRepository.currentUserId(), isAdmin)
                }
                AdminScreen(
                    vm, onBack = { nav.popBackStack() },
                    onEditPlant = { nav.navigate(Routes.adminPlant(it)) },
                    onNewPlant = { nav.navigate(Routes.adminPlant(-1)) },
                )
            }
            composable(Routes.ADMIN_PLANT, arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
                val id = entry.arguments?.getLong("id")?.takeIf { it > 0 }
                val vm: PlantEditViewModel = viewModel { PlantEditViewModel(id, container.adminRepository, container.libraryRepository) }
                PlantEditScreen(vm, isNew = id == null, canDelete = session.profile?.role == "admin", onBack = { nav.popBackStack() })
            }
            composable(Routes.MAP) {
                val vm: MapViewModel = viewModel { MapViewModel(container.mapRepository) }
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
                    onExpertQueue = { nav.navigate(Routes.EXPERT) },
                    onAdmin = { nav.navigate(Routes.ADMIN) },
                )
            }
        }
    }
}

/** Bottom-tab navigation that keeps one copy of each tab on the back stack. */
private fun NavHostController.navigateTab(route: String) = navigate(route) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = true
}

@Composable
private fun ComingSoon(title: String, message: String) {
    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScreenHeader(title)
        Text(message, color = NunuColors.TextSecondary)
    }
}
