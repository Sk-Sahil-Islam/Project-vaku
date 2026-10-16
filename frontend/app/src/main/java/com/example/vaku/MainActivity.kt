package com.example.vaku

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.vaku.ui.navigation.Screen
import com.example.vaku.ui.presentation.auth_screens.SignInScreen
import com.example.vaku.ui.presentation.auth_screens.SignUpScreen
import com.example.vaku.ui.presentation.home_screen.HomeScreen
import com.example.vaku.ui.presentation.privacy_screen.PrivacyScreen
import com.example.vaku.ui.presentation.profile_screen.ProfileScreen
import com.example.vaku.ui.presentation.search_screen.SearchScreen
import com.example.vaku.ui.theme.VakuTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
//    @Inject
//    lateinit var authStateManager: AuthStateManager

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
                val navController = rememberNavController()
                var isAuthenticated by remember { mutableStateOf<Boolean?>(null) }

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
                    // Follow the in-app theme toggle, not just the system theme
                    controller.isAppearanceLightNavigationBars = !dark
                }

                val startDestination = when (isAuthenticated) {
                    true -> Screen.HomeScreen
                    false -> Screen.LoginScreen
                    null -> Screen.LoginScreen
                }

                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    bottomBar = {
                        if (showBottomBar) {
                            val colors = MaterialTheme.colorScheme
                            NavigationBar(
                                containerColor = colors.surface,
                                contentColor = colors.onSurface,
                                tonalElevation = 0.dp,
                            ) {
                                tabs.forEach { (screen, label, icon: Painter) ->
                                    NavigationBarItem(
                                        selected = destination?.hierarchy?.any { it.hasRoute(screen::class) } == true,
                                        onClick = {
                                            navController.navigate(screen) {
                                                popUpTo(Screen.HomeScreen) { saveState = true }
                                                launchSingleTop = true
                                                restoreState = true
                                            }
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
                    NavHost(
                        navController = navController,
                        startDestination = startDestination,
                        modifier = Modifier.padding(bottom = innerPadding.calculateBottomPadding())
                    ) {
                        // ========== Auth Screens ==========

                        composable<Screen.LoginScreen> {
                            SignInScreen(
                                onSignedIn = {
                                    navController.navigate(Screen.HomeScreen) {
                                        popUpTo(Screen.LoginScreen) { inclusive = true }
                                        launchSingleTop = true
                                    }
                                },
                                onGoToSignUp = { navController.navigate(Screen.SignUpScreen) }
                            )
                        }

                        composable<Screen.SignUpScreen> {
                            SignUpScreen(
                                onSignedUp = {
                                    navController.navigate(Screen.HomeScreen) {
                                        popUpTo(Screen.LoginScreen) { inclusive = true }
                                        launchSingleTop = true
                                    }
                                },
                                onGoToSignIn = { navController.popBackStack() }
                            )
                        }

                        // ========== Main App Screens ==========

                        composable<Screen.HomeScreen> {
                            HomeScreen(
                                onProfileClick = {
                                    navController.navigate(Screen.ProfileScreen) {
                                        popUpTo(Screen.HomeScreen) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                onSearchClick = { navController.navigate(Screen.SearchScreen) }
                            )
                        }

                        composable<Screen.SearchScreen> {
                            SearchScreen(onBack = { navController.popBackStack() })
                        }

                        composable<Screen.PrivacyScreen> {
                            PrivacyScreen()
                        }

                        composable<Screen.ProfileScreen> {
                            ProfileScreen(
                                darkTheme = dark,
                                onDarkThemeChange = { dark = it },
                                onSignOut = {
                                    lifecycleScope.launch {
                                        //authStateManager.setUnauthenticated()
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}