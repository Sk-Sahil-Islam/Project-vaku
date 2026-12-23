package com.example.vaku.ui.components

import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.BoxWithConstraints
import com.example.vaku.ui.theme.isDark
import com.example.vaku.ui.theme.MintOnLight
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.vaku.R
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import com.example.vaku.ui.theme.LetterAvatarGradient
import com.example.vaku.ui.theme.Mint

/** Person icon on the soft mint avatar in light mode: a deeper mint, since the bright one fades on a pale disc. */

/** First letter of the email when signed in, a blank person icon when not (or when no email is saved). */
@Composable
fun ProfileAvatar(isSignedIn: Boolean, initial: String?, size: Dp, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val showLetter = isSignedIn && initial != null
    val dark = colors.isDark
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(
                when {
                    showLetter -> LetterAvatarGradient
                    // Not logged in: a soft mint tint with a thin mint ring, calm but still visible on light and dark.
                    !isSignedIn -> Mint.copy(alpha = if (dark) 0.18f else 0.24f).let { Brush.linearGradient(listOf(it, it)) }
                    else -> Brush.linearGradient(listOf(colors.onSurface.copy(alpha = 0.12f), colors.onSurface.copy(alpha = 0.12f)))
                }
            )
            .then(if (!isSignedIn) Modifier.border(1.dp, Mint.copy(alpha = if (dark) 0.40f else 0.55f), CircleShape) else Modifier)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        val avatar = if (isSignedIn) avatarFor(CurrentAvatar.id) else null
        if (avatar != null) {
            Image(painterResource(avatar.res), "Profile", Modifier.fillMaxSize())
        } else if (showLetter) {
            InitialLetter(initial.orEmpty())
        } else {
            Icon(
                painterResource(R.drawable.rounded_person_24), "Profile",
                Modifier.size(size * 0.58f),
                // Not logged in: mint icon (a deeper mint in light mode so it does not fade on the pale disc).
                // Logged in, but the initial is not there yet: normal.
                tint = if (isSignedIn) colors.onSurface.copy(alpha = 1f) else if (dark) Mint else MintOnLight,
            )
        }
    }
}
/** Letter height as a share of the circle's diameter, the same for every letter avatar in the app. */
private const val LETTER_TO_CIRCLE = 0.56f

/** The initial of a letter avatar. Fills the circle it is put in and sizes the letter from it. */
@Composable
fun InitialLetter(initial: String) {
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        // Converted from dp, so the phone's font size setting can't push the letter out of the circle
        val size = with(LocalDensity.current) { (maxWidth * LETTER_TO_CIRCLE).toSp() }
        Text(
            initial,
            color = MaterialTheme.colorScheme.background,
            style = MaterialTheme.typography.titleSmall.copy(fontSize = size, lineHeight = size),
            fontWeight = FontWeight.SemiBold,
        )
    }
}