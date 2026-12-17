package com.example.vaku.app.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination.Companion.hasRoute

/**
 * How screens move in and out of each other.
 *
 *  - Auth screens (Welcome, Sign in, Sign up, Forgot password): a slide-and-fade along the X axis.
 *    The direction follows the order of the flow, so Sign in <-> Sign up slide like tabs.
 *  - Bottom-bar tabs (Home, Collections, Upload): fade-through, nudged in the direction of the tab.
 *  - Screens that open on top of another (Search, Profile, and auth opened from the app): a full slide
 *    from the right while the screen underneath drifts back. Back plays it in reverse, and with
 *    Android's back-swipe preview it follows your finger.
 *  - Signing in: no transition at all. A circle from the Sign in button reveals Home (see ThemeRevealHost).
 */

private enum class Kind { Home, Collections, Upload, Search, Profile, Welcome, Login, SignUp, Forgot, Other }

private fun NavBackStackEntry.kind(): Kind = with(destination) {
    when {
        hasRoute(Screen.HomeScreen::class) -> Kind.Home
        hasRoute(Screen.PrivacyScreen::class) -> Kind.Collections
        hasRoute(Screen.UploadScreen::class) -> Kind.Upload
        hasRoute(Screen.SearchScreen::class) -> Kind.Search
        hasRoute(Screen.ProfileScreen::class) -> Kind.Profile
        hasRoute(Screen.VakuSearchScreen::class) -> Kind.Profile // opens on top of a tab, like Profile
        hasRoute(Screen.WelcomeScreen::class) -> Kind.Welcome
        hasRoute(Screen.LoginScreen::class) -> Kind.Login
        hasRoute(Screen.SignUpScreen::class) -> Kind.SignUp
        hasRoute(Screen.ForgotPasswordScreen::class) -> Kind.Forgot
        else -> Kind.Other
    }
}

private val Kind.isTab get() = this == Kind.Home || this == Kind.Collections || this == Kind.Upload
private val Kind.isMain get() = isTab || this == Kind.Search || this == Kind.Profile
private val Kind.isAuth get() = this == Kind.Welcome || this == Kind.Login || this == Kind.SignUp || this == Kind.Forgot

/** Left to right across the bottom bar */
private val Kind.tabIndex get() = when (this) {
    Kind.Home -> 0
    Kind.Collections -> 1
    Kind.Upload -> 2
    else -> 0
}

/** Where an auth screen sits in the flow: later screens come in from the right */
private val Kind.authOrder get() = when (this) {
    Kind.Welcome -> 0
    Kind.Login -> 1
    Kind.SignUp -> 2
    Kind.Forgot -> 3
    else -> 0
}

private val PushEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
private const val PUSH_MS = 380

private fun axisX(forward: Boolean): Pair<EnterTransition, ExitTransition> {
    val dir = if (forward) 1 else -1
    return (slideInHorizontally(tween(340, easing = FastOutSlowInEasing)) { dir * it / 10 } +
            fadeIn(tween(260, delayMillis = 70, easing = LinearOutSlowInEasing))) to
            (slideOutHorizontally(tween(260, easing = FastOutSlowInEasing)) { -dir * it / 10 } +
                    fadeOut(tween(140, easing = FastOutLinearInEasing)))
}

/** [forward] = opening a screen on top; false = the top screen leaving (back). */
private fun push(forward: Boolean): Pair<EnterTransition, ExitTransition> =
    if (forward) {
        slideInHorizontally(tween(PUSH_MS, easing = PushEasing)) { it } to
                (slideOutHorizontally(tween(PUSH_MS, easing = PushEasing)) { -it / 4 } +
                        fadeOut(tween(PUSH_MS, easing = PushEasing), targetAlpha = 0.6f))
    } else {
        (slideInHorizontally(tween(PUSH_MS, easing = PushEasing)) { -it / 4 } +
                fadeIn(tween(PUSH_MS, easing = PushEasing), initialAlpha = 0.6f)) to
                slideOutHorizontally(tween(PUSH_MS, easing = PushEasing)) { it }
    }

private fun tabThrough(dir: Int): Pair<EnterTransition, ExitTransition> =
    (fadeIn(tween(210, delayMillis = 90, easing = LinearOutSlowInEasing)) +
            scaleIn(tween(300, delayMillis = 90, easing = FastOutSlowInEasing), initialScale = 0.94f) +
            slideInHorizontally(tween(300, delayMillis = 90, easing = FastOutSlowInEasing)) { dir * it / 14 }) to
            (fadeOut(tween(90, easing = FastOutLinearInEasing)) +
                    slideOutHorizontally(tween(180, easing = FastOutLinearInEasing)) { -dir * it / 18 })

private fun fadeThrough(): Pair<EnterTransition, ExitTransition> =
    (fadeIn(tween(220, delayMillis = 90, easing = LinearOutSlowInEasing)) +
            scaleIn(tween(300, delayMillis = 90, easing = FastOutSlowInEasing), initialScale = 0.96f)) to
            fadeOut(tween(90, easing = FastOutLinearInEasing))

/**
 * [from] is the screen that was showing and [to] the one that takes over. For a back navigation
 * [from] is the screen being popped and [to] the one underneath it.
 */
private fun plan(from: Kind, to: Kind, back: Boolean): Pair<EnterTransition, ExitTransition> = when {
    // Welcome / Sign in / Sign up / Forgot password among themselves
    from.isAuth && to.isAuth -> axisX(forward = to.authOrder > from.authOrder)

    // Signed in: the circle reveal does the work, so nothing else moves
    (from == Kind.Login || from == Kind.SignUp) && to.isTab -> EnterTransition.None to ExitTransition.None

    // Home <-> Search: nothing here moves or fades. Search animates itself (the Home pill grows into the search field, see
    // SearchScreen) and that animation keeps both screens alive for as long as it runs. Fading Home out as well would mean
    // re-drawing the whole photo grid through an alpha layer on every frame, which made the animation stutter.
    (from == Kind.Home && to == Kind.Search) || (from == Kind.Search && to == Kind.Home) ->
        EnterTransition.None to ExitTransition.None

    // Search / Profile open on top of the screen they came from, and Sign in / Sign up open on top of the app
    from == Kind.Search || to == Kind.Search || from == Kind.Profile || to == Kind.Profile ||
            (from.isMain && to.isAuth && to != Kind.Welcome) ||
            (to.isMain && from.isAuth && from != Kind.Welcome) -> push(forward = !back)

    from.isTab && to.isTab -> tabThrough(dir = if (to.tabIndex >= from.tabIndex) 1 else -1)

    else -> fadeThrough()
}

internal fun AnimatedContentTransitionScope<NavBackStackEntry>.vakuEnter(): EnterTransition =
    plan(initialState.kind(), targetState.kind(), back = false).first

internal fun AnimatedContentTransitionScope<NavBackStackEntry>.vakuExit(): ExitTransition =
    plan(initialState.kind(), targetState.kind(), back = false).second

internal fun AnimatedContentTransitionScope<NavBackStackEntry>.vakuPopEnter(): EnterTransition =
    plan(initialState.kind(), targetState.kind(), back = true).first

internal fun AnimatedContentTransitionScope<NavBackStackEntry>.vakuPopExit(): ExitTransition =
    plan(initialState.kind(), targetState.kind(), back = true).second