package com.example.vaku.ui.selection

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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.animation.core.animateFloatAsState
import kotlinx.coroutines.launch
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.draw.drawBehind
import androidx.compose.runtime.key
import androidx.compose.runtime.SideEffect
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.togetherWith
import androidx.compose.animation.AnimatedContent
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
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.graphics.ExperimentalAnimationGraphicsApi
import androidx.compose.animation.graphics.res.animatedVectorResource
import androidx.compose.animation.graphics.res.rememberAnimatedVectorPainter
import androidx.compose.animation.graphics.vector.AnimatedImageVector
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import com.example.vaku.ui.components.glass
import com.example.vaku.ui.components.hazeGlass

/**
 * Selection UI shared by Home and Collections, so both screens look and feel the same:
 *  - [SelectionBadge]: the round tick on a photo / album while selecting
 *  - [SelectionCountPill]: "✕ N selected", floats just below the header
 *  - [SelectionActionBar]: glass bar at the bottom (  [leading]  [ actions ]  [trailing]  )
 */
val SelectionBarHeight = 56.dp

/** The selection UI sits over busy photos, so its glass is denser (less see-through) than the headers. */
private fun selectionGlassAlpha(isDark: Boolean): Float = if (isDark) 0.60f else 0.76f

/**
 * The fade + scale of every selection badge on a screen, as ONE animation instead of one per tile. Tiles read [progress]
 * only while drawing (no recomposition per frame) and keep their badge until [fading] turns false, so the badges on
 * screen fade out together when selection ends, and ones that scroll in mid-selection are already fully shown.
 */
@OptIn(ExperimentalAnimationGraphicsApi::class)
object SelectionBadges {
    var progress by mutableFloatStateOf(0f)
        internal set

    /** The tick-drawing animation, loaded once for the whole app (see [SelectionBadgeDriver]). */
    internal var tick: AnimatedImageVector? = null

    /** True from the first frame of the fade-in until the fade-out has finished. */
    val fading: Boolean by derivedStateOf { progress > 0f }
}

/** Drives [SelectionBadges]. Placed once, near the root. */
@OptIn(ExperimentalAnimationGraphicsApi::class)
@Composable
fun SelectionBadgeDriver(selecting: Boolean) {
    // Load the tick animation ONCE. Every badge used to load it itself, so the frame where selecting starts (with 60-100
    // tiles on screen) did 60-100 XML parses at once, and the whole selecting UI waited for them.
    SelectionBadges.tick = AnimatedImageVector.animatedVectorResource(R.drawable.avd_check_draw)
    val anim = remember { Animatable(SelectionBadges.progress) }
    // Writes straight into the shared value on every frame of the animation (no recomposition involved)
    LaunchedEffect(selecting) {
        // Starting to select: the badges are already part-visible on the first frame, so it never feels like they lag
        if (selecting && anim.value < 0.35f) {
            anim.snapTo(0.35f)
            SelectionBadges.progress = 0.35f
        }
        anim.animateTo(
            targetValue = if (selecting) 1f else 0f,
            animationSpec = tween(if (selecting) 130 else 150, easing = FastOutSlowInEasing),
        ) { SelectionBadges.progress = value }
    }
}

@OptIn(ExperimentalAnimationGraphicsApi::class)
@Composable
fun SelectionBadge(
    selected: Boolean,
    modifier: Modifier = Modifier,
    shared: Boolean = false,
    // The ring around the disc. Pass another colour where the screen's background would hide it.
    rim: Color = MaterialTheme.colorScheme.background,
) {
    val primary = MaterialTheme.colorScheme.primary
    // Unselected: a clearly visible dark disc (was too faint on bright photos)
    val fill by animateColorAsState(
        if (selected) primary else Color.Black.copy(alpha = 0.45f),
        tween(140),
        label = "badgeFill",
    )
    // Selecting pops the badge (starts small, springs past full size, settles) while the tick draws itself in
    val pop = remember { Animatable(1f) }
    // A ring that opens out from the badge as it is ticked (1 = finished, nothing drawn)
    val ring = remember { Animatable(1f) }
    var first by remember { mutableStateOf(true) }
    LaunchedEffect(selected) {
        if (first) { first = false; return@LaunchedEffect }
        if (selected) {
            pop.snapTo(0.72f)
            launch {
                ring.snapTo(0f)
                ring.animateTo(1f, tween(440, easing = LinearOutSlowInEasing))
            }
            pop.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = 500f))
        }
    }
    val tick = SelectionBadges.tick ?: AnimatedImageVector.animatedVectorResource(R.drawable.avd_check_draw)
    Box(
        modifier
            .size(18.dp)
            .graphicsLayer {
                // [shared]: one animation for every badge on the screen (see SelectionBadges), read only while drawing.
                // A badge that scrolls into view mid-selection simply finds it already at 1: no animation of its own.
                val a = if (shared) SelectionBadges.progress else 1f
                val sc = pop.value * (0.55f + 0.45f * a)
                scaleX = sc
                scaleY = sc
                alpha = a
            }
            .drawBehind {
                val r = ring.value
                if (r < 1f) {
                    drawCircle(
                        color = primary.copy(alpha = 0.5f * (1f - r)),
                        radius = size.minDimension / 2f + 10.dp.toPx() * r,
                        style = Stroke(2.dp.toPx()),
                    )
                }
            }
            .clip(CircleShape)
            .background(fill)
            .border(1.5.dp, rim, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        // Always composed: it is invisible (nothing drawn) until `selected` flips it to the end state.
        // A badge that is already selected when it scrolls into view shows the finished tick without animating.
        Icon(
            painter = rememberAnimatedVectorPainter(tick, atEnd = selected),
            contentDescription = null,
            modifier = Modifier.size(12.dp),
            tint = MaterialTheme.colorScheme.onPrimary,
        )
    }
}

