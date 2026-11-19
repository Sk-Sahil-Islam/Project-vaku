package com.example.vaku.ui.presentation.profile_screen

import com.example.vaku.ui.presentation.common.blockTouchesBehind
import androidx.compose.ui.graphics.luminance
import com.example.vaku.ui.presentation.common.GlassIconButton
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
import com.example.vaku.ui.presentation.common.ConfirmDialog
import com.example.vaku.ui.presentation.common.hazeHeaderBlur
import com.example.vaku.ui.presentation.common.rememberHeaderBlurStyle
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource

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
    viewModel: ProfileViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme
    val bottomInset = contentPadding.calculateBottomPadding()

    // The header floats over the content, so its measured height becomes the content's top padding
    var headerPx by remember { mutableIntStateOf(0) }
    val headerHeight = with(LocalDensity.current) { headerPx.toDp() }

    var showSignOutConfirm by remember { mutableStateOf(false) }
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

    if (showSignOutConfirm) {
        ConfirmDialog(
            iconRes = R.drawable.rounded_logout_24,
            title = "Sign out?",
            message = "Your photos stay on this phone. You can sign back in any time.",
            confirmLabel = "Sign out",
            destructive = true,
            onConfirm = { showSignOutConfirm = false; onSignOut() },
            onDismiss = { showSignOutConfirm = false },
        )
    }

    Box(Modifier.fillMaxSize()) {
        // Everything the glass pieces should blur is drawn INSIDE hazeSource, including the background
        Box(
            Modifier
                .fillMaxSize()
                .hazeSource(state = hazeState)
                .background(colors.background),
        ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(top = headerHeight + 8.dp, bottom = bottomInset + 24.dp)
                    .padding(horizontal = 16.dp),
            ) {
                if (isSignedIn) {
                    Identity(state)

                    Spacer(Modifier.height(28.dp))

                    SectionLabel("Account")
                    SettingsGroup {
                        SettingRow(R.drawable.rounded_person_24, "Edit profile")
                        RowDivider()
                        SettingRow(R.drawable.rounded_face_24, "Name the faces Vaku finds")
                        RowDivider()
                        SettingRow(R.drawable.rounded_lock_24, "Change password")
                    }
                } else {
                    GuestIdentity(onSignUp = onSignUp, onLogin = onLogin)
                }

                Spacer(Modifier.height(24.dp))

                SectionLabel("Preferences")
                SettingsGroup {
                    SettingRow(
                        R.drawable.rounded_dark_mode_24, "Dark mode",
                        trailing = {
                            Switch(
                                checked = darkTheme,
                                onCheckedChange = onDarkThemeChange,
                                colors = SwitchDefaults.colors(
                                    checkedTrackColor = colors.primary,
                                    checkedThumbColor = Color.White,
                                ),
                            )
                        },
                    )
                    RowDivider()
                    SettingRow(
                        R.drawable.rounded_tag_24, "Tags",
                        subtitle = "Label photos with tags you can search",
                        trailing = {
                            Switch(
                                checked = state.tagsEnabled,
                                onCheckedChange = viewModel::setTagsEnabled,
                                colors = SwitchDefaults.colors(
                                    checkedTrackColor = colors.primary,
                                    checkedThumbColor = Color.White,
                                ),
                            )
                        },
                    )
                    if (state.tagsEnabled) {
                        RowDivider()
                        SettingRow(
                            R.drawable.rounded_edit_24, "Manage tags",
                            subtitle = if (tagCounts.isEmpty()) "No tags yet. Add them from a photo's info panel"
                            else "${tagCounts.size} in use · rename or delete",
                            onClick = { showTags = true },
                        )
                        if (isSignedIn) {
                            RowDivider()
                            SettingRow(
                                R.drawable.rounded_cloud_upload_24, "Sync tags to your account",
                                subtitle = "Tags of uploaded photos are saved to your account and come back on a new phone",
                                trailing = {
                                    Switch(
                                        checked = state.tagSync,
                                        onCheckedChange = viewModel::setTagSync,
                                        colors = SwitchDefaults.colors(
                                            checkedTrackColor = colors.primary,
                                            checkedThumbColor = Color.White,
                                        ),
                                    )
                                },
                            )
                        }
                    }
                    RowDivider()
                    SettingRow(
                        R.drawable.rounded_shield_24, "Metadata removal",
                        subtitle = "Adds \"Remove metadata\" to the photo menu and the selection bar",
                        trailing = {
                            Switch(
                                checked = state.metadataRemoval,
                                onCheckedChange = viewModel::setMetadataRemoval,
                                colors = SwitchDefaults.colors(
                                    checkedTrackColor = colors.primary,
                                    checkedThumbColor = Color.White,
                                ),
                            )
                        },
                    )
                    RowDivider()
                    SettingRow(
                        R.drawable.rounded_star_24, "Star ratings",
                        subtitle = "Rate photos from 1 to 5 stars in the viewer",
                        trailing = {
                            Switch(
                                checked = state.ratingsEnabled,
                                onCheckedChange = viewModel::setRatingsEnabled,
                                colors = SwitchDefaults.colors(
                                    checkedTrackColor = colors.primary,
                                    checkedThumbColor = Color.White,
                                ),
                            )
                        },
                    )
                    if (isSignedIn) {
                        RowDivider()
                        SettingRow(
                            R.drawable.rounded_wifi_24, "Upload on Wi-Fi only",
                            subtitle = "Wait for Wi-Fi instead of using mobile data",
                            trailing = {
                                Switch(
                                    checked = state.wifiOnly,
                                    onCheckedChange = viewModel::setWifiOnly,
                                    colors = SwitchDefaults.colors(
                                        checkedTrackColor = colors.primary,
                                        checkedThumbColor = Color.White,
                                    ),
                                )
                            },
                        )
                        RowDivider()
                        SettingRow(R.drawable.rounded_notifications_24, "Notifications")
                    }
                }

                if (isSignedIn) {
                    Spacer(Modifier.height(24.dp))

                    SectionLabel("Data")
                    SettingsGroup {
                        SettingRow(
                            R.drawable.rounded_delete_24, "Delete my data from Vaku",
                            subtitle = "Remove everything sent to the server",
                        )
                    }

                    Spacer(Modifier.height(24.dp))

                    SettingsGroup {
                        SettingRow(
                            iconRes = R.drawable.rounded_logout_24,
                            title = "Sign out",
                            destructive = true,
                            showChevron = false,
                            onClick = { showSignOutConfirm = true },
                        )
                    }
                }
            }
        }

        // Sibling of the backdrop, NOT a child
        ProfileHeader(
            hazeState = hazeState,
            onBack = onBack,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .onSizeChanged { headerPx = it.height },
        )
    }
}

