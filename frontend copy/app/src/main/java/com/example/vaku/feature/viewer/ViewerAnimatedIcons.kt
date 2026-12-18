package com.example.vaku.feature.viewer

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.graphics.ExperimentalAnimationGraphicsApi
import androidx.compose.animation.graphics.res.animatedVectorResource
import androidx.compose.animation.graphics.res.rememberAnimatedVectorPainter
import androidx.compose.animation.graphics.vector.AnimatedImageVector
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import com.example.vaku.R
import com.example.vaku.ui.theme.Mint

/**
 * An icon that plays a one-shot animation every time [taps] changes.
 * The animated vector must end exactly where it starts (share, delete), so flipping between the start and
 * the end state replays it, forward on odd taps and backward on even taps.
 */
@OptIn(ExperimentalAnimationGraphicsApi::class)
@Composable
fun TapAnimatedIcon(
    @DrawableRes avd: Int,
    contentDescription: String?,
    taps: Int,
    modifier: Modifier = Modifier,
    tint: Color = Color.White,
) {
    val image = AnimatedImageVector.animatedVectorResource(avd)
    Icon(
        painter = rememberAnimatedVectorPainter(image, atEnd = taps % 2 == 1),
        contentDescription = contentDescription,
        modifier = modifier,
        tint = tint,
    )
}

/**
 * Upload icon: cloud while the photo is not uploaded, check mark once it is.
 * When [synced] flips to true the cloud shrinks away and the check draws itself in (tinted Mint).
 *
 * Keep this composable in the tree while the upload is running (use [hidden] to hide it behind the spinner instead of
 * removing it), and wrap it in key(photoId) so swiping to an already uploaded photo shows the check without animating.
 */
@OptIn(ExperimentalAnimationGraphicsApi::class)
@Composable
fun UploadStateIcon(
    synced: Boolean,
    dimmed: Boolean,
    hidden: Boolean,
    modifier: Modifier = Modifier,
) {
    val image = AnimatedImageVector.animatedVectorResource(R.drawable.avd_vaku_search_done)
    val tint by animateColorAsState(
        if (synced) Mint else Color.White.copy(alpha = if (dimmed) 0.35f else 1f),
        label = "uploadTint",
    )
    Icon(
        painter = rememberAnimatedVectorPainter(image, atEnd = synced),
        contentDescription = if (synced) "Ready to search" else "Add to Vaku Search",
        modifier = modifier.alpha(if (hidden) 0f else 1f),
        tint = tint,
    )
}