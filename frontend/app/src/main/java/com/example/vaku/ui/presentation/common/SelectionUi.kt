package com.example.vaku.ui.presentation.common

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.vaku.R
import dev.chrisbanes.haze.HazeState

/**
 * Selection UI shared by Home and Collections, so both screens look and feel the same:
 *  - [SelectionBadge]: the round tick on a photo / album while selecting
 *  - [SelectionCountPill]: "✕ N selected", floats just below the header
 *  - [SelectionActionBar]: glass bar at the bottom (  [leading]  [ actions ]  [trailing]  )
 */
val SelectionBarHeight = 56.dp

/** The selection UI sits over busy photos, so its glass is denser (less see-through) than the headers. */
private fun selectionGlassAlpha(isDark: Boolean): Float = if (isDark) 0.60f else 0.76f

@Composable
fun SelectionBadge(selected: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(18.dp)
            .clip(CircleShape)
            // Unselected: a clearly visible dark disc (was too faint on bright photos)
            .background(if (selected) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.45f))
            .border(1.5.dp, MaterialTheme.colorScheme.background, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Icon(
                painterResource(R.drawable.rounded_check_24), null,
                Modifier.size(12.dp), tint = MaterialTheme.colorScheme.onPrimary,
            )
        }
    }
}

/** "✕  N selected" pill that floats just below the header while selecting. */
@Composable
fun SelectionCountPill(
    hazeState: HazeState,
    count: Int,
    isDark: Boolean,
    onClose: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .hazeGlass(hazeState, CircleShape, isDark, tintAlpha = selectionGlassAlpha(isDark))
            .clip(CircleShape)
            .clickable(onClick = onClose)
            .padding(start = 12.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painterResource(R.drawable.rounded_close_24), "Cancel selection",
            Modifier.size(18.dp), tint = colors.onSurface,
        )
        Spacer(Modifier.width(8.dp))
        Text("$count selected", style = MaterialTheme.typography.titleSmall, color = colors.onSurface)
    }
}

/**
 * Bottom bar: an optional round button on each side and a glass pill of actions in the middle,
 * the same shape as the photo viewer's bar. Slides in while [visible].
 * [fillWidth] = true stretches the pill between the side buttons (Home); false makes it only as wide
 * as its icons and centres it (Collections).
 */
@Composable
fun SelectionActionBar(
    hazeState: HazeState,
    visible: Boolean,
    isDark: Boolean,
    bottomInset: Dp,
    modifier: Modifier = Modifier,
    fillWidth: Boolean = true,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = slideInVertically { it } + fadeIn(),
        exit = slideOutVertically { it } + fadeOut(),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(bottom = bottomInset)
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = if (fillWidth) Arrangement.spacedBy(12.dp)
                else Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                leading?.invoke()
                Row(
                    (if (fillWidth) Modifier.weight(1f) else Modifier)
                        .heightIn(min = SelectionBarHeight)
                        .hazeGlass(hazeState, CircleShape, isDark, tintAlpha = selectionGlassAlpha(isDark))
                        .then(if (fillWidth) Modifier else Modifier.padding(horizontal = 18.dp)),
                    horizontalArrangement = if (fillWidth) Arrangement.SpaceEvenly else Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    content = actions,
                )
                trailing?.invoke()
            }
        }
    }
}

@Composable
fun BarCircle(
    iconRes: Int,
    description: String,
    tint: Color,
    hazeState: HazeState,
    isDark: Boolean,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(SelectionBarHeight)
            .hazeGlass(hazeState, CircleShape, isDark, tintAlpha = selectionGlassAlpha(isDark))
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(iconRes), description, Modifier.size(24.dp), tint = tint)
    }
}

@Composable
fun BarAction(
    iconRes: Int,
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    tint: Color = Color.Unspecified,
) {
    val color = if (tint == Color.Unspecified) MaterialTheme.colorScheme.onSurface else tint
    Column(
        Modifier
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick)
            .graphicsLayer { alpha = if (enabled) 1f else 0.4f }
            .padding(horizontal = 14.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(painterResource(iconRes), label, Modifier.size(22.dp), tint = color)
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = color.copy(alpha = 0.8f), maxLines = 1)
    }
}

/**
 * While photos are being selected, the floating tab bar makes room for the selection bar. Screens call
 * [HideBottomBarWhile]; MainActivity reads [BottomBarVisibility.hidden]. A counter, so two screens can never undo each
 * other's request.
 */
object BottomBarVisibility {
    var hiders by mutableIntStateOf(0)
        internal set
    val hidden: Boolean get() = hiders > 0
}

@Composable
fun HideBottomBarWhile(active: Boolean) {
    DisposableEffect(active) {
        if (active) BottomBarVisibility.hiders++
        onDispose { if (active) BottomBarVisibility.hiders-- }
    }
}

/**
 * The selection bar that replaces the tab bar:  [ leading ]  [ ✕ N selected ]  [ trailing ].
 * Usually leading = Share and trailing = Delete. Tapping the middle pill cancels the selection.
 */
@Composable
fun SelectionBottomBar(
    hazeState: HazeState,
    visible: Boolean,
    isDark: Boolean,
    bottomInset: Dp,
    count: Int,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    // [bottomInset] comes from Scaffold and includes the tab bar, which is animating away at the very moment this bar
    // slides in. Following it made this bar start high and then drop. The tab bar and this bar share the same spot, so
    // use only the (constant) system navigation-bar inset and the bar sits there from the first frame.
    val stableInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    SelectionActionBar(
        hazeState = hazeState,
        visible = visible,
        isDark = isDark,
        bottomInset = stableInset,
        modifier = modifier,
        leading = leading,
        trailing = trailing,
    ) {
        Row(
            Modifier
                .clip(CircleShape)
                .clickable(onClick = onClear)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(R.drawable.rounded_close_24), "Cancel selection", Modifier.size(18.dp), tint = colors.onSurface)
            Spacer(Modifier.width(8.dp))
            Text("$count selected", style = MaterialTheme.typography.titleSmall, color = colors.onSurface, maxLines = 1)
        }
    }
}