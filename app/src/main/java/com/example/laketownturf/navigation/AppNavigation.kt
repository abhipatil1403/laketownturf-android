package com.example.laketownturf.navigation

import com.example.laketownturf.ui.auth.TurfLanding
import androidx.compose.runtime.saveable.rememberSaveable
import android.net.Uri
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.navigation.compose.currentBackStackEntryAsState
import com.google.firebase.firestore.Source
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.laketownturf.ui.profile.ProfileViewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import com.example.laketownturf.ui.components.elasticEdges
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navDeepLink
import com.example.laketownturf.data.model.UserStatus
import com.example.laketownturf.data.repository.AuthRepository
import com.example.laketownturf.data.repository.UserRepository
import com.example.laketownturf.ui.auth.CompleteProfileScreen
import com.example.laketownturf.ui.auth.CompleteProfileViewModel
import com.example.laketownturf.ui.auth.PendingApprovalScreen
import com.example.laketownturf.ui.auth.SignInResult
import com.example.laketownturf.ui.auth.SignInScreen
import com.example.laketownturf.ui.auth.SignInViewModel
import com.example.laketownturf.ui.bookings.BookingsScreen
import com.example.laketownturf.ui.components.AppBottomBar
import com.example.laketownturf.ui.components.BottomNavItem
import com.example.laketownturf.ui.home.HomeScreen
import com.example.laketownturf.ui.profile.ProfileScreen
import com.example.laketownturf.ui.profile.FeedbackScreen
import kotlinx.coroutines.launch

/** All navigation route constants. */
object Routes {
    const val SIGN_IN = "auth/signin"
    const val COMPLETE_PROFILE = "auth/complete_profile"
    const val PENDING = "auth/pending"
    const val MAIN = "main"
    const val HOME_ROUTE = "main/home?date={date}&slotId={slotId}"
    const val HOME = "main/home"
    const val BOOKINGS_ROUTE = "main/bookings?bookingId={bookingId}"
    const val BOOKINGS = "main/bookings"
    const val PROFILE = "main/profile"
    const val FAVORITES = "main/profile/favorites"
    const val ANALYTICS = "main/profile/analytics"
    const val NOTIFICATIONS = "main/profile/notifications"
    const val OFFICE = "main/profile/office"
    const val FEEDBACK = "main/profile/feedback"
}

internal data class LaunchSession(val uid: String?, val route: String?)

internal suspend fun readLocalSession(
    uid: String? = AuthRepository().currentUser?.uid,
    cachedStatus: suspend (String) -> String? = {
        UserRepository().getUser(it, Source.CACHE).getOrNull()?.takeUnless { it.needsDetails() }?.status
    },
): LaunchSession {
    if (uid == null) return LaunchSession(null, Routes.SIGN_IN)
    return LaunchSession(uid, cachedStatus(uid)?.let(::profileRoute))
}

@Composable
internal fun AppNavigation(
    initial: LaunchSession,
    onRouteReady: () -> Unit,
    pendingLink: Uri?,
    consumeLink: () -> Unit,
    onPlayerReady: () -> Unit,
    onEnableProfileReminders: () -> Unit,
) {
    // The public landing screen needs neither the player graph nor Firestore.
    // Build those only after Get started, preserving the choice across recreation.
    var started by rememberSaveable { mutableStateOf(initial.uid != null) }
    if (!started) {
        TurfLanding { started = true }
        SideEffect(onRouteReady)
        return
    }
    val authRepository = remember { AuthRepository() }
    val userRepository = remember { lazy { UserRepository() } }
    var current by remember { mutableStateOf(initial) }
    val launch = current
    val start = launch.route
    if (start == null) {
        val uid = requireNotNull(launch.uid)
        var retry by remember { mutableStateOf(0) }
        var lookupFailed by remember { mutableStateOf(false) }
        // Resolve an uncached profile after showing the app shell. Network access must
        // never hold the system splash screen or block offline startup.
        LaunchedEffect(retry) {
            val result = withContext(Dispatchers.IO) {
                userRepository.value.getUser(uid, Source.SERVER)
            }
            if (authRepository.currentUser?.uid != uid) {
                current = LaunchSession(null, Routes.SIGN_IN)
            } else if (result == null || result.isFailure) {
                lookupFailed = true
            } else {
                current = LaunchSession(uid, profileRoute(result.getOrNull()?.takeUnless { it.needsDetails() }?.status))
            }
        }
        Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally) {
            if (lookupFailed) {
                Text("Could not load your player profile. Check your connection.")
                Button(onClick = { lookupFailed = false; retry++ }) { Text("Try again") }
            } else {
                Text("Welcome back. Loading your player profile…")
            }
            Button(onClick = {
                authRepository.signOut()
                consumeLink()
                current = LaunchSession(null, Routes.SIGN_IN)
            }) { Text(androidx.compose.ui.res.stringResource(com.example.laketownturf.R.string.sign_out)) }
        }
        SideEffect(onRouteReady)
        return
    }
    // A restored back stack belongs only to the same player and access level.
    key(launch.uid, start) {
        PlayerGraph(start, authRepository, userRepository, onRouteReady,
            pendingLink, consumeLink, onPlayerReady, onEnableProfileReminders)
    }
}

