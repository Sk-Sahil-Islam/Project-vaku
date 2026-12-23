package com.example.vaku.app.navigation

import kotlinx.serialization.Serializable

@Serializable
sealed class Screen {

    // ---- First launch gates (terms, then photo access) ----
    @Serializable
    data object ConsentScreen : Screen()

    @Serializable
    data object PhotoAccessScreen : Screen()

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

    /** Name and avatar. Opened from Profile, signed-in users only. */
    @Serializable
    data object EditProfileScreen : Screen()

    /** Opened from Profile, signed-in users only. */
    @Serializable
    data object ChangePasswordScreen : Screen()

    /** Vaku search (server, "describe the photo"). Opened from the Vaku tab. */
    @Serializable
    data object VakuSearchScreen : Screen()

    /** Backup progress, upload queue and which albums are uploaded. Opened from Collections. */
    @Serializable
    data object UploadScreen : Screen()
}