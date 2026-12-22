package com.example.vaku.ui.components

import androidx.compose.material3.SwitchDefaults
import com.example.vaku.ui.theme.Mint
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The capsule button used in dialogs and on the photo editors: a rounded pill with one bold label that shrinks a little
 * while pressed and fades when disabled. The caller picks the colours, so it works on a light dialog, a dark dialog
 * over a photo, and a destructive red alike. [onClick] is last so it can be a trailing lambda.
 */
@Composable
fun CapsuleButton(
    text: String,
    container: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    height: Dp = 48.dp,
    horizontalPadding: Dp = 0.dp,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier
            .height(height)
            .pressScale(interaction)
            .clip(CircleShape)
            .background(if (enabled) container else container.copy(alpha = 0.4f))
            .clickable(interactionSource = interaction, indication = LocalIndication.current, enabled = enabled, onClick = onClick)
            .padding(horizontal = horizontalPadding),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = if (enabled) contentColor else contentColor.copy(alpha = 0.6f),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

/**
 * The one switch of the app: the stock Material switch in the theme colours. Use [onPhoto] for a switch that sits on
 * the always-dark panels over a photo (the editors), where it is Mint on dark whatever the theme is.
 */
@Composable
fun VakuSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit, onPhoto: Boolean = false) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        colors = if (onPhoto) {
            SwitchDefaults.colors(
                checkedThumbColor = Color.Black,
                checkedTrackColor = Mint,
                uncheckedThumbColor = Color.White.copy(alpha = 0.8f),
                uncheckedTrackColor = Color.White.copy(alpha = 0.2f),
                uncheckedBorderColor = Color.Transparent,
            )
        } else {
            SwitchDefaults.colors()
        },
    )
}
