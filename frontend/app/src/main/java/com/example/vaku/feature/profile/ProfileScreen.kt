package com.example.vaku.feature.profile

import com.example.vaku.ui.components.InitialLetter
import com.example.vaku.ui.theme.LetterAvatarGradient
import androidx.compose.runtime.LaunchedEffect
import com.example.vaku.ui.components.VakuTextField
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.ImeAction
import com.example.vaku.ui.theme.VakuShape
import com.example.vaku.ui.theme.isDark
import com.example.vaku.ui.components.GroupedCard
import com.example.vaku.ui.components.GroupedDivider
import com.example.vaku.ui.components.GuestActions
import com.example.vaku.ui.components.HazeBackdrop
import com.example.vaku.ui.components.HeaderContainer
import com.example.vaku.ui.components.VakuSwitch
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.animateColorAsState
import com.example.vaku.ui.components.blockTouchesBehind
import androidx.compose.ui.graphics.luminance
import com.example.vaku.ui.components.GlassIconButton
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.border
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import com.example.vaku.core.common.LegalConfig
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.vaku.R
import com.example.vaku.ui.components.BackHeader
import com.example.vaku.ui.components.avatarFor
import androidx.compose.foundation.Image
import com.example.vaku.ui.components.ConfirmDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.ui.window.DialogProperties
import com.example.vaku.ui.components.AppDialog
import com.example.vaku.ui.components.VakuThemeToggle
import com.example.vaku.ui.components.hazeHeaderBlur
import com.example.vaku.ui.components.rememberHeaderBlurStyle
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import com.example.vaku.ui.components.ChangeAnimatedIcon

// ───────────────────────────── Screen ─────────────────────────────