internal fun profileRoute(status: String?) = when (status) {
    null -> Routes.COMPLETE_PROFILE
    UserStatus.ACTIVE -> Routes.HOME
    else -> Routes.PENDING
}

@Composable
private fun PlayerGraph(
    startDestination: String,
    authRepository: AuthRepository,
    users: Lazy<UserRepository>,
    onRouteReady: () -> Unit,
    pendingLink: Uri?,
    consumeLink: () -> Unit,
    onPlayerReady: () -> Unit,
    onEnableProfileReminders: () -> Unit,
) {
    val navController = rememberNavController()
    // Global real-time observer to kick out revoked users or admit approved users instantly
    val session by remember { authRepository.observeAuthState() }.collectAsState(authRepository.currentUser)
    val feedbackCache = key(session?.uid) {
        val scope = rememberCoroutineScope()
        remember { com.example.laketownturf.ui.profile.FeedbackCache(scope) }
    }
    val notificationSettings = remember(session?.uid) {
        com.example.laketownturf.ui.profile.NotificationSettings(session?.uid)
    }
    LaunchedEffect(notificationSettings) { notificationSettings.saveChanges() }
    val appContext = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(session?.uid) {
        val uid = session?.uid
        if (uid == null) appContext.getSystemService(android.app.NotificationManager::class.java).cancelAll()
        if (uid != null) {
            try {
                users.value.observeUser(uid).collect { user ->
                    if (user == null && navController.currentDestination?.route?.startsWith(Routes.MAIN) == true &&
                        authRepository.currentUser?.uid == uid) {
                        authRepository.signOut()
                        navController.navigate(Routes.SIGN_IN) { popUpTo(navController.graph.id) }
                    }
                    if (user != null) {
                        notificationSettings.observe(user.notificationPreferences)
                        val currentRoute = navController.currentDestination?.route
                        if (user.authDisabled && authRepository.currentUser?.uid == uid) {
                            android.widget.Toast.makeText(appContext, "Sign-in disabled. Contact the society office.", android.widget.Toast.LENGTH_LONG).show()
                            authRepository.signOut()
                            navController.navigate(Routes.SIGN_IN) { popUpTo(navController.graph.id) }
                        } else if (user.needsDetails() && currentRoute != Routes.COMPLETE_PROFILE) {
                            navController.navigate(Routes.COMPLETE_PROFILE) { popUpTo(navController.graph.id) }
                        } else if (user.status != UserStatus.ACTIVE) {
                            if (currentRoute?.startsWith(Routes.MAIN) == true) {
                                navController.navigate(Routes.PENDING) {
                                    popUpTo(navController.graph.id) { inclusive = false }
                                }
                            }
                        } else if (user.status == UserStatus.ACTIVE) {
                            if (currentRoute == Routes.PENDING) {
                                navController.navigate(Routes.HOME) {
                                    popUpTo(navController.graph.id) { inclusive = false }
                                }
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                // Ignore errors caused by logout permission denial
            }
        }
    }

    val entry by navController.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    if (route != null) SideEffect(onRouteReady)
    LaunchedEffect(route, pendingLink, session?.uid) {
        if (route?.startsWith("main/") != true && route !in listOf(Routes.ANALYTICS, Routes.FAVORITES)) return@LaunchedEffect
        if (session == null) {
            navController.navigate(Routes.SIGN_IN) { popUpTo(navController.graph.id) }
            return@LaunchedEffect
        }
        onPlayerReady()
        if (pendingLink != null) {
            consumeLink()
            if (navController.graph.hasDeepLink(pendingLink)) {
                navController.navigate(pendingLink, androidx.navigation.navOptions {
                    popUpTo(Routes.HOME_ROUTE)
                    launchSingleTop = true
                })
            }
        }
    }
    NavHost(
        modifier = Modifier.elasticEdges(),
        navController = navController,
        startDestination = startDestination,
    ) {
        // ── Auth Screens ──────────────────────────────────────────

        listOf("privacy", "terms").forEach { page ->
            composable(page) {
                com.example.laketownturf.ui.profile.LegalScreen(page) { navController.popBackStack() }
            }
        }

        composable(Routes.SIGN_IN) {
            val signInViewModel: SignInViewModel = viewModel()

            SignInScreen(
                viewModel = signInViewModel,
                onSignInSuccess = { result ->
                    when (result) {
                        is SignInResult.Active -> {
                            navController.navigate(Routes.HOME) {
                                popUpTo(navController.graph.id) { inclusive = false }
                            }
                        }
                        is SignInResult.Pending -> {
                            navController.navigate(Routes.PENDING) {
                                popUpTo(navController.graph.id) { inclusive = false }
                            }
                        }
                        is SignInResult.NoAccount -> {
                            navController.navigate(Routes.COMPLETE_PROFILE) {
                                popUpTo(Routes.SIGN_IN) { inclusive = true }
                            }
                        }
                    }
                },
            )
        }

        composable(Routes.COMPLETE_PROFILE) {
            val completeProfileViewModel: CompleteProfileViewModel = viewModel()

            CompleteProfileScreen(
                viewModel = completeProfileViewModel,
                onSignOut = {
                    authRepository.signOut()
                    navController.navigate(Routes.SIGN_IN) {
                        popUpTo(navController.graph.id) { inclusive = false }
                    }
                },
                onProfileComplete = {
                    navController.navigate(Routes.PENDING) {
                        popUpTo(navController.graph.id) { inclusive = false }
                    }
                },
                onEnableReminders = onEnableProfileReminders,
                onLegal = { navController.navigate(it) },
            )
        }

        composable(Routes.PENDING) {
            val scope = rememberCoroutineScope()
            var isRefreshing by remember { mutableStateOf(false) }
            var isInitialLoad by remember { mutableStateOf(true) }
            var userStatus by remember { mutableStateOf(UserStatus.PENDING) }
            var userReason by remember { mutableStateOf<String?>(null) }

            LaunchedEffect(Unit) {
                val uid = authRepository.currentUser?.uid
                if (uid != null) {
                    users.value.observeUser(uid).collect { user ->
                        if (user != null) {
                            userStatus = user.status
                            userReason = user.revocationReason
                            isInitialLoad = false
                        }
                    }
                } else {
                    isInitialLoad = false
                }
            }

            if (isInitialLoad) {
                androidx.compose.foundation.layout.Box(
                    modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
                    contentAlignment = androidx.compose.ui.Alignment.Center
                ) {
                    androidx.compose.material3.CircularProgressIndicator(
                        color = com.example.laketownturf.theme.AmberCTA
                    )
                }
            } else {
                PendingApprovalScreen(
                status = userStatus,
                reason = userReason,
                isLoading = isRefreshing,
                onRefreshStatus = {
                    scope.launch {
                        isRefreshing = true
                        val uid = authRepository.currentUser?.uid
                        if (uid != null) {
                            val result = users.value.getUser(uid)
                            val user = result.getOrNull()
                            if (user != null) {
                                userStatus = user.status
                                userReason = user.revocationReason
                            }
                            if (user?.status == UserStatus.ACTIVE) {
                                navController.navigate(Routes.HOME) {
                                    popUpTo(navController.graph.id) { inclusive = false }
                                }
                            }
                        }
                        isRefreshing = false
                    }
                },
                onLogout = {
                    authRepository.signOut()
                    navController.navigate(Routes.SIGN_IN) {
                        popUpTo(navController.graph.id) { inclusive = false }
                    }
                },
            )
            }
        }

        // ── Main App Screens (with Bottom Nav) ────────────────────

        composable(
            route = Routes.HOME_ROUTE,
            arguments = listOf(
                androidx.navigation.navArgument("date") { type = androidx.navigation.NavType.StringType; nullable = true; defaultValue = null },
                androidx.navigation.navArgument("slotId") { type = androidx.navigation.NavType.StringType; nullable = true; defaultValue = null }
            ),
            deepLinks = listOf(
                navDeepLink { uriPattern = "laketownturf://home?date={date}&slotId={slotId}" },
                navDeepLink { uriPattern = "laketownturf://invite?date={date}&slotId={slotId}" },
                navDeepLink { uriPattern = "https://lake-town-turf-admin.netlify.app/home?date={date}&slotId={slotId}" },
                navDeepLink { uriPattern = "https://lake-town-turf-admin.netlify.app/invite?date={date}&slotId={slotId}" }
            )
        ) { backStackEntry ->
            val date = backStackEntry.arguments?.getString("date")
            val slotId = backStackEntry.arguments?.getString("slotId")
            
            MainScreenWithBottomNav(navController = navController, currentTab = BottomNavItem.HOME, deepLinkDate = date, deepLinkSlotId = slotId)
        }

        composable(
            route = Routes.BOOKINGS_ROUTE,
            arguments = listOf(
                androidx.navigation.navArgument("bookingId") { type = androidx.navigation.NavType.StringType; nullable = true; defaultValue = null }
            ),
            deepLinks = listOf(
                navDeepLink { uriPattern = "laketownturf://bookings?bookingId={bookingId}" },
                navDeepLink { uriPattern = "laketownturf://booking/{bookingId}" },
                navDeepLink { uriPattern = "https://lake-town-turf-admin.netlify.app/bookings?bookingId={bookingId}" },
                navDeepLink { uriPattern = "https://lake-town-turf-admin.netlify.app/booking/{bookingId}" }
            )
        ) { backStackEntry ->
            val bookingId = backStackEntry.arguments?.getString("bookingId")
            MainScreenWithBottomNav(navController = navController, currentTab = BottomNavItem.BOOKINGS, deepLinkBookingId = bookingId)
        }

        composable(
            Routes.PROFILE,
            deepLinks = listOf(
                navDeepLink { uriPattern = "laketownturf://profile" },
                navDeepLink { uriPattern = "https://lake-town-turf-admin.netlify.app/profile" }
            )
        ) {
            MainScreenWithBottomNav(navController = navController, currentTab = BottomNavItem.PROFILE)
        }
        
        composable(Routes.FAVORITES) {
            com.example.laketownturf.ui.profile.FavoritesScreen(
                viewModel = viewModel(mainOwner(navController)),
                onNavigateBack = { navController.popBackStack() }
            )
        }
        
        composable(Routes.ANALYTICS, deepLinks = listOf(navDeepLink { uriPattern = "laketownturf://analytics" })) {
            com.example.laketownturf.ui.profile.AnalyticsScreen(
                viewModel = viewModel(mainOwner(navController)),
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(Routes.NOTIFICATIONS) {
            com.example.laketownturf.ui.profile.NotificationPreferences(notificationSettings) { navController.popBackStack() }
        }
        composable(Routes.OFFICE) {
            com.example.laketownturf.ui.profile.OfficeScreen(viewModel<ProfileViewModel>(mainOwner(navController))) { navController.popBackStack() }
        }
        composable(Routes.FEEDBACK + "?thread={thread}",
            arguments = listOf(androidx.navigation.navArgument("thread") { type = androidx.navigation.NavType.StringType; nullable = true; defaultValue = null }),
            deepLinks = listOf(navDeepLink { uriPattern = "laketownturf://feedback?thread={thread}" })
        ) { entry ->
            FeedbackScreen(cache = feedbackCache, thread = entry.arguments?.getString("thread"), onNavigateBack = { navController.popBackStack() })
        }
    }
}

// Reuse live screen data until the signed-in Home entry is removed.
@Composable
private fun mainOwner(nav: NavHostController): androidx.lifecycle.ViewModelStoreOwner {
    val local = checkNotNull(androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner.current)
    return remember(local) { runCatching { nav.getBackStackEntry(Routes.HOME_ROUTE) }.getOrNull() ?: local }
}

@Composable
private fun MainScreenWithBottomNav(
    navController: NavHostController,
    currentTab: BottomNavItem,
    deepLinkDate: String? = null,
    deepLinkSlotId: String? = null,
    deepLinkBookingId: String? = null
) {
    val owner = mainOwner(navController)
    val home = currentTab == BottomNavItem.HOME
    var exitArmed by remember { mutableStateOf(false) }
    val currentEntry by navController.currentBackStackEntryAsState()
    val atRoot = currentEntry?.destination?.route == Routes.HOME_ROUTE
    LaunchedEffect(exitArmed, atRoot) {
        if (exitArmed && atRoot) kotlinx.coroutines.delay(2000)
        exitArmed = false
    }
    // Let Android handle the second gesture and its predictive launcher preview.
    androidx.activity.compose.BackHandler(enabled = home && atRoot && !exitArmed) {
        exitArmed = true
    }
    // NavHost handles normal tab gestures. A standalone deep link may lack Home.
    val missingHome = !home && navController.previousBackStackEntry?.destination?.route != Routes.HOME_ROUTE
    androidx.activity.compose.BackHandler(enabled = missingHome) {
        navController.navigate(Routes.HOME) { popUpTo(navController.graph.id) }
    }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = {
            if (exitArmed && atRoot) {
                androidx.compose.material3.Surface(
                    modifier = Modifier.padding(12.dp),
                    shape = MaterialTheme.shapes.extraLarge,
                    color = MaterialTheme.colorScheme.inverseSurface,
                    contentColor = MaterialTheme.colorScheme.inverseOnSurface
                ) {
                    Text("Press back again to exit", Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                        style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        bottomBar = {
            AppBottomBar(currentRoute = currentTab.route, onItemClick = { item ->
                if (item == BottomNavItem.HOME && !missingHome) {
                    navController.popBackStack(Routes.HOME_ROUTE, false, saveState = true)
                } else {
                    navController.navigate(item.route) {
                        popUpTo(Routes.HOME_ROUTE) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
            })
        }
    ) { padding ->
        // Consume padding
        androidx.compose.foundation.layout.Box(modifier = Modifier.padding(padding)) {
            when (currentTab) {
                BottomNavItem.HOME -> HomeScreen(
                    deepLinkDate = deepLinkDate,
                    deepLinkSlotId = deepLinkSlotId
                )
                BottomNavItem.BOOKINGS -> BookingsScreen(
                    viewModel = viewModel(owner),
                    deepLinkBookingId = deepLinkBookingId,
                    onNavigateToReceipt = { /* unused */ },
                    onBookAgain = { booking ->
                        com.example.laketownturf.utils.SharedBookingState.pendingRebookData = booking
                        navController.navigate(Routes.HOME) {
                            popUpTo(Routes.HOME_ROUTE) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                )
                BottomNavItem.PROFILE -> ProfileScreen(
                    viewModel = viewModel(owner),
                    onLegal = { navController.navigate(it) },
                    onLogout = {
                        AuthRepository().signOut()
                        navController.navigate(Routes.SIGN_IN) {
                            popUpTo(navController.graph.id) { inclusive = false }
                        }
                    },
                    onNavigateToFavorites = { navController.navigate(Routes.FAVORITES) },
                    onNavigateToAnalytics = { navController.navigate(Routes.ANALYTICS) },
                    onPreferences = { navController.navigate(Routes.NOTIFICATIONS) },
                    onOffice = { navController.navigate(Routes.OFFICE) },
                    onNavigateToFeedback = { navController.navigate(Routes.FEEDBACK) }
                )
            }
        }
    }
}
