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
import my.ums.nunulo.ui.auth.SignInScreen
import my.ums.nunulo.ui.auth.SignInViewModel
import my.ums.nunulo.ui.components.ScreenHeader
import my.ums.nunulo.ui.home.HomeScreen
import my.ums.nunulo.ui.identify.IdentifyScreen
import my.ums.nunulo.ui.identify.IdentifyViewModel
import my.ums.nunulo.ui.library.LibraryScreen
import my.ums.nunulo.ui.library.LibraryViewModel
import my.ums.nunulo.ui.library.PlantProfileScreen
import my.ums.nunulo.ui.library.PlantViewModel
import my.ums.nunulo.ui.me.MeScreen
import my.ums.nunulo.ui.onboarding.ConsentScreen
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
    fun plant(id: Long) = "plant/$id"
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
    val appVm: AppViewModel = viewModel { AppViewModel(container.authRepository, container.libraryRepository) }
    val session by appVm.session.collectAsStateWithLifecycle()
    val plantCount by appVm.plantCount.collectAsStateWithLifecycle()
    val syncing by appVm.syncing.collectAsStateWithLifecycle()
    val syncError by appVm.syncError.collectAsStateWithLifecycle()

    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val showTabs = tabs.any { it.route == currentRoute }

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
                    onSignIn = { nav.navigate(Routes.SIGN_IN) },
                )
            }
            composable(Routes.LIBRARY) {
                val vm: LibraryViewModel = viewModel { LibraryViewModel(container.libraryRepository) }
                LibraryScreen(vm, onOpenPlant = { nav.navigate(Routes.plant(it)) })
            }
            composable(Routes.PLANT, arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
                val id = entry.arguments?.getLong("id") ?: 0L
                val vm: PlantViewModel = viewModel { PlantViewModel(container.libraryRepository, id) }
                PlantProfileScreen(vm, onBack = { nav.popBackStack() })
            }
            composable(Routes.IDENTIFY) {
                val vm: IdentifyViewModel = viewModel {
                    IdentifyViewModel(container.identifyRepository, container.libraryRepository, container.locationProvider)
                }
                IdentifyScreen(
                    vm,
                    onBack = { nav.navigateTab(Routes.HOME) },
                    onOpenPlant = { nav.navigate(Routes.plant(it)) },
                    onSearchLibrary = { nav.navigateTab(Routes.LIBRARY) },
                )
            }
            composable(Routes.MAP) { ComingSoon("Sightings map", "The map of confirmed sightings arrives in Iteration 3.") }
            composable(Routes.ME) {
                MeScreen(
                    session = session, plantCount = plantCount, syncing = syncing,
                    onSync = appVm::refreshLibrary,
                    onSignIn = { nav.navigate(Routes.SIGN_IN) },
                    onSignOut = appVm::signOut,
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
