package com.example.vaku

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.vaku.ui.navigation.Screen
import com.example.vaku.ui.presentation.auth_screens.SignInScreen
import com.example.vaku.ui.presentation.auth_screens.SignUpScreen
import com.example.vaku.ui.presentation.auth_screens.WelcomeScreen
import com.example.vaku.ui.presentation.common.LoginRequiredSheet
import com.example.vaku.ui.presentation.home_screen.HomeScreen
import com.example.vaku.ui.presentation.privacy_screen.CollectionsScreen
import com.example.vaku.ui.presentation.profile_screen.ProfileScreen
import com.example.vaku.ui.presentation.search_screen.SearchScreen
import com.example.vaku.ui.theme.VakuTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.filter

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            // Vaku has navy headers under the status bar, so use light icons
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT)
        )

        setContent {
            val systemDark = isSystemInDarkTheme()
            var dark by rememberSaveable { mutableStateOf(systemDark) }

            VakuTheme(darkTheme = dark) {
                val mainViewModel: MainViewModel = hiltViewModel()
                val session by mainViewModel.session.collectAsStateWithLifecycle()
                val isAuthenticated = session?.isAuthenticated == true

                val navController = rememberNavController()

                // Decided exactly once, when the stored session has been read.
                var startDestination by remember { mutableStateOf<Screen?>(null) }
                LaunchedEffect(session) {
                    val s = session ?: return@LaunchedEffect
                    if (startDestination == null) {
                        startDestination = when {
                            s.isAuthenticated -> Screen.HomeScreen
                            !s.onboardingDone -> Screen.WelcomeScreen   // first launch only
                            else -> Screen.HomeScreen                    // guest
                        }
                    }
                }

                // Signed out (or token expired) after being logged in -> back to Login
                var wasAuthenticated by remember { mutableStateOf<Boolean?>(null) }
                LaunchedEffect(session?.isAuthenticated) {
                    val now = session?.isAuthenticated ?: return@LaunchedEffect
                    if (wasAuthenticated == true && !now) {
                        navController.navigate(Screen.LoginScreen) {
                            popUpTo(0) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                    wasAuthenticated = now
                }

                // Guest tapped something that needs an account
                var showLoginSheet by remember { mutableStateOf(false) }
                val requireAuth: (() -> Unit) -> Unit = { action ->
                    if (isAuthenticated) action() else showLoginSheet = true
                }

                if (showLoginSheet) {
                    LoginRequiredSheet(
                        onDismiss = { showLoginSheet = false },
                        onLogin = { navController.navigate(Screen.LoginScreen) { launchSingleTop = true } },
                        onSignUp = { navController.navigate(Screen.SignUpScreen) { launchSingleTop = true } },
                    )
                }

                val backStackEntry by navController.currentBackStackEntryAsState()
                val destination = backStackEntry?.destination

                // Bottom bar only on the three main screens
                val tabs = listOf(
                    Triple(Screen.HomeScreen, "Home", painterResource(R.drawable.rounded_home_24)),
                    Triple(Screen.PrivacyScreen, "Privacy", painterResource(R.drawable.rounded_shield_24)),
                    Triple(Screen.ProfileScreen, "Profile", painterResource(R.drawable.rounded_person_24)),
                )
                val showBottomBar = tabs.any { (screen, _, _) ->
                    destination?.hierarchy?.any { it.hasRoute(screen::class) } == true
                }

                // Home, Search and Privacy have a light header in light mode → dark status bar icons
                val lightHeaderScreen = destination?.let {
                    it.hasRoute(Screen.HomeScreen::class) ||
                            it.hasRoute(Screen.PrivacyScreen::class) ||
                            it.hasRoute(Screen.SearchScreen::class)
                } == true
                val darkStatusIcons = !dark && lightHeaderScreen

                val view = LocalView.current
                SideEffect {
                    val window = (view.context as Activity).window
                    val controller = WindowCompat.getInsetsController(window, view)
                    controller.isAppearanceLightStatusBars = darkStatusIcons
                    controller.isAppearanceLightNavigationBars = !dark
                }

                val snackbarHostState = remember { SnackbarHostState() }

                LaunchedEffect(Unit) {
                    mainViewModel.sessionExpired.filter { it }.collect {
                        mainViewModel.consumeSessionExpired()
                        snackbarHostState.showSnackbar("Your session expired. Please sign in again.")
                    }
                }

                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    bottomBar = {
                        if (showBottomBar) {
                            val colors = MaterialTheme.colorScheme
                            NavigationBar(
                                containerColor = colors.surface,
                                contentColor = colors.onSurface,
                                tonalElevation = 0.dp,
                            ) {
                                tabs.forEach { (screen, label, icon: Painter) ->
                                    val needsAuth = screen != Screen.HomeScreen
                                    NavigationBarItem(
                                        selected = destination?.hierarchy?.any { it.hasRoute(screen::class) } == true,
                                        onClick = {
                                            val go = {
                                                navController.navigate(screen) {
                                                    popUpTo(Screen.HomeScreen) { saveState = true }
                                                    launchSingleTop = true
                                                    restoreState = true
                                                }
                                            }
                                            if (needsAuth) requireAuth { go() } else go()
                                        },
                                        icon = { Icon(icon, contentDescription = label) },
                                        label = { Text(label) },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = colors.primary,
                                            selectedTextColor = colors.primary,
                                            indicatorColor = colors.primary.copy(alpha = 0.14f),
                                            unselectedIconColor = colors.onSurfaceVariant,
                                            unselectedTextColor = colors.onSurfaceVariant,
                                        ),
                                    )
                                }
                            }
                        }
                    },
                    containerColor = MaterialTheme.colorScheme.background,
                ) { innerPadding ->
                    val start = startDestination
                    if (start == null) {
                        // Reading the stored session; avoids flashing the wrong screen.
                        Box(Modifier.fillMaxSize())
                        return@Scaffold
                    }

                    NavHost(
                        navController = navController,
                        startDestination = start,
                        modifier = Modifier.padding(bottom = innerPadding.calculateBottomPadding())
                    ) {
                        // ========== Onboarding + Auth ==========

                        composable<Screen.WelcomeScreen> {
                            WelcomeScreen(
                                onLogin = {
                                    mainViewModel.completeOnboarding()
                                    navController.navigate(Screen.LoginScreen)
                                },
                                onSignUp = {
                                    mainViewModel.completeOnboarding()
                                    navController.navigate(Screen.SignUpScreen)
                                },
                                onSkip = {
                                    mainViewModel.completeOnboarding()
                                    navController.navigate(Screen.HomeScreen) {
                                        popUpTo(Screen.WelcomeScreen) { inclusive = true }
                                        launchSingleTop = true
                                    }
                                },
                            )
                        }

                        composable<Screen.LoginScreen> {
                            SignInScreen(
                                onSignedIn = {
                                    navController.navigate(Screen.HomeScreen) {
                                        popUpTo(0) { inclusive = true }
                                        launchSingleTop = true
                                    }
                                },
                                onGoToSignUp = {
                                    navController.navigate(Screen.SignUpScreen) {
                                        popUpTo(Screen.LoginScreen) { inclusive = true }
                                        launchSingleTop = true
                                    }
                                }
                            )
                        }

                        composable<Screen.SignUpScreen> {
                            SignUpScreen(
                                onSignedUp = {
                                    navController.navigate(Screen.HomeScreen) {
                                        popUpTo(0) { inclusive = true }
                                        launchSingleTop = true
                                    }
                                },
                                onGoToSignIn = {
                                    navController.navigate(Screen.LoginScreen) {
                                        popUpTo(Screen.SignUpScreen) { inclusive = true }
                                        launchSingleTop = true
                                    }
                                }
                            )
                        }

                        // ========== Main App Screens ==========

                        composable<Screen.HomeScreen> {
                            HomeScreen(
                                onProfileClick = {
                                    requireAuth {
                                        navController.navigate(Screen.ProfileScreen) {
                                            popUpTo(Screen.HomeScreen) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    }
                                },
                                onSearchClick = { navController.navigate(Screen.SearchScreen) }
                            )
                        }

                        composable<Screen.SearchScreen> {
                            SearchScreen(onBack = { navController.popBackStack() })
                        }

                        composable<Screen.PrivacyScreen> {
                            CollectionsScreen()
                        }

                        composable<Screen.ProfileScreen> {
                            ProfileScreen(
                                darkTheme = dark,
                                onDarkThemeChange = { dark = it },
                                onSignOut = mainViewModel::signOut,
                            )
                        }
                    }
                }
            }
        }
    }
}