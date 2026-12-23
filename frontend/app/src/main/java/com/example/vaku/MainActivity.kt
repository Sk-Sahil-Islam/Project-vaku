package com.example.vaku

import kotlinx.coroutines.flow.first
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.Lifecycle
import com.example.vaku.ui.components.VakuSnackbarHost
import androidx.activity.compose.BackHandler
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.example.vaku.app.startup.AppStartup
import com.example.vaku.feature.splash.SplashPhase
import com.example.vaku.feature.splash.VakuSplash
import androidx.compose.runtime.DisposableEffect
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.AnimatedVisibility
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.graphics.Color as AndroidColor
import android.os.Bundle
import android.view.WindowInsetsController
import androidx.fragment.app.FragmentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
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
import com.example.vaku.feature.hashing.PhotoHashIndexer
import com.example.vaku.app.navigation.Screen
import com.example.vaku.core.permissions.hasMediaAccess
import com.example.vaku.feature.onboarding.ConsentScreen
import com.example.vaku.feature.onboarding.PhotoAccessScreen
import com.example.vaku.feature.auth.SignInScreen
import com.example.vaku.feature.auth.SignUpScreen
import com.example.vaku.feature.auth.WelcomeScreen
import com.example.vaku.feature.auth.ForgotPasswordScreen
import com.example.vaku.ui.components.NavTab
import com.example.vaku.ui.components.VakuBottomBar
import com.example.vaku.feature.upload.rememberUploadTabStatus
import com.example.vaku.feature.upload.JobStatus
import com.example.vaku.feature.home.HomeScreen
import com.example.vaku.feature.collections.CollectionsScreen
import com.example.vaku.feature.upload.UploadScreen
import com.example.vaku.feature.profile.ChangePasswordScreen
import com.example.vaku.feature.profile.ProfileScreen
import com.example.vaku.feature.search.SearchScreen
import com.example.vaku.feature.vakusearch.VakuSearchScreen
import com.example.vaku.app.navigation.vakuEnter
import com.example.vaku.app.navigation.vakuExit
import com.example.vaku.app.navigation.vakuPopEnter
import com.example.vaku.app.navigation.vakuPopExit
import com.example.vaku.ui.selection.SelectionBadgeDriver
import com.example.vaku.ui.components.ThemeRevealHost
import com.example.vaku.ui.theme.VakuTheme
import dagger.Lazy
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import androidx.compose.runtime.withFrameNanos
import com.example.vaku.app.startup.StartupState
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.flow.filter
import javax.inject.Inject

/** The splash plays once per process: after it, rotating or re-opening the app goes straight to the app. */
@Volatile
private var splashShownInThisProcess = false

@AndroidEntryPoint
class MainActivity : FragmentActivity() {

    // Lazy on purpose: building these (media, gallery, network, places...) takes a while, and nothing may delay the
    // first frame. They are created right after the splash has been drawn once (see the LaunchedEffect in onCreate).
    @Inject
    lateinit var hashIndexer: Lazy<PhotoHashIndexer>      // import javax.inject.Inject

    @Inject
    lateinit var startupWork: Lazy<AppStartup>

    // The theme chosen in the app (not the phone's). Status/navigation bar icons are derived from it.
    private var barsDark = true