@Composable
fun ProfileScreen(
    hazeState: HazeState, // shared with MainActivity so the bottom bar blurs the same content
    contentPadding: PaddingValues,
    darkTheme: Boolean, // the in-app switch, not the system theme
    onDarkThemeChange: (Boolean) -> Unit,
    isSignedIn: Boolean, // guests only see what works without an account
    onBack: () -> Unit,
    onLogin: () -> Unit,
    onSignUp: () -> Unit,
    onSignOut: () -> Unit,
    onChangePassword: () -> Unit,
    onEditProfile: () -> Unit,
    onMessage: (String) -> Unit, // the app's snackbar
    viewModel: ProfileViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme
    val uriHandler = LocalUriHandler.current
    val bottomInset = contentPadding.calculateBottomPadding()

    // The header floats over the content, so its measured height becomes the content's top padding
    var headerPx by remember { mutableIntStateOf(0) }
    val headerHeight = with(LocalDensity.current) { headerPx.toDp() }

    var showTags by remember { mutableStateOf(false) }
    val tagCounts by viewModel.tags.collectAsStateWithLifecycle()

    if (showTags) {
        ManageTagsDialog(
            tags = tagCounts,
            onRename = viewModel::renameTag,
            onDelete = viewModel::deleteTag,
            onDismiss = { showTags = false },
        )
    }

    var confirmDelete by remember { mutableStateOf(false) }
    val deleteState by viewModel.deleteData.collectAsStateWithLifecycle()

    if (confirmDelete) {
        ConfirmDialog(
            iconRes = R.drawable.rounded_delete_24,
            title = "Delete your data?",
            message = "Everything Vaku saved for search, including synced tags, will be permanently deleted. " +
                    "Uploads in progress will be cancelled.",
            note = "This data can't be recovered. Photos and tags on this phone stay, and so does your account.",
            confirmLabel = "Delete",
            destructive = true,
            onConfirm = {
                confirmDelete = false
                viewModel.deleteMyData()
            },
            onDismiss = { confirmDelete = false },
        )
    }
    DeleteDataDialogs(deleteState, onRetry = viewModel::deleteMyData, onDismiss = viewModel::dismissDeleteResult)

    var confirmDeleteAccount by remember { mutableStateOf(false) }
    val accountState by viewModel.deleteAccount.collectAsStateWithLifecycle()

    if (confirmDeleteAccount) {
        // Forgotten as soon as the dialog closes
        var password by remember { mutableStateOf("") }
        val submit = {
            if (password.isNotEmpty()) {
                confirmDeleteAccount = false
                viewModel.deleteAccount(password)
            }
        }
        ConfirmDialog(
            iconRes = R.drawable.rounded_delete_24,
            title = "Delete your account?",
            message = "Your account and everything Vaku saved for it, including synced tags, will be permanently " +
                    "deleted. You will be signed out on all devices.",
            note = "Your account and data can't be recovered. Photos on this phone stay.",
            confirmLabel = "Delete account",
            destructive = true,
            extra = {
                VakuTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = "Password",
                    icon = painterResource(R.drawable.rounded_lock_24),
                    isPassword = true,
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done,
                    onDone = submit,
                )
            },
            confirmEnabled = password.isNotEmpty(),
            onConfirm = submit,
            onDismiss = { confirmDeleteAccount = false },
        )
    }
    LaunchedEffect(accountState) {
        if (accountState == DeleteDataState.Deleted) {
            onMessage("Account deleted")
            viewModel.dismissAccountResult()
            onSignOut()
        }
    }
    DeleteDataDialogs(
        // A deleted account needs no dialog: the effect above signs out
        state = if (accountState == DeleteDataState.Deleted) DeleteDataState.Idle else accountState,
        // Back to the password prompt
        onRetry = {
            viewModel.dismissAccountResult()
            confirmDeleteAccount = true
        },
        onDismiss = viewModel::dismissAccountResult,
        deletingText = "Deleting your account…",
    )

    Box(Modifier.fillMaxSize()) {
        HazeBackdrop(hazeState) {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(top = headerHeight + 8.dp, bottom = bottomInset + 24.dp)
                    .padding(horizontal = 16.dp),
            ) {
                if (isSignedIn) {
                    ProfileHero(state, tagCount = if (state.tagsEnabled) tagCounts.size else null)

                    Spacer(Modifier.height(28.dp))

                    SectionLabel("Account")
                    GroupedCard {
                        SettingRow(R.drawable.rounded_person_24, "Edit profile", onClick = onEditProfile)
                        GroupedDivider(68.dp, 16.dp)
                        SettingRow(R.drawable.rounded_lock_24, "Change password", onClick = onChangePassword)
                    }
                } else {
                    GuestHero(onSignUp = onSignUp, onLogin = onLogin)
                }

                Spacer(Modifier.height(24.dp))

                SectionLabel("Preferences")
                GroupedCard {
                    SettingRow(
                        R.drawable.rounded_dark_mode_24, "Dark mode",
                        animatedIconRes = R.drawable.avd_dark_mode, animateOn = darkTheme,
                        trailing = { VakuThemeToggle(dark = darkTheme, onToggle = onDarkThemeChange) },
                    )
                    GroupedDivider(68.dp, 16.dp)
                    SettingRow(
                        R.drawable.rounded_tag_24, "Tags",
                        subtitle = "Label photos with tags you can search",
                        trailing = { VakuSwitch(state.tagsEnabled, viewModel::setTagsEnabled) },
                    )
                    if (state.tagsEnabled) {
                        GroupedDivider(68.dp, 16.dp)
                        SettingRow(
                            R.drawable.rounded_edit_24, "Manage tags",
                            subtitle = if (tagCounts.isEmpty()) "No tags yet. Add them from a photo's info panel"
                            else "${tagCounts.size} in use · rename or delete",
                            onClick = { showTags = true },
                        )
                        if (isSignedIn) {
                            GroupedDivider(68.dp, 16.dp)
                            SettingRow(
                                R.drawable.rounded_tag_24, "Sync tags to your account",
                                subtitle = "Tags of Vaku Search photos are saved to your account and come back on a new phone",
                                trailing = { VakuSwitch(state.tagSync, viewModel::setTagSync) },
                            )
                        }
                    }
                    GroupedDivider(68.dp, 16.dp)
                    SettingRow(
                        R.drawable.rounded_shield_24, "Metadata removal",
                        subtitle = "Adds \"Remove metadata\" to the photo menu and the selection bar",
                        trailing = { VakuSwitch(state.metadataRemoval, viewModel::setMetadataRemoval) },
                    )
                    GroupedDivider(68.dp, 16.dp)
                    SettingRow(
                        R.drawable.rounded_star_24, "Star ratings",
                        subtitle = "Rate photos from 1 to 5 stars in the viewer",
                        trailing = { VakuSwitch(state.ratingsEnabled, viewModel::setRatingsEnabled) },
                    )
                    if (isSignedIn) {
                        GroupedDivider(68.dp, 16.dp)
                        SettingRow(
                            R.drawable.rounded_wifi_24, "Use Wi-Fi only for Vaku Search",
                            animatedIconRes = R.drawable.avd_wifi, animateOn = state.wifiOnly,
                            subtitle = "Wait for Wi-Fi instead of using mobile data",
                            trailing = { VakuSwitch(state.wifiOnly, viewModel::setWifiOnly) },
                        )
                        GroupedDivider(68.dp, 16.dp)
                        SettingRow(R.drawable.rounded_notifications_24, "Notifications")
                    }
                }

                Spacer(Modifier.height(24.dp))

                SectionLabel("Legal")
                GroupedCard {
                    SettingRow(
                        R.drawable.rounded_info_24, "Terms of Service",
                        subtitle = "The rules for using Vaku",
                        onClick = { uriHandler.openUri(LegalConfig.TERMS_URL) },
                    )
                    GroupedDivider(68.dp, 16.dp)
                    SettingRow(
                        R.drawable.rounded_shield_24, "Privacy Policy",
                        subtitle = "We don’t save your photos. See how Vaku handles your data",
                        onClick = { uriHandler.openUri(LegalConfig.PRIVACY_URL) },
                    )
                }

                if (isSignedIn) {
                    Spacer(Modifier.height(24.dp))

                    SectionLabel("Data")
                    GroupedCard {
                        SettingRow(
                            R.drawable.rounded_delete_24, "Delete my data from Vaku",
                            subtitle = "Remove everything Vaku saved for search",
                            destructive = true,
                            onClick = { confirmDelete = true },
                        )
                        GroupedDivider(68.dp, 16.dp)
                        SettingRow(
                            R.drawable.rounded_person_24, "Delete account",
                            subtitle = "Permanently delete your profile and sign out",
                            destructive = true,
                            onClick = { confirmDeleteAccount = true },
                        )
                    }

                    Spacer(Modifier.height(24.dp))

                    SignOutButton(onSignOut = onSignOut)
                }

                VersionFooter()
            }
        }

        // Sibling of the backdrop, NOT a child
        BackHeader(
            title = "Profile",
            hazeState = hazeState,
            onBack = onBack,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .onSizeChanged { headerPx = it.height },
        )
    }
}

