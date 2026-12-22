package com.example.vaku.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource

/*
 * The frame every main screen is built from:
 *
 *   Box {
 *       HazeBackdrop(hazeState) { ...scrolling content... }     // everything the glass should blur
 *       HeaderContainer(hazeState, ...) { ...title row... }      // siblings, NOT children, of the backdrop
 *       ...selection bar / banners...
 *   }
 */

/**
 * Everything the glass pieces should blur must be drawn INSIDE hazeSource, including the background.
 * hazeSource must come before background, so the background is part of what gets recorded.
 * The header, the selection bar and the bottom bar must stay OUTSIDE (siblings), or Haze would try to blur itself.
 *
 * [ambient] is drawn first, under [content] (e.g. a soft colour wash for the glass to refract).
 */
@Composable
fun HazeBackdrop(
    hazeState: HazeState,
    modifier: Modifier = Modifier,
    ambient: (@Composable BoxScope.() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Box(
        modifier
            .fillMaxSize()
            .hazeSource(state = hazeState)
            .background(MaterialTheme.colorScheme.background),
    ) {
        ambient?.invoke(this)
        content()
    }
}

/** Floating header container: blurs whatever is behind it (the whole backdrop, not just the grid items). */
@Composable
fun HeaderContainer(
    hazeState: HazeState,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val headerBlurStyle = rememberHeaderBlurStyle()

    Box(
        modifier = modifier
            .fillMaxWidth()
            .blockTouchesBehind()
            .hazeHeaderBlur(hazeState, headerBlurStyle),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(top = 6.dp, bottom = 14.dp),
            content = content,
        )
    }
}

/**
 * The header's height before it has been measured: status bar + 6 + a 44dp row + 14. Content starts below this from the
 * very first frame, so it never sits under the header for a moment and then drops.
 */
@Composable
fun rememberHeaderEstimatePx(): Int {
    val density = LocalDensity.current
    val top = WindowInsets.statusBars.getTop(density)
    return remember(top, density) { top + with(density) { 64.dp.roundToPx() } }
}