    /**
     * Sets the status / navigation bar icon colour from the in-app theme.
     *
     * On API 30+ it MUST go straight to the platform controller: after a cold start (system splash handing over to
     * the app window) the compat WindowInsetsControllerCompat call alone did not take effect. Older phones use compat.
     */
    private fun applyBarIcons() {
        val light = !barsDark
        if (Build.VERSION.SDK_INT >= 30) {
            val mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                    WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            window.insetsController?.setSystemBarsAppearance(if (light) mask else 0, mask)
        } else {
            WindowCompat.getInsetsController(window, window.decorView).apply {
                isAppearanceLightStatusBars = light
                isAppearanceLightNavigationBars = light
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // The system splash only shows the background colour (the logo is drawn by VakuSplash), and goes away at once.
        val systemSplash = installSplashScreen()
        systemSplash.setOnExitAnimationListener {
            it.remove()
            // Re-apply after the system splash is gone (it can reset the icon colour on a cold start)
            window.decorView.post { applyBarIcons() }
        }

        super.onCreate(savedInstanceState)


        setContent {
            val mainViewModel: MainViewModel = hiltViewModel()
            // The saved choice (default: dark). Not the phone's theme.
            val savedDark by mainViewModel.darkTheme.collectAsStateWithLifecycle()
            // Still reading it from disk: the splash (which has its own colours) covers the screen until it is known,
            // and the app behind it is not shown before that, so the wrong theme can never flash.
            val dark = savedDark ?: true

            // Status / navigation bar icons follow the IN-APP theme (not the phone's). enableEdgeToEdge is the single
            // place that sets them, and it is re-run every time the theme changes.
            DisposableEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(
                        AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT
                    ) { dark },
                    navigationBarStyle = SystemBarStyle.auto(
                        AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT
                    ) { dark },
                )
                barsDark = dark
                applyBarIcons()
                onDispose { }
            }

            VakuTheme(darkTheme = dark) {

                val session by mainViewModel.session.collectAsStateWithLifecycle()
                val isAuthenticated = session?.isAuthenticated == true

                // ---- Splash ----
                // Skipped when the process is already warm (rotation, re-opening from recents): shown once per process.
                var startup by remember { mutableStateOf<AppStartup?>(null) }

                // The first-launch gates: terms accepted AND photo access granted. Until both are true the app reads no
                // photos and makes no network calls. start() and begin() are safe to call again (they ignore repeats).
                val termsAccepted = session?.termsAccepted == true
                var mediaGranted by remember { mutableStateOf(this@MainActivity.hasMediaAccess()) }
                val gatesPassed = termsAccepted && mediaGranted

                LaunchedEffect(gatesPassed) {
                    if (!gatesPassed) return@LaunchedEffect
                    withFrameNanos { }   // the splash has been drawn once: now (and only now) start the real work
                    startup = withContext(Dispatchers.Default) {
                        hashIndexer.get().start()
                        startupWork.get().also { it.begin() }   // gallery, layout, hashing, thumbnails, network warm-up
                    }
                }
                val startupFlow = remember(startup) { startup?.state ?: MutableStateFlow(StartupState()) }
                val startupState by startupFlow.collectAsStateWithLifecycle()
                var splashPhase by remember {
                    mutableStateOf(if (splashShownInThisProcess) SplashPhase.Done else SplashPhase.Loading)
                }
                val appVisible = splashPhase != SplashPhase.Loading
                // Before the gates are passed there is no startup work to wait for: the splash can end and the consent screen opens
                val splashReady = savedDark != null && session != null && (startupState.finished || !gatesPassed)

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
                val hazeState = rememberHazeState()

                // Decided exactly once, when the stored session has been read.
                var startDestination by remember { mutableStateOf<Screen?>(null) }
                LaunchedEffect(session) {
                    val s = session ?: return@LaunchedEffect
                    if (startDestination == null) {
                        startDestination = when {
                            !s.termsAccepted -> Screen.ConsentScreen                              // fresh install, or the terms changed
                            !this@MainActivity.hasMediaAccess() -> Screen.PhotoAccessScreen      // photo access missing
                            s.isAuthenticated -> Screen.HomeScreen
                            !s.onboardingDone -> Screen.WelcomeScreen   // first launch only
                            else -> Screen.HomeScreen                    // guest
                        }
                    }
                }

                LifecycleEventEffect(Lifecycle.Event.ON_START) {
                    mainViewModel.verifySession()
                    mainViewModel.refreshTags()
                }

                // Signed out (or token expired) after being logged in -> back to Log in
                var wasAuthenticated by remember { mutableStateOf<Boolean?>(null) }
                LaunchedEffect(session?.isAuthenticated) {
                    val now = session?.isAuthenticated ?: return@LaunchedEffect
                    if (wasAuthenticated == true && !now) {
                        // The startup check can finish while the splash is still up: wait until the screens exist
                        navController.currentBackStackEntryFlow.first()
                        navController.navigate(Screen.LoginScreen) {
                            popUpTo(0) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                    wasAuthenticated = now
                }

                // Guests can use every screen. Only the sign-in / create-account buttons lead to the auth screens.
                val goToLogin: () -> Unit = {
                    navController.navigate(Screen.LoginScreen) { launchSingleTop = true }
                }
                val goToSignUp: () -> Unit = {
                    navController.navigate(Screen.SignUpScreen) { launchSingleTop = true }
                }

                // Where the person lands once both first-launch gates are done (same rule as before the gates existed)
                val afterGates: () -> Screen = {
                    val s = session
                    if (s?.isAuthenticated == true || s?.onboardingDone == true) Screen.HomeScreen else Screen.WelcomeScreen
                }

                val backStackEntry by navController.currentBackStackEntryAsState()
                val destination = backStackEntry?.destination

                // Bottom bar only on the three main screens
                val tabs = listOf(
                    NavTab(Screen.HomeScreen, "Home", R.drawable.avd_nav_home),
                    NavTab(Screen.PrivacyScreen, "Collections", R.drawable.avd_nav_collections),
                    NavTab(Screen.UploadScreen, "Vaku", R.drawable.avd_nav_vaku_search),
                )
                val showBottomBar = tabs.any { (screen, _, _) ->
                    destination?.hierarchy?.any { it.hasRoute(screen::class) } == true
                }

                // The Upload tab shows the upload (liquid orb); while photos are checked it is dimmed (uploads are locked)
                val uploadState by mainViewModel.uploadState.collectAsStateWithLifecycle()
                val checkingPhotos by mainViewModel.checkingPhotos.collectAsStateWithLifecycle()
                val uploadTabStatus = rememberUploadTabStatus(uploadState)

                val snackbarHostState = remember { SnackbarHostState() }
                val notify = com.example.vaku.ui.components.rememberNotifier(snackbarHostState)

                LaunchedEffect(Unit) {
                    mainViewModel.sessionExpired.filter { it }.collect {
                        mainViewModel.consumeSessionExpired()
                        notify("Your session expired. Please sign in again.")
                    }
                }

                // Upload results on screens that don't show them themselves (Home, Collections and Upload do)
                val screenShowsUploads = listOf(Screen.HomeScreen, Screen.PrivacyScreen, Screen.UploadScreen)
                    .any { screen -> destination?.hasRoute(screen::class) == true }
                val showUploadsHere by androidx.compose.runtime.rememberUpdatedState(!screenShowsUploads)
                LaunchedEffect(Unit) {
                    mainViewModel.uploadEvents.collect { if (showUploadsHere) notify(it) }
                }

                LaunchedEffect(Unit) {
                    mainViewModel.profileAvatar.collect { com.example.vaku.ui.components.CurrentAvatar.id = it }
                }

                // One fade for every selection badge on screen; Home and Collections both hide the tab bar while selecting
                SelectionBadgeDriver(selecting = com.example.vaku.ui.selection.BottomBarVisibility.hidden)

                // Hosts the circular dark/light reveal started by the toggle on the Profile screen
                ThemeRevealHost(Modifier.fillMaxSize()) {
                    if (appVisible) Scaffold(
                        modifier = Modifier.fillMaxSize(),
                        snackbarHost = { VakuSnackbarHost(snackbarHostState) },
                        bottomBar = {
                            // Slides away while photos are selected: the selection bar takes its place
                            androidx.compose.animation.AnimatedVisibility(
                                visible = showBottomBar && !com.example.vaku.ui.selection.BottomBarVisibility.hidden,
                                // Drops away quickly when the selection bar takes over, and comes back once it has left
                                enter = androidx.compose.animation.slideInVertically(
                                    androidx.compose.animation.core.tween(
                                        320, delayMillis = 90,
                                        easing = androidx.compose.animation.core.FastOutSlowInEasing,
                                    ),
                                ) { it } + fadeIn(androidx.compose.animation.core.tween(220, delayMillis = 90)),
                                exit = androidx.compose.animation.slideOutVertically(
                                    androidx.compose.animation.core.tween(
                                        150,
                                        easing = androidx.compose.animation.core.FastOutSlowInEasing,
                                    ),
                                ) { it } + fadeOut(androidx.compose.animation.core.tween(100)),
                            ) {
                                VakuBottomBar(
                                    hazeState = hazeState,
                                    items = tabs,
                                    isSelected = { screen ->
                                        destination?.hierarchy?.any { it.hasRoute(screen::class) } == true
                                    },
                                    onClick = { screen ->
                                        navController.navigate(screen) {
                                            popUpTo(Screen.HomeScreen) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    isDark = dark,
                                    uploadStatus = uploadTabStatus,
                                    uploadDimmed = checkingPhotos && isAuthenticated,
                                    onUploadPauseResume = {
                                        uploadState.active?.let { job ->
                                            if (job.status == JobStatus.Paused) mainViewModel.resumeUpload(job.id)
                                            else mainViewModel.pauseUpload(job.id)
                                        }
                                    },
                                    onUploadCancel = {
                                        uploadState.active?.let { mainViewModel.cancelUpload(it.id) }
                                    },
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
                            modifier = Modifier.fillMaxSize(),
                            enterTransition = { vakuEnter() },
                            exitTransition = { vakuExit() },
                            popEnterTransition = { vakuPopEnter() },
                            popExitTransition = { vakuPopExit() },
                        ) {
                            // ========== First-launch gates ==========

                            composable<Screen.ConsentScreen> {
                                ConsentScreen(
                                    onAccept = {
                                        mainViewModel.acceptTerms()
                                        val next = if (this@MainActivity.hasMediaAccess()) afterGates() else Screen.PhotoAccessScreen
                                        navController.navigate(next) {
                                            popUpTo(Screen.ConsentScreen) { inclusive = true }
                                            launchSingleTop = true
                                        }
                                    },
                                    onDecline = { finish() },
                                )
                            }

                            composable<Screen.PhotoAccessScreen> {
                                PhotoAccessScreen(
                                    onGranted = {
                                        mediaGranted = true                     // starts the gallery reading, hashing, etc.
                                        mainViewModel.onPhotoAccessGranted()
                                        navController.navigate(afterGates()) {
                                            popUpTo(Screen.PhotoAccessScreen) { inclusive = true }
                                            launchSingleTop = true
                                        }
                                    },
                                )
                            }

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
                                    contentPadding = innerPadding,
                                    onSearchClick = { navController.navigate(Screen.SearchScreen) },
                                )
                            }

                            composable<Screen.SearchScreen> {
                                SearchScreen(
                                    hazeState = hazeState,
                                    dark = dark,
                                    onBack = { navController.popBackStack() },
                                    // This block's receiver is the screen's AnimatedContentScope: Search animates itself with it
                                    transition = transition,
                                )
                            }

                            composable<Screen.PrivacyScreen> {
                                CollectionsScreen(
                                    hazeState = hazeState,
                                    contentPadding = innerPadding,
                                    dark = dark,
                                    isSignedIn = isAuthenticated,
                                    onProfileClick = {
                                        navController.navigate(Screen.ProfileScreen) { launchSingleTop = true }
                                    },
                                )
                            }

                            composable<Screen.UploadScreen> {
                                UploadScreen(
                                    hazeState = hazeState,
                                    dark = dark,
                                    isSignedIn = isAuthenticated,
                                    contentPadding = innerPadding,
                                    onLogin = goToLogin,
                                    onSignUp = goToSignUp,
                                    onSearchClick = {
                                        navController.navigate(Screen.VakuSearchScreen) { launchSingleTop = true }
                                    },
                                )
                            }

                            composable<Screen.VakuSearchScreen> {
                                VakuSearchScreen(
                                    hazeState = hazeState,
                                    dark = dark,
                                    onBack = { navController.popBackStack() },
                                    onLogin = goToLogin,
                                )
                            }

                            composable<Screen.ProfileScreen> {
                                ProfileScreen(
                                    hazeState = hazeState,
                                    contentPadding = innerPadding,
                                    darkTheme = dark,
                                    onDarkThemeChange = mainViewModel::setDarkTheme,
                                    isSignedIn = isAuthenticated,
                                    onBack = { navController.popBackStack() },
                                    onLogin = goToLogin,
                                    onSignUp = goToSignUp,
                                    onSignOut = mainViewModel::signOut,
                                    onMessage = { notify(it) },
                                    onEditProfile = {
                                        navController.navigate(Screen.EditProfileScreen) { launchSingleTop = true }
                                    },
                                    onChangePassword = {
                                        navController.navigate(Screen.ChangePasswordScreen) { launchSingleTop = true }
                                    },
                                )
                            }

                            composable<Screen.EditProfileScreen> {
                                com.example.vaku.feature.profile.EditProfileScreen(
                                    onBack = { navController.popBackStack() },
                                    onMessage = { notify(it) },
                                )
                            }

                            composable<Screen.ChangePasswordScreen> {
                                ChangePasswordScreen(
                                    onBack = { navController.popBackStack() },
                                    onMessage = { notify(it) },
                                )
                            }
                        }
                    }

                    if (splashPhase != SplashPhase.Done) {
                        VakuSplash(
                            startup = startupState,
                            ready = splashReady,
                            onRevealStart = { splashPhase = SplashPhase.Revealing },
                            onFinished = {
                                splashShownInThisProcess = true
                                splashPhase = SplashPhase.Done
                            },
                        )
                        // Back must not leave the app (or reach the screen behind) while the splash is up
                        BackHandler(enabled = true) { }
                    }
                }   // ThemeRevealHost
            }
        }
    }
}