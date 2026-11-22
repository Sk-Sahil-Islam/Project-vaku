package com.example.vaku

import androidx.compose.ui.draw.alpha
import androidx.activity.compose.BackHandler
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.example.vaku.data.startup.AppStartup
import com.example.vaku.ui.splash.SplashPhase
import com.example.vaku.ui.splash.VakuSplash
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.DisposableEffect
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.widthIn
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.AnimatedVisibility
import android.app.Activity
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
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import com.example.vaku.ui.presentation.common.glass
import com.example.vaku.ui.presentation.common.hazeGlass
import com.example.vaku.ui.presentation.home_screen.HomeScreen
import com.example.vaku.ui.presentation.collections_screen.CollectionsScreen
import com.example.vaku.ui.presentation.collections_screen.UploadScreen
import com.example.vaku.ui.presentation.profile_screen.ProfileScreen
import com.example.vaku.ui.presentation.search_screen.SearchScreen
import com.example.vaku.ui.theme.VakuTheme
import dagger.Lazy
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import androidx.compose.runtime.withFrameNanos
import com.example.vaku.data.startup.StartupState
import dev.chrisbanes.haze.HazeState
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
                LaunchedEffect(Unit) {
                    if (splashShownInThisProcess) return@LaunchedEffect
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
                val splashReady = savedDark != null && session != null && startupState.finished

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

                // Guests can use every screen. Only the sign-in / create-account buttons lead to the auth screens.
                val goToLogin: () -> Unit = {
                    navController.navigate(Screen.LoginScreen) { launchSingleTop = true }
                }
                val goToSignUp: () -> Unit = {
                    navController.navigate(Screen.SignUpScreen) { launchSingleTop = true }
                }

                val backStackEntry by navController.currentBackStackEntryAsState()
                val destination = backStackEntry?.destination

                // Bottom bar only on the three main screens
                val tabs = listOf(
                    Triple(Screen.HomeScreen, "Home", painterResource(R.drawable.rounded_home_24)),
                    Triple(Screen.PrivacyScreen, "Collections", painterResource(R.drawable.rounded_photo_library_24)),
                    Triple(Screen.UploadScreen, "Upload", painterResource(R.drawable.rounded_cloud_upload_24)),
                )
                val showBottomBar = tabs.any { (screen, _, _) ->
                    destination?.hierarchy?.any { it.hasRoute(screen::class) } == true
                }

                val snackbarHostState = remember { SnackbarHostState() }

                LaunchedEffect(Unit) {
                    mainViewModel.sessionExpired.filter { it }.collect {
                        mainViewModel.consumeSessionExpired()
                        snackbarHostState.showSnackbar("Your session expired. Please sign in again.")
                    }
                }

                Box(Modifier.fillMaxSize()) {
                    if (appVisible) Scaffold(
                        modifier = Modifier.fillMaxSize(),
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        bottomBar = {
                            // Slides away while photos are selected: the selection bar takes its place
                            androidx.compose.animation.AnimatedVisibility(
                                visible = showBottomBar && !com.example.vaku.ui.presentation.common.BottomBarVisibility.hidden,
                                enter = androidx.compose.animation.slideInVertically { it } + fadeIn(),
                                exit = androidx.compose.animation.slideOutVertically { it } + fadeOut(),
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
                                    contentPadding = innerPadding,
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
                }   // Box
            }
        }
    }
}

/**
 * Floating frosted-glass pill. The selected tab shows its icon with the label to the right; the others show only
 * their icon.
 *
 * One glass lens sits behind the tabs and glides to the selected tab. Every tab has a progress value (0 = icon
 * only, 1 = icon + label) animated with the same spring. The tab widths, the label reveal and the lens position
 * and size are all calculated from those same values, so they always move together and can never drift apart.
 */
