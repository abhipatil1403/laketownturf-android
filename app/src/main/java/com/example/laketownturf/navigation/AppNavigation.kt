package com.example.laketownturf.navigation

import android.net.Uri
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.navigation.compose.currentBackStackEntryAsState
import com.google.firebase.firestore.Source
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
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
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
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
}

/**
 * Root-level navigation composable.
 * Determines the start destination based on auth state and user status.
 */
@Composable
fun AppNavigation(
    themeReady: Deferred<Unit>,
    onRouteReady: () -> Unit,
    pendingLink: Uri?,
    consumeLink: () -> Unit,
    onPlayerReady: () -> Unit,
) {
    val authRepository = remember { lazy { AuthRepository() } }
    val userRepository = remember { lazy { UserRepository() } }
    var retry by remember { mutableStateOf(0) }
    var loadingProfile by remember { mutableStateOf(false) }
    var lookupFailed by remember { mutableStateOf(false) }
    var initial by remember { mutableStateOf<Pair<String?, String>?>(null) }

    LaunchedEffect(retry) {
        val uid = withContext(Dispatchers.IO) { authRepository.value.currentUser?.uid }
        val cached = uid?.let {
            withContext(Dispatchers.IO) {
                userRepository.value.getUser(it, Source.CACHE).getOrNull()
            }
        }
        themeReady.await()
        if (uid == null) {
            initial = null to Routes.SIGN_IN
        } else if (cached != null) {
            initial = uid to profileRoute(cached.status)
        } else {
            // Only a successful server read can establish that a profile does not exist.
            loadingProfile = true
            val result = withTimeoutOrNull(10_000) {
                withContext(Dispatchers.IO) { userRepository.value.getUser(uid, Source.SERVER) }
            }
            if (result == null || result.isFailure) {
                lookupFailed = true
            } else {
                initial = uid to profileRoute(result.getOrNull()?.status)
            }
            loadingProfile = false
        }
    }

    val launch = initial
    if (launch == null) {
        if (loadingProfile || lookupFailed) {
            Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally) {
                if (lookupFailed) {
                    Text("Could not load your player profile. Check your connection.")
                    Button(onClick = { lookupFailed = false; loadingProfile = true; retry++ }) { Text("Try again") }
                } else {
                    Text("Connecting to your player profile…")
                }
                Button(onClick = {
                    authRepository.value.signOut()
                    consumeLink()
                    lookupFailed = false
                    loadingProfile = false
                    retry++
                }) { Text("Sign out") }
            }
            SideEffect(onRouteReady)
        }
        return
    }
    // A restored back stack belongs only to the same player and access level.
    key(launch.first, launch.second) {
        PlayerGraph(launch.second, authRepository.value, userRepository, onRouteReady,
            pendingLink, consumeLink, onPlayerReady)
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
) {
    val navController = rememberNavController()
    var landingSeen by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    // Global real-time observer to kick out revoked users or admit approved users instantly
    val session by remember { authRepository.observeAuthState() }.collectAsState(authRepository.currentUser)
    LaunchedEffect(session?.uid) {
        val uid = session?.uid
        if (uid != null) {
            try {
                users.value.observeUser(uid).collect { user ->
                    if (user != null) {
                        val currentRoute = navController.currentDestination?.route
                        if (user.status != UserStatus.ACTIVE) {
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
        if (route?.startsWith("main/") != true) return@LaunchedEffect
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
        navController = navController,
        startDestination = startDestination,
    ) {
        // ── Auth Screens ──────────────────────────────────────────

        composable(Routes.SIGN_IN) {
            val signInViewModel: SignInViewModel = viewModel()

            SignInScreen(
                landingSeen = landingSeen, onStarted = { landingSeen = true },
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
                onNavigateBack = { navController.popBackStack() }
            )
        }
        
        composable(Routes.ANALYTICS) {
            com.example.laketownturf.ui.profile.AnalyticsScreen(
                onNavigateBack = { navController.popBackStack() }
            )
        }
    }
}

@Composable
private fun MainScreenWithBottomNav(
    navController: NavHostController,
    currentTab: BottomNavItem,
    deepLinkDate: String? = null,
    deepLinkSlotId: String? = null,
    deepLinkBookingId: String? = null
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            AppBottomBar(
                currentRoute = currentTab.route,
                onItemClick = { item ->
                    if (currentTab.route == item.route) {
                        // Reset tab state on re-selection
                        val routeToPop = when(item) {
                            BottomNavItem.HOME -> Routes.HOME_ROUTE
                            BottomNavItem.BOOKINGS -> Routes.BOOKINGS_ROUTE
                            BottomNavItem.PROFILE -> Routes.PROFILE
                        }
                        navController.popBackStack(routeToPop, inclusive = true, saveState = false)
                        navController.navigate(item.route)
                    } else {
                        navController.navigate(item.route) {
                            // Pop up to the start destination to avoid building up a large stack
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                }
            )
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
                    deepLinkBookingId = deepLinkBookingId,
                    onNavigateToReceipt = { /* unused */ },
                    onBookAgain = { booking ->
                        com.example.laketownturf.utils.SharedBookingState.pendingRebookData = booking
                        navController.navigate(Routes.HOME) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                )
                BottomNavItem.PROFILE -> ProfileScreen(
                    onLogout = {
                        AuthRepository().signOut()
                        navController.navigate(Routes.SIGN_IN) {
                            popUpTo(navController.graph.id) { inclusive = false }
                        }
                    },
                    onNavigateToFavorites = { navController.navigate(Routes.FAVORITES) },
                    onNavigateToAnalytics = { navController.navigate(Routes.ANALYTICS) }
                )
            }
        }
    }
}
