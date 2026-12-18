package com.example.vaku.feature.upload

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.vaku.ui.theme.onScrim

/**
 * Drawn on top of a photo tile while the photo is queued or uploading:
 * a softly pulsing dim layer plus a small spinner in the corner.
 */
@Composable
fun BoxScope.UploadingOverlay(spinnerSize: Dp = 16.dp) {
    val transition = rememberInfiniteTransition(label = "uploadPulse")
    val dim by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.8f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "uploadDim",
    )
    Box(
        Modifier
            .matchParentSize()
            .graphicsLayer { alpha = dim }
            .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.55f)),
    )
    CircularProgressIndicator(
        modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(6.dp)
            .size(spinnerSize),
        color = MaterialTheme.colorScheme.onScrim,
        strokeWidth = 2.dp,
    )
}