@Composable
private fun VakuBottomBar(
    hazeState: HazeState,
    items: List<Triple<Screen, String, Painter>>,
    isSelected: (Screen) -> Boolean,
    onClick: (Screen) -> Unit,
    isDark: Boolean,
) {
    val tabHeight = 48.dp
    val tabPadding = 16.dp     // left and right of the icon
    val iconSize = 24.dp
    val labelGap = 8.dp        // between the icon and the label
    val tabSpacing = 4.dp

    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)

    // The label's real width, so a tab can grow to exactly fit it (no wrapping, no jumping at the end)
    val labelWidths: List<Dp> = items.map { (_, label, _) ->
        remember(label, labelStyle, density) {
            with(density) {
                textMeasurer.measure(label, labelStyle, maxLines = 1, softWrap = false).size.width.toDp()
            }
        }
    }

    // 0f..1f per tab. A calm spring with no bounce: it can't overshoot and squash the label.
    val progress: List<Float> = items.map { (screen, _, _) ->
        animateFloatAsState(
            targetValue = if (isSelected(screen)) 1f else 0f,
            animationSpec = spring(dampingRatio = 1f, stiffness = 260f),
            label = "tabProgress",
        ).value.coerceIn(0f, 1f)
    }

    // Tab geometry for the current progress values
    val widths = items.indices.map { i ->
        tabPadding * 2 + iconSize + (labelGap + labelWidths[i]) * progress[i]
    }
    val lefts = items.indices.map { i ->
        var x = 0.dp
        for (j in 0 until i) x += widths[j] + tabSpacing
        x
    }
    // The lens is the average of the tab rectangles, weighted by progress: while one tab grows and the next
    // shrinks, it slides and resizes from one to the other in a single smooth motion.
    val total = progress.sum().coerceAtLeast(0.001f)
    var lensLeft = 0.dp
    var lensWidth = 0.dp
    items.indices.forEach { i ->
        val weight = progress[i] / total
        lensLeft += lefts[i] * weight
        lensWidth += widths[i] * weight
    }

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
            .padding(horizontal = 24.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .hazeGlass(hazeState, CircleShape, isDark, blurRadius = 16.dp)
                .padding(6.dp),
        ) {
            // The one glass lens behind all tabs
            Box(
                Modifier
                    .offset(x = lensLeft)
                    .width(lensWidth)
                    .height(tabHeight)
                    .clip(CircleShape)
                    .glass(CircleShape, isDark, elevation = 10.dp, fill = lensFill, rim = rim)
                    .border(0.8.dp, Color.White.copy(alpha = if (isDark) 0.35f else 0.9f), CircleShape),
            )

            Row(horizontalArrangement = Arrangement.spacedBy(tabSpacing)) {
                items.forEachIndexed { i, (screen, label, icon) ->
                    val p = progress[i]
                    val fg by animateColorAsState(
                        targetValue = if (isSelected(screen)) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
                        animationSpec = tween(380, easing = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1f)),
                        label = "tabColor",
                    )
                    val interaction = remember { MutableInteractionSource() }
                    val pressed by interaction.collectIsPressedAsState()
                    val pressScale by animateFloatAsState(
                        targetValue = if (pressed) 0.96f else 1f,
                        animationSpec = spring(dampingRatio = 1f, stiffness = 700f),
                        label = "tabPress",
                    )

                    Box(
                        Modifier
                            .width(widths[i])
                            .height(tabHeight)
                            .graphicsLayer { scaleX = pressScale; scaleY = pressScale }
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = interaction,
                                indication = null,
                            ) { onClick(screen) },
                    ) {
                        Row(
                            Modifier
                                .fillMaxHeight()
                                .padding(start = tabPadding),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                icon, contentDescription = label, tint = fg,
                                modifier = Modifier
                                    .size(iconSize)
                                    .graphicsLayer {
                                        val s = 1f + 0.06f * p
                                        scaleX = s
                                        scaleY = s
                                    },
                            )
                            // The label is revealed by the tab's width; it fades in only once there is room for it
                            Box(
                                Modifier
                                    .width((labelGap + labelWidths[i]) * p)
                                    .clipToBounds(),
                            ) {
                                Text(
                                    label,
                                    color = fg,
                                    style = labelStyle,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier
                                        .wrapContentWidth(Alignment.Start, unbounded = true)
                                        .padding(start = labelGap)
                                        .graphicsLayer { translationX = -6.dp.toPx() * (1f - p) }
                                        .alpha(((p - 0.35f) / 0.65f).coerceIn(0f, 1f)),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}