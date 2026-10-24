package com.example.vaku.ui.presentation.profile_screen

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.vaku.R
import com.example.vaku.ui.presentation.common.ConfirmDialog
import com.example.vaku.ui.theme.AccentGradient
import com.example.vaku.ui.theme.Mint
import com.example.vaku.ui.theme.NavyGradient
import com.example.vaku.ui.theme.Sky
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// ───────────────────────────── Screen ─────────────────────────────

@Composable
fun ProfileScreen(
    hazeState: HazeState, // shared with MainActivity so the bottom bar blurs the same content
    contentPadding: PaddingValues,
    darkTheme: Boolean, // the in-app switch, not the system theme
    onDarkThemeChange: (Boolean) -> Unit,
    onSignOut: () -> Unit,
    viewModel: ProfileViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val bottomInset = contentPadding.calculateBottomPadding()

    // The header floats over the content, so its measured height becomes the content's top padding
    var headerPx by remember { mutableIntStateOf(0) }
    val headerHeight = with(LocalDensity.current) { headerPx.toDp() }

    var showSignOutConfirm by remember { mutableStateOf(false) }

    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }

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
        ProfileBackdrop(hazeState, darkTheme) {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(top = headerHeight + 4.dp, bottom = bottomInset + 24.dp)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Reveal(shown, 0) {
                    HeroCard(state)
                }

                Reveal(shown, 120) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SectionHeader("Account")
                        ProfileCard {
                            Column(Modifier.padding(vertical = 6.dp)) {
                                SettingRow(painterResource(R.drawable.rounded_person_24), "Edit profile")
                                RowDivider()
                                SettingRow(painterResource(R.drawable.rounded_face_24), "Name the faces Vaku finds")
                                RowDivider()
                                SettingRow(painterResource(R.drawable.rounded_lock_24), "Change password")
                            }
                        }
                    }
                }

                Reveal(shown, 240) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SectionHeader("Preferences")
                        ProfileCard {
                            Column(Modifier.padding(vertical = 6.dp)) {
                                SettingRow(
                                    painterResource(R.drawable.rounded_dark_mode_24), "Dark mode",
                                    trailing = {
                                        Switch(
                                            checked = darkTheme,
                                            onCheckedChange = onDarkThemeChange,
                                            colors = SwitchDefaults.colors(
                                                checkedTrackColor = MaterialTheme.colorScheme.primary,
                                                checkedThumbColor = Color.White,
                                            ),
                                        )
                                    },
                                )
                                RowDivider()
                                SettingRow(painterResource(R.drawable.rounded_notifications_24), "Notifications")
                                RowDivider()
                                SettingRow(
                                    painterResource(R.drawable.rounded_storage_24),
                                    "Delete my data from Vaku",
                                    "Remove everything sent to the server",
                                )
                            }
                        }
                    }
                }

                Reveal(shown, 360) {
                    OutlinedButton(
                        onClick = { showSignOutConfirm = true },
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp).height(54.dp),
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) {
                        Icon(painterResource(R.drawable.rounded_logout_24), null)
                        Spacer(Modifier.width(8.dp))
                        Text("Sign out", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        // Sibling of the backdrop, NOT a child
        ProfileHeader(
            hazeState = hazeState,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .onSizeChanged { headerPx = it.height },
        )
    }
}

// ───────────────────────────── Haze + header ─────────────────────────────

/**
 * Everything the glass pieces should blur must be drawn INSIDE hazeSource, including the background.
 * The header and the bottom bar stay OUTSIDE (siblings), or Haze would try to blur itself.
 */
@Composable
private fun ProfileBackdrop(
    hazeState: HazeState,
    dark: Boolean,
    content: @Composable () -> Unit,
) {
    Box(
        Modifier
            .fillMaxSize()
            .hazeSource(state = hazeState)
            .background(MaterialTheme.colorScheme.background),
    ) {
        AmbientGlow(dark)
        content()
    }
}

/** Same floating blurred header as Home and Collections. */
@Composable
private fun ProfileHeader(hazeState: HazeState, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme

    Box(
        modifier
            .fillMaxWidth()
            .hazeEffect(
                state = hazeState,
                style = HazeStyle(
                    blurRadius = 8.dp,
                    tint = HazeTint(colors.background.copy(alpha = 0.55f)),
                    noiseFactor = -1f,
                ),
            ),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(top = 6.dp, bottom = 14.dp),
        ) {
            Text("Profile", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
            Text(
                "Your account and preferences",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurface.copy(alpha = 0.65f),
            )
        }
    }
}

