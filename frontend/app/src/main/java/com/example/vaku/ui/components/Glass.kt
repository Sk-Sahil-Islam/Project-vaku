package com.example.vaku.ui.components

import com.example.vaku.ui.theme.isDark
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Translucent glass: soft fill, bright rim, drop shadow. Same recipe as VakuBottomBar and the Home header.
 * [isDark] is the in-app theme switch, not the system theme.
 */
fun Modifier.glass(
    shape: Shape,
    isDark: Boolean,
    elevation: Dp = 12.dp,
    fill: Brush? = null,
    rim: Color? = null,
): Modifier {
    val glassFill = fill ?: Brush.verticalGradient(
        if (isDark) {
            listOf(
                Color.Black.copy(alpha = 0.54f),
                Color.Black.copy(alpha = 0.3f),
            )
        } else {
            listOf(
                Color.White.copy(alpha = 0.80f),
                Color.White.copy(alpha = 0.52f),
            )
        }
    )

    val rim = rim ?: if (isDark) {
        Color.White.copy(alpha = 0.2f)
    } else {
        Color.Black.copy(alpha = 0.2f)
    }
    return this
        .shadow(
            elevation = elevation,
            shape = shape,
            ambientColor = Color.Black.copy(alpha = 0.35f),
            spotColor = Color.Black.copy(alpha = 0.35f),
        )
        .clip(shape)
        .background(glassFill)
        .border(1.dp, rim, shape)
}


/** Round glass button with a single icon. */
@Composable
fun GlassIconButton(
    @DrawableRes icon: Int,
    contentDescription: String?,
    isDark: Boolean = MaterialTheme.colorScheme.isDark,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    iconAlpha: Float = 0.85f,
) {
    Box(
        modifier
            .size(size)
            .glass(CircleShape, isDark, elevation = 8.dp)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painterResource(icon), contentDescription,
            Modifier.size(22.dp),
            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = iconAlpha),
        )
    }
}

/** Glass capsule for short labels and actions. Tappable when [onClick] is given. */
@Composable
fun GlassPill(
    isDark: Boolean = MaterialTheme.colorScheme.isDark,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val base = modifier.glass(CircleShape, isDark, elevation = 8.dp)
    Row(
        (if (onClick != null) base.clickable(onClick = onClick) else base)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}