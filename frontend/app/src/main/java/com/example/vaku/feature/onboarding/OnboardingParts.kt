package com.example.vaku.feature.onboarding

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.vaku.R
import com.example.vaku.ui.components.VakuLogo
import com.example.vaku.ui.theme.Mint

/** Shared pieces of the two first-launch screens (consent + photo access). Both sit on NavyGradient. */

/** Soft white used for body copy on navy. */
internal val OnNavySoft = Color.White.copy(alpha = 0.72f)

/** The one-line promise shown on both screens. Keep it in line with the Privacy Policy. */
internal const val NO_SAVE_LINE = "We don’t save your photos"

@Composable
internal fun OnboardingHeader() {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        VakuLogo(34.dp)
        Spacer(Modifier.width(10.dp))
        Text("Vaku", style = MaterialTheme.typography.titleLarge, color = Color.White, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
internal fun OnboardingIcon(@DrawableRes id: Int, tint: Color, size: Dp = 20.dp, modifier: Modifier = Modifier) {
    Icon(painterResource(id), contentDescription = null, tint = tint, modifier = modifier.size(size))
}

/** Big mint shield that opens the consent screen. */
@Composable
internal fun ShieldBadge(size: Dp = 72.dp) {
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(Mint.copy(alpha = 0.14f))
            .border(1.5.dp, Mint, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        OnboardingIcon(R.drawable.rounded_shield_24, Mint, size / 2)
    }
}

/** Small mint pill with the shield and "We don't save your photos". */
@Composable
internal fun NoSavePill(modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier
            .clip(shape)
            .background(Mint.copy(alpha = 0.16f))
            .border(0.5.dp, Mint.copy(alpha = 0.5f), shape)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OnboardingIcon(R.drawable.rounded_shield_24, Mint, 16.dp)
        Spacer(Modifier.width(6.dp))
        Text(NO_SAVE_LINE, style = MaterialTheme.typography.labelLarge, color = Mint, fontWeight = FontWeight.Medium)
    }
}

/** Frosted panel: soft white fill and a thin bright rim. [rim] lets a card be highlighted. */
@Composable
internal fun OnboardingGlass(
    modifier: Modifier = Modifier,
    rim: Color = Color.White.copy(alpha = 0.18f),
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier
            .clip(shape)
            .background(Color.White.copy(alpha = 0.08f))
            .border(0.5.dp, rim, shape),
    ) { content() }
}