// ───────────────────────────── Building blocks ─────────────────────────────

/** Two very soft colour washes behind everything, so the glass has something to blur. */
@Composable
private fun AmbientGlow(dark: Boolean) {
    Canvas(Modifier.fillMaxSize()) {
        val strength = if (dark) 0.16f else 0.13f
        val top = Offset(size.width * 0.95f, 0f)
        drawCircle(
            brush = Brush.radialGradient(listOf(Sky.copy(alpha = strength), Color.Transparent), center = top, radius = size.width * 0.9f),
            radius = size.width * 0.9f,
            center = top,
        )
        val bottom = Offset(0f, size.height * 0.85f)
        drawCircle(
            brush = Brush.radialGradient(listOf(Mint.copy(alpha = strength * 0.7f), Color.Transparent), center = bottom, radius = size.width * 0.8f),
            radius = size.width * 0.8f,
            center = bottom,
        )
    }
}

/** Fade + rise into place, same as the Collections screen. */
@Composable
private fun Reveal(visible: Boolean, delayMillis: Int, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(600, delayMillis)) +
                slideInVertically(tween(600, delayMillis, FastOutSlowInEasing)) { it / 6 },
        exit = ExitTransition.None,
    ) { content() }
}

/**
 * Navy hero with slow moving light: avatar + email.
 * No email saved -> person icon and "Email not available".
 * Not loaded yet -> avatar circle only, so the placeholder doesn't flash.
 */
@Composable
private fun HeroCard(state: ProfileUiState) {
    val drift by rememberInfiniteTransition(label = "hero").animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(14_000, easing = LinearEasing)),
        label = "drift",
    )

    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(NavyGradient),
    ) {
        Canvas(Modifier.matchParentSize()) {
            val a = drift * 2f * PI.toFloat()
            val c1 = Offset(size.width * (0.92f + 0.08f * cos(a)), size.height * (0.05f + 0.08f * sin(a)))
            drawCircle(
                brush = Brush.radialGradient(listOf(Sky.copy(alpha = 0.38f), Color.Transparent), center = c1, radius = size.width * 0.6f),
                radius = size.width * 0.6f,
                center = c1,
            )
            val c2 = Offset(size.width * (0.04f + 0.10f * sin(a)), size.height * (0.98f + 0.03f * cos(a)))
            drawCircle(
                brush = Brush.radialGradient(listOf(Mint.copy(alpha = 0.18f), Color.Transparent), center = c2, radius = size.width * 0.5f),
                radius = size.width * 0.5f,
                center = c2,
            )
        }

        Column(
            Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier.size(84.dp).clip(CircleShape).background(AccentGradient),
                contentAlignment = Alignment.Center,
            ) {
                val initial = state.initial
                if (initial != null) {
                    Text(initial, style = MaterialTheme.typography.displaySmall, color = Color.White)
                } else if (state.loaded) {
                    Icon(
                        painterResource(R.drawable.rounded_person_24), null,
                        Modifier.size(44.dp), tint = Color.White,
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            when {
                !state.loaded -> Spacer(Modifier.height(24.dp)) // keeps the card height stable while loading
                state.hasEmail -> Text(
                    state.email.orEmpty(),
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                else -> Text(
                    "Email not available",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White.copy(alpha = 0.65f),
                )
            }
        }
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = 8.dp, start = 4.dp),
    )
}

/** Same card style as the info cards and smart lists on the Collections screen. */
@Composable
private fun ProfileCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface.copy(0.55f),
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
        Modifier.padding(start = 70.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
    )
}

@Composable
private fun SettingRow(
    icon: Painter,
    title: String,
    subtitle: String? = null,
    trailing: @Composable (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surface.copy(0.55f),),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, tint = colors.primary, modifier = Modifier.size(20.dp)) }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
        if (trailing != null) trailing()
        else Icon(painterResource(R.drawable.outline_chevron_right_24), null, tint = colors.onSurfaceVariant)
    }
}