// ───────────────────────────── Delete my data ─────────────────────────────

/** What happens after the delete is confirmed: a wait that can't be dismissed, then the outcome. */
@Composable
private fun DeleteDataDialogs(
    state: DeleteDataState,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    deletingText: String = "Deleting your data…",
) {
    when (state) {
        DeleteDataState.Idle -> Unit
        DeleteDataState.Deleting -> AppDialog(
            onDismiss = {},
            properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        ) {
            CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
            Spacer(Modifier.height(16.dp))
            Text(deletingText, Modifier.align(Alignment.CenterHorizontally))
        }
        DeleteDataState.Deleted -> ConfirmDialog(
            iconRes = R.drawable.rounded_delete_24,
            title = "Data deleted",
            message = "Everything Vaku saved for search has been removed.",
            confirmLabel = "Done",
            cancelLabel = "Close",
            onConfirm = onDismiss,
            onDismiss = onDismiss,
        )
        is DeleteDataState.Failed -> ConfirmDialog(
            iconRes = R.drawable.rounded_delete_24,
            title = "Couldn't delete",
            message = state.message,
            confirmLabel = "Try again",
            destructive = true,
            onConfirm = onRetry,
            onDismiss = onDismiss,
        )
    }
}

// ───────────────────────────── Pieces ─────────────────────────────

