package com.example.vaku.ui.presentation.common

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

/**
 * The app's snackbar host: each message rises from below with a small overshoot, and can be swiped away to either side
 * instead of waiting for its timeout.
 */
@Composable
fun VakuSnackbarHost(hostState: SnackbarHostState, modifier: Modifier = Modifier) {
    SnackbarHost(hostState, modifier) { data -> SwipeAwaySnackbar(data) }
}

@Composable
private fun SwipeAwaySnackbar(data: SnackbarData) {
    val reduce = rememberReduceMotion()
    val rise = remember { Animatable(if (reduce) 0f else 1f) }          // 1 = below its place, 0 = in place
    LaunchedEffect(Unit) {
        if (!reduce) rise.animateTo(0f, spring(dampingRatio = 0.6f, stiffness = 380f))
    }
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { target ->
            if (target != SwipeToDismissBoxValue.Settled) {
                data.dismiss()
                true
            } else {
                false
            }
        },
    )
    SwipeToDismissBox(
        state = dismissState,
        backgroundContent = {},
        modifier = Modifier.graphicsLayer {
            translationY = rise.value * 72.dp.toPx()
            alpha = 1f - 0.6f * rise.value.coerceIn(0f, 1f)
        },
    ) {
        Snackbar(snackbarData = data)
    }
}