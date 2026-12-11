package com.example.vaku.app.navigation

import kotlinx.serialization.Serializable

@Serializable
sealed class Screen {

    // ---- Auth ----
    @Serializable
    data object LoginScreen : Screen()

    @Serializable
    data object SearchScreen : Screen()

    @Serializable
    data object SignUpScreen : Screen()

    @Serializable
    data object ForgotPasswordScreen : Screen()

    // ---- Main (bottom bar tabs) ----
    @Serializable
    data object HomeScreen : Screen()

    @Serializable
    data object PrivacyScreen : Screen()

    @Serializable data object WelcomeScreen : Screen()

    @Serializable
    data object ProfileScreen : Screen()

    /** Backup progress, upload queue and which albums are uploaded. Opened from Collections. */
    @Serializable
    data object UploadScreen : Screen()
}