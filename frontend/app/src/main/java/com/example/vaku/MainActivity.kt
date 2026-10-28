package com.example.vaku

import android.app.Activity
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.graphics.Color as AndroidColor
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.vaku.data.PhotoHashIndexer
import com.example.vaku.ui.navigation.Screen
import com.example.vaku.ui.presentation.auth_screens.SignInScreen
import com.example.vaku.ui.presentation.auth_screens.SignUpScreen
import com.example.vaku.ui.presentation.auth_screens.WelcomeScreen
import com.example.vaku.ui.presentation.auth_screens.ForgotPasswordScreen
import com.example.vaku.ui.presentation.common.LoginRequiredSheet
import com.example.vaku.ui.presentation.common.glass
import com.example.vaku.ui.presentation.common.hazeGlass
import com.example.vaku.ui.presentation.home_screen.HomeScreen
import com.example.vaku.ui.presentation.collections_screen.CollectionsScreen
import com.example.vaku.ui.presentation.profile_screen.ProfileScreen
import com.example.vaku.ui.presentation.search_screen.SearchScreen
import com.example.vaku.ui.theme.VakuTheme
import dagger.hilt.android.AndroidEntryPoint
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.flow.filter
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var hashIndexer: PhotoHashIndexer      // import javax.inject.Inject

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        hashIndexer.start()
        enableEdgeToEdge(
            // Vaku has navy headers under the status bar, so use light icons
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        )

        setContent {
            val systemDark = isSystemInDarkTheme()
            var dark by rememberSaveable { mutableStateOf(systemDark) }

            VakuTheme(darkTheme = dark) {
                val mainViewModel: MainViewModel = hiltViewModel()
                val session by mainViewModel.session.collectAsStateWithLifecycle()
                val isAuthenticated = session?.isAuthenticated == true

                // Android 13+: ask for the notification permission the first time an upload starts.
                // Uploads work without it. Only the progress and "uploads paused" notifications stay hidden.
                val notificationPermission = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission()
                ) { /* nothing to do: a "no" just means no notifications */ }
                val uploadRunning by mainViewModel.uploadRunning.collectAsStateWithLifecycle()
                var askedForNotifications by rememberSaveable { mutableStateOf(false) }

                LaunchedEffect(uploadRunning) {
                    if (uploadRunning &&
                        !askedForNotifications &&
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        ContextCompat.checkSelfPermission(
                            this@MainActivity, Manifest.permission.POST_NOTIFICATIONS
                        ) != PackageManager.PERMISSION_GRANTED
                    ) {
                        askedForNotifications = true
                        notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }

                val navController = rememberNavController()

                // One Haze state for the whole app: the screens record their content into it (hazeSource),
                // and the headers, selection bars and this bottom bar blur from it (hazeEffect).
                val hazeState = remember { HazeState() }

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

                // Signed out (or token expired) after being logged in -> back to Log in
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
                        onLogin = {
                            showLoginSheet = false
                            navController.navigate(Screen.LoginScreen) { launchSingleTop = true }
                        },
                        onSignUp = {
                            showLoginSheet = false
                            navController.navigate(Screen.SignUpScreen) { launchSingleTop = true }
                        },
                    )
                }

                val backStackEntry by navController.currentBackStackEntryAsState()
                val destination = backStackEntry?.destination

                // Bottom bar only on the three main screens
                val tabs = listOf(
                    Triple(Screen.HomeScreen, "Home", painterResource(R.drawable.rounded_home_24)),
                    Triple(Screen.PrivacyScreen, "Collections", painterResource(R.drawable.rounded_photo_library_24)),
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

                val onWelcome = destination?.hasRoute(Screen.WelcomeScreen::class) == true

                SideEffect {
                    val window = (view.context as Activity).window
                    val controller = WindowCompat.getInsetsController(window, view)
                    controller.isAppearanceLightStatusBars = darkStatusIcons
                    controller.isAppearanceLightNavigationBars = !dark && !onWelcome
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
                            VakuBottomBar(
                                hazeState = hazeState,
                                items = tabs,
                                isSelected = { screen ->
                                    destination?.hierarchy?.any { it.hasRoute(screen::class) } == true
                                },
                                onClick = { screen ->
                                    val go = {
                                        navController.navigate(screen) {
                                            popUpTo(Screen.HomeScreen) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    }
                                    if (screen != Screen.HomeScreen) requireAuth { go() } else go()
                                },
                                isDark = dark,
                            )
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
                        modifier = Modifier.fillMaxSize()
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

                        composable<Screen.ForgotPasswordScreen> {
                            ForgotPasswordScreen(
                                onBackToSignIn = { navController.popBackStack() }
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
                                },
                                onForgotPassword = { navController.navigate(Screen.ForgotPasswordScreen) },
                                onContinueAsGuest = {
                                    mainViewModel.completeOnboarding()
                                    navController.navigate(Screen.HomeScreen) {
                                        popUpTo(0) { inclusive = true }
                                        launchSingleTop = true
                                    }
                                },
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
                                },
                                onContinueAsGuest = {
                                    mainViewModel.completeOnboarding()
                                    navController.navigate(Screen.HomeScreen) {
                                        popUpTo(0) { inclusive = true }
                                        launchSingleTop = true
                                    }
                                },
                            )
                        }

                        // ========== Main App Screens ==========

                        composable<Screen.HomeScreen> {
                            HomeScreen(
                                hazeState = hazeState,
                                dark = dark,
                                isSignedIn = isAuthenticated,
                                onLoginRequired = { showLoginSheet = true },
                                contentPadding = innerPadding,
                                onProfileClick = {
                                    requireAuth {
                                        navController.navigate(Screen.ProfileScreen) {
                                            popUpTo(Screen.HomeScreen) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    }
                                },
                                onSearchClick = { navController.navigate(Screen.SearchScreen) },
                            )
                        }

                        composable<Screen.SearchScreen> {
                            SearchScreen(
                                hazeState = hazeState,
                                dark = dark,
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable<Screen.PrivacyScreen> {
                            CollectionsScreen(
                                hazeState = hazeState,
                                contentPadding = innerPadding,
                                dark = dark,
                            )
                        }

                        composable<Screen.ProfileScreen> {
                            ProfileScreen(
                                hazeState = hazeState,
                                contentPadding = innerPadding,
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

/** Floating frosted-glass pill with a lens that slides (and overshoots a little) to the selected tab. */
@Composable
private fun VakuBottomBar(
    hazeState: HazeState,
    items: List<Triple<Screen, String, Painter>>,
    isSelected: (Screen) -> Boolean,
    onClick: (Screen) -> Unit,
    isDark: Boolean,
) {
    val tabWidth = 84.dp
    val tabHeight = 56.dp
    val selectedIndex = items.indexOfFirst { isSelected(it.first) }.coerceAtLeast(0)

    val lensX by animateDpAsState(
        targetValue = tabWidth * selectedIndex,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow),
        label = "lensX",
    )

    // The lens is a little more opaque than the bar, so the selected tab stands out on the blur
    val lensFill = Brush.verticalGradient(
        if (isDark) listOf(Color.Black.copy(alpha = 0.50f), Color.Black.copy(alpha = 0.35f))
        else listOf(Color.White.copy(alpha = 0.95f), Color.White.copy(alpha = 0.70f))
    )

    val rim = if (isDark) Color.White.copy(alpha = 0.06f)
    else Color.Black.copy(alpha = 0.14f)


    Box(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 40.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .hazeGlass(hazeState, CircleShape, isDark, blurRadius = 16.dp)
                .padding(6.dp),
        ) {
            // Sliding glass lens
            Box(
                Modifier
                    .offset(x = lensX)
                    .size(tabWidth, tabHeight)
                    .clip(CircleShape)
                    .glass(CircleShape, isDark, elevation = 10.dp, fill = lensFill, rim = rim)
                    .border(0.8.dp, Color.White.copy(alpha = if (isDark) 0.35f else 0.9f), CircleShape),
            )

            Row {
                items.forEach { (screen, label, icon) ->
                    val selected = isSelected(screen)
                    val fg = if (selected) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
                    Column(
                        Modifier
                            .size(tabWidth, tabHeight)
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { onClick(screen) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(icon, contentDescription = label, tint = fg, modifier = Modifier.size(24.dp))
                        Spacer(Modifier.height(2.dp))
                        Text(
                            label,
                            color = fg,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}