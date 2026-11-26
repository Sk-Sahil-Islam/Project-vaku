package com.example.vaku.ui.presentation.common

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.graphics.ExperimentalAnimationGraphicsApi
import androidx.compose.animation.graphics.res.animatedVectorResource
import androidx.compose.animation.graphics.res.rememberAnimatedVectorPainter
import androidx.compose.animation.graphics.vector.AnimatedImageVector
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import com.example.vaku.R

/**
 * The password eye. The lid closes, the icon swaps (open eye <-> slashed eye) while it is shut, and the lid opens
 * again with a little bounce: a blink. It keeps your existing icons, including the gap around the slash.
 */
@Composable
fun BlinkingEyeIcon(
    visible: Boolean,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
) {
    var shown by remember { mutableStateOf(visible) }
    val lid = remember { Animatable(1f) }
    LaunchedEffect(visible) {
        if (visible == shown) return@LaunchedEffect
        lid.animateTo(0.08f, tween(110))
        shown = visible
        lid.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium))
    }
    Icon(
        painter = painterResource(if (shown) R.drawable.rounded_visibility_24 else R.drawable.rounded_visibility_off_24),
        contentDescription = contentDescription,
        modifier = modifier.graphicsLayer { scaleY = lid.value },
        tint = tint,
    )
}

/**
 * Plays an animated vector every time [trigger] changes (a switch value, a tap counter, a "shown" flag...).
 * It does NOT play on first composition. The animated vector must return to its resting pose, so flipping between
 * the start and end state simply replays it.
 */
@OptIn(ExperimentalAnimationGraphicsApi::class)
@Composable
fun ChangeAnimatedIcon(
    @DrawableRes avd: Int,
    trigger: Any?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
) {
    val image = AnimatedImageVector.animatedVectorResource(avd)
    var plays by remember { mutableIntStateOf(0) }
    var last by remember { mutableStateOf(trigger) }
    LaunchedEffect(trigger) {
        if (trigger != last) {
            plays++
            last = trigger
        }
    }
    Icon(
        painter = rememberAnimatedVectorPainter(image, atEnd = plays % 2 == 1),
        contentDescription = contentDescription,
        modifier = modifier,
        tint = tint,
    )
}