/** Soft gradient card with two faint glows behind the content, shared by the signed-in and guest headers. */
@Composable
private fun HeroCard(content: @Composable ColumnScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = VakuShape.Dialog
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.verticalGradient(listOf(colors.primary.copy(alpha = 0.20f), colors.surface)))
            .drawBehind {
                drawCircle(
                    Brush.radialGradient(
                        listOf(colors.primary.copy(alpha = 0.22f), Color.Transparent),
                        center = Offset(size.width * 0.92f, 0f),
                        radius = size.width * 0.55f,
                    ),
                    radius = size.width * 0.55f,
                    center = Offset(size.width * 0.92f, 0f),
                )
                drawCircle(
                    Brush.radialGradient(
                        listOf(colors.tertiary.copy(alpha = 0.14f), Color.Transparent),
                        center = Offset(0f, size.height),
                        radius = size.width * 0.45f,
                    ),
                    radius = size.width * 0.45f,
                    center = Offset(0f, size.height),
                )
            }
            .border(1.dp, colors.outlineVariant.copy(alpha = 0.45f), shape)
            .padding(horizontal = 20.dp, vertical = 26.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        content = content,
    )
}

/**
 * Avatar, name, email and a couple of chips.
 * Not loaded yet: avatar circle only (no flash). No email saved: person icon + "Email not available".
 */
@Composable
private fun ProfileHero(state: ProfileUiState, tagCount: Int?) {
    val colors = MaterialTheme.colorScheme
    HeroCard {
        // Gradient ring around a gradient disc
        Box(
            Modifier
                .size(100.dp)
                .border(
                    3.dp,
                    Brush.sweepGradient(listOf(colors.primary, colors.tertiary, colors.primary)),
                    CircleShape,
                )
                .padding(6.dp)
                .clip(CircleShape)
                .background(LetterAvatarGradient),
            contentAlignment = Alignment.Center,
        ) {
            val initial = state.initial
            val avatar = avatarFor(state.avatarId)
            if (avatar != null) {
                Image(painterResource(avatar.res), "Your avatar", Modifier.fillMaxSize())
            } else if (initial != null) {
                InitialLetter(initial)
            } else if (state.loaded) {
                Icon(
                    painterResource(R.drawable.rounded_person_24), null,
                    Modifier.size(44.dp), tint = colors.background,
                )
            }
        }

        Spacer(Modifier.height(16.dp))

        when {
            !state.loaded -> Spacer(Modifier.height(48.dp)) // keeps the height stable while loading
            state.hasEmail -> {
                val email = state.email.orEmpty().trim()
                Text(
                    state.name ?: email.substringBefore('@'),
                    style = MaterialTheme.typography.headlineSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    email,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            else -> Text(
                "Email not available",
                style = MaterialTheme.typography.titleMedium,
                color = colors.onSurfaceVariant,
            )
        }

        if (state.loaded) {
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                InfoChip(R.drawable.rounded_check_24, "Signed in", colors.tertiary)
                if (tagCount != null) {
                    InfoChip(
                        R.drawable.rounded_tag_24,
                        if (tagCount == 1) "1 tag" else "$tagCount tags",
                        colors.primary,
                    )
                }
            }
        }
    }
}

@Composable
private fun InfoChip(iconRes: Int, label: String, accent: Color) {
    Row(
        Modifier
            .clip(CircleShape)
            .background(accent.copy(alpha = 0.14f))
            .padding(start = 8.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(iconRes), null, Modifier.size(16.dp), tint = accent)
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

/**
 * Guest header: a calm invitation, not a wall. Everything else on this screen keeps working without an account.
 */
@Composable
private fun GuestHero(onSignUp: () -> Unit, onLogin: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    HeroCard {
        Box(
            Modifier
                .size(88.dp)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(colors.primary.copy(alpha = 0.30f), colors.tertiary.copy(alpha = 0.20f)))),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(R.drawable.rounded_person_24), null,
                Modifier.size(44.dp), tint = colors.primary,
            )
        }

        Spacer(Modifier.height(16.dp))
        Text("Welcome to Vaku", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(6.dp))
        Text(
            "Your gallery works just as it is. Add a free account to find photos by describing them " +
                    "and find them by describing what's in them.",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        Spacer(Modifier.height(20.dp))
        // Stacked and full width: side by side, "Create account" didn't fit in half the card, so the
        // single-line text was clipped and looked pushed to the left.
        Button(
            onClick = onSignUp,
            shape = CircleShape,
            modifier = Modifier.fillMaxWidth().height(50.dp),
        ) { Text(GuestActions.SignUp, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center) }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(
            onClick = onLogin,
            shape = CircleShape,
            modifier = Modifier.fillMaxWidth().height(50.dp),
        ) { Text(GuestActions.LogIn, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center) }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        letterSpacing = 0.8.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 10.dp, bottom = 8.dp),
    )
}