// ───────────────────────────── Header ─────────────────────────────

/** Same floating blurred header as Home and Collections. */
@Composable
private fun ProfileHeader(hazeState: HazeState, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val headerBlurStyle = rememberHeaderBlurStyle()

    Box(
        modifier
            .fillMaxWidth()
            .blockTouchesBehind()
            .hazeHeaderBlur(hazeState, headerBlurStyle),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(top = 6.dp, bottom = 14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GlassIconButton(R.drawable.rounded_arrow_back_ios_24, "Back", colors.background.luminance() < 0.5f, onBack)
                Spacer(Modifier.width(12.dp))
                Text("Profile", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

// ───────────────────────────── Pieces ─────────────────────────────

/**
 * Avatar + email, centered, no card.
 * Not loaded yet: avatar circle only (no flash). No email saved: person icon + "Email not available".
 */
@Composable
private fun Identity(state: ProfileUiState) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(80.dp)
                .clip(CircleShape)
                .background(colors.primary),
            contentAlignment = Alignment.Center,
        ) {
            val initial = state.initial
            if (initial != null) {
                Text(initial, style = MaterialTheme.typography.headlineLarge, color = colors.onPrimary)
            } else if (state.loaded) {
                Icon(
                    painterResource(R.drawable.rounded_person_24), null,
                    Modifier.size(40.dp), tint = colors.onPrimary,
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        when {
            !state.loaded -> Spacer(Modifier.height(24.dp)) // keeps the height stable while loading
            state.hasEmail -> Text(
                state.email.orEmpty(),
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            else -> Text(
                "Email not available",
                style = MaterialTheme.typography.titleMedium,
                color = colors.onSurfaceVariant,
            )
        }
    }
}

/**
 * Guest header: a calm invitation, not a wall. Everything else on this screen keeps working without an account.
 */
@Composable
private fun GuestIdentity(onSignUp: () -> Unit, onLogin: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(80.dp)
                .clip(CircleShape)
                .background(colors.onSurface.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(R.drawable.rounded_person_24), null,
                Modifier.size(40.dp), tint = colors.onSurface.copy(alpha = 0.7f),
            )
        }

        Spacer(Modifier.height(14.dp))
        Text("Welcome to Vaku", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text(
            "Your gallery works just as it is. Add a free account to upload your photos " +
                    "and find them by describing what's in them.",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 12.dp),
        )
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = onSignUp, shape = CircleShape) { Text("Create account") }
            OutlinedButton(onClick = onLogin, shape = CircleShape) { Text("Log in") }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 8.dp, bottom = 8.dp),
    )
}

@Composable
private fun SettingsGroup(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(content = content)
    }
}

@Composable
private fun RowDivider() {
    HorizontalDivider(
        Modifier.padding(start = 66.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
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
                .size(38.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(accent.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(iconRes), null, Modifier.size(20.dp), tint = accent)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (destructive) colors.error else colors.onSurface,
            )
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
        when {
            trailing != null -> trailing()
            showChevron -> Icon(
                painterResource(R.drawable.outline_chevron_right_24), null,
                tint = colors.onSurfaceVariant,
            )
        }
    }
}