/**
 * A number whose digits roll like an odometer: going up, the old digit leaves through the top and the new one rises
 * from below (the other way when going down). Only the digits that changed move.
 */
@Composable
fun RollingNumber(value: Int, style: TextStyle, color: Color, modifier: Modifier = Modifier) {
    var previous by remember { mutableIntStateOf(value) }
    val goingUp = value >= previous
    SideEffect { previous = value }

    val digits = value.toString()
    Row(modifier.clearAndSetSemantics { contentDescription = digits }) {
        digits.forEachIndexed { index, ch ->
            // Keyed by place (ones, tens...), so the ones digit stays the same slot when a new tens digit appears
            val place = digits.length - 1 - index
            key(place) {
                AnimatedContent(
                    targetState = ch,
                    transitionSpec = {
                        val dir = if (goingUp) 1 else -1
                        (slideInVertically(spring(dampingRatio = 0.8f, stiffness = 420f)) { dir * it } + fadeIn(tween(120))) togetherWith
                                (slideOutVertically(tween(160)) { -dir * it } + fadeOut(tween(100)))
                    },
                    label = "digit$place",
                ) { c -> Text(c.toString(), style = style, color = color, maxLines = 1) }
            }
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
            .padding(start = 10.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painterResource(R.drawable.rounded_close_24), "Cancel selection",
            Modifier.size(16.dp), tint = colors.onSurface,
        )
        Spacer(Modifier.width(6.dp))
        RollingNumber(count, MaterialTheme.typography.titleSmall, colors.onSurface)
        Text(" selected", style = MaterialTheme.typography.titleSmall, color = colors.onSurface)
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
    /** A small pill that hugs its content, centred between the side buttons (the "N selected" bar). */
    compact: Boolean = false,
    actions: @Composable RowScope.() -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        // Rises at once (no wait) while the tab bar drops away, with a small overshoot; leaves quickly
        enter = slideInVertically(tween(300, easing = CubicBezierEasing(0.2f, 0.9f, 0.25f, 1.1f))) { it * 3 / 5 } +
                fadeIn(tween(100)),
        exit = slideOutVertically(tween(180, easing = FastOutLinearInEasing)) { it } + fadeOut(tween(120)),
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
                if (compact) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        Row(
                            Modifier.hazeGlass(hazeState, CircleShape, isDark, tintAlpha = selectionGlassAlpha(isDark)),
                            verticalAlignment = Alignment.CenterVertically,
                            content = actions,
                        )
                    }
                } else {
                    Row(
                        (if (fillWidth) Modifier.weight(1f) else Modifier)
                            .heightIn(min = SelectionBarHeight)
                            .hazeGlass(hazeState, CircleShape, isDark, tintAlpha = selectionGlassAlpha(isDark))
                            .then(if (fillWidth) Modifier else Modifier.padding(horizontal = 18.dp)),
                        horizontalArrangement = if (fillWidth) Arrangement.SpaceEvenly else Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        content = actions,
                    )
                }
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
        compact = true,
    ) {
        Row(
            Modifier
                .height(SelectionBarHeight)
                .clip(CircleShape)
                .clickable(onClick = onClear)
                .padding(start = 18.dp, end = 22.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(R.drawable.rounded_close_24), "Cancel selection", Modifier.size(20.dp), tint = colors.onSurface)
            Spacer(Modifier.width(8.dp))
            RollingNumber(count, MaterialTheme.typography.titleMedium, colors.onSurface)
            Text(" selected", style = MaterialTheme.typography.titleMedium, color = colors.onSurface, maxLines = 1)
        }
    }
}