@Composable
private fun SettingRow(
    iconRes: Int,
    title: String,
    subtitle: String? = null,
    destructive: Boolean = false,
    showChevron: Boolean = true,
    onClick: () -> Unit = {},
    trailing: @Composable (() -> Unit)? = null,
    /** Optional animated vector that plays whenever [animateOn] changes (e.g. the switch value). */
    animatedIconRes: Int? = null,
    animateOn: Any? = null,
) {
    val colors = MaterialTheme.colorScheme
    val accent = if (destructive) colors.error else colors.primary

    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(40.dp)
                .clip(VakuShape.Small)
                .background(Brush.linearGradient(listOf(accent.copy(alpha = 0.22f), accent.copy(alpha = 0.08f)))),
            contentAlignment = Alignment.Center,
        ) {
            if (animatedIconRes != null) {
                ChangeAnimatedIcon(animatedIconRes, animateOn, null, Modifier.size(21.dp), tint = accent)
            } else {
                Icon(painterResource(iconRes), null, Modifier.size(21.dp), tint = accent)
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = if (destructive) colors.error else colors.onSurface,
            )
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
        when {
            trailing != null -> {
                Spacer(Modifier.width(8.dp))
                trailing()
            }
            showChevron -> Icon(
                painterResource(R.drawable.outline_chevron_right_24), null,
                Modifier.size(20.dp),
                tint = colors.onSurfaceVariant.copy(alpha = 0.7f),
            )
        }
    }
}

private const val SIGN_OUT_HOLD_MS = 1200

/**
 * Standalone red pill-card, kept apart from the settings groups. Press and hold to sign out: red fills the pill
 * left to right, and letting go early (or sliding off) drains it back. Screen readers get a plain activate action.
 */
@Composable
private fun SignOutButton(onSignOut: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = VakuShape.Card
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val progress = remember { Animatable(0f) }
    var done by remember { mutableStateOf(false) }
    val currentOnSignOut by rememberUpdatedState(onSignOut)
    val label by remember {
        derivedStateOf {
            when {
                done -> "Signing out…"
                progress.value > 0.02f -> "Keep holding…"
                else -> "Hold to sign out"
            }
        }
    }

    Box(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.error.copy(alpha = 0.10f))
            .border(1.dp, colors.error.copy(alpha = 0.28f), shape)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                onClick(label = "Sign out") { currentOnSignOut(); true }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        if (done) return@detectTapGestures
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        val hold = scope.launch {
                            progress.animateTo(1f, tween(SIGN_OUT_HOLD_MS, easing = LinearEasing))
                            done = true
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            currentOnSignOut()
                            // Only matters if sign out leaves this screen in place: let the button be used again
                            delay(800)
                            done = false
                            progress.snapTo(0f)
                        }
                        tryAwaitRelease()
                        if (!done) {
                            hold.cancel()
                            scope.launch { progress.animateTo(0f, tween(250)) }
                        }
                    },
                )
            },
    ) {
        // The sweep
        Box(
            Modifier
                .matchParentSize()
                .drawBehind {
                    drawRect(
                        color = colors.error.copy(alpha = 0.30f),
                        size = Size(size.width * progress.value, size.height),
                    )
                },
        )
        Row(
            Modifier.fillMaxWidth().padding(vertical = 15.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(R.drawable.rounded_logout_24), null, Modifier.size(20.dp), tint = colors.error)
            Spacer(Modifier.width(10.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, color = colors.error)
        }
    }
}

@Composable
private fun VersionFooter() {
    val context = LocalContext.current
    val version = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull()
    }
    Text(
        if (version.isNullOrBlank()) "Vaku" else "Vaku · v$version",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 28.dp),
    )
}