package com.example.vaku.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.vaku.R
import com.example.vaku.ui.theme.onSuccess
import com.example.vaku.ui.theme.success

/*
 * The layers every photo tile draws over its thumbnail, so a selected or uploaded photo looks the same on Home,
 * Collections, the Vaku Search upload picker and anywhere else a tile appears. Order inside a tile:
 *
 *   thumbnail -> SelectionDim -> UploadingOverlay -> badges (UploadedCheck, SelectionBadge)
 */

/** Selected: the photo just dims (no shrinking); the circle in the corner shows the selection. */
@Composable
fun BoxScope.SelectionDim(selected: Boolean) {
    val dim by animateFloatAsState(if (selected) 0.4f else 0f, label = "selectDim")
    if (dim > 0f) Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = dim)))
}

/** The small green tick in the bottom-right corner: this photo is already in Vaku Search. */
@Composable
fun BoxScope.UploadedCheck() {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.align(Alignment.BottomEnd).padding(6.dp).size(18.dp).clip(CircleShape).background(colors.success),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(R.drawable.rounded_check_24), "Ready to search", Modifier.size(12.dp), tint = colors.onSuccess)
    }
}
