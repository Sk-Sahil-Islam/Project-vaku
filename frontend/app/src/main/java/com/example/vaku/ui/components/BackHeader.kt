package com.example.vaku.ui.components

import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.vaku.R
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.rememberHazeState

/** The floating blurred header of Profile and the screens opened from it: a glass back button and the title. */
@Composable
fun BackHeader(
    title: String,
    hazeState: HazeState,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    /** Shown at the right end of the header. */
    action: @Composable () -> Unit = {},
) {
    HeaderContainer(hazeState, modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlassIconButton(icon = R.drawable.rounded_arrow_back_ios_24, contentDescription = "Back", onClick = onBack)
            Spacer(Modifier.width(12.dp))
            Text(
                title,
                Modifier.weight(1f),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            action()
        }
    }
}

/** A scrolling page under a [BackHeader]. The content scrolls behind the header and stays above the keyboard. */
@Composable
fun BackHeaderScreen(
    title: String,
    onBack: () -> Unit,
    action: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val hazeState = rememberHazeState()

    // The header floats over the content, so its height becomes the content's top padding
    val estimate = rememberHeaderEstimatePx()
    var headerPx by remember { mutableIntStateOf(estimate) }
    val headerHeight = with(LocalDensity.current) { headerPx.toDp() }

    Box(Modifier.fillMaxSize()) {
        HazeBackdrop(hazeState) {
            Column(
                Modifier
                    .fillMaxSize()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(top = headerHeight + 16.dp)
                    .navigationBarsPadding()
                    .padding(start = 24.dp, end = 24.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                content = content,
            )
        }

        // Sibling of the backdrop, NOT a child
        BackHeader(
            title, hazeState, onBack,
            Modifier.align(Alignment.TopCenter).onSizeChanged { headerPx = it.height },
            action,
        )
    }
}