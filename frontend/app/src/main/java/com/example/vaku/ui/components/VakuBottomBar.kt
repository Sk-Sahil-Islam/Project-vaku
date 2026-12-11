package com.example.vaku.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.graphics.ExperimentalAnimationGraphicsApi
import androidx.compose.animation.graphics.res.animatedVectorResource
import androidx.compose.animation.graphics.res.rememberAnimatedVectorPainter
import androidx.compose.animation.graphics.vector.AnimatedImageVector
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.vaku.app.navigation.Screen
import com.example.vaku.ui.theme.Mint
import dev.chrisbanes.haze.HazeState
import com.example.vaku.feature.upload.OrbBase
import com.example.vaku.feature.upload.UploadTabOrb
import com.example.vaku.feature.upload.UploadTabStatus

/**
 * Floating frosted-glass pill. The selected tab shows its icon with the label to the right; the others show only
 * their icon.
 *
 * One glass lens sits behind the tabs and glides to the selected tab. Every tab has a progress value (0 = icon
 * only, 1 = icon + label) animated with the same spring. The tab widths, the label reveal and the lens position
 * and size are all calculated from those same values, so they always move together and can never drift apart.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VakuBottomBar(
    hazeState: HazeState,
    items: List<NavTab>,
    isSelected: (Screen) -> Boolean,
    onClick: (Screen) -> Unit,
    isDark: Boolean,
    /** While photos upload, the Upload tab's icon becomes a liquid orb (see [UploadTabOrb]). null = normal icon. */
    uploadStatus: UploadTabStatus? = null,
    /** Photos are being checked: uploading is locked, so the Upload tab is dimmed. */
    uploadDimmed: Boolean = false,
    /** Long-press on the Upload tab while uploading opens Pause / Resume and Cancel. */
    onUploadPauseResume: () -> Unit = {},
    onUploadCancel: () -> Unit = {},
) {
    val tabHeight = 48.dp
    val tabPadding = 16.dp     // left and right of the icon
    val iconSize = 24.dp
    val labelGap = 8.dp        // between the icon and the label
    val tabSpacing = 4.dp

    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)

    // The label's real width, so a tab can grow to exactly fit it (no wrapping, no jumping at the end)
    val labelWidths: List<Dp> = items.map { (_, label, _) ->
        remember(label, labelStyle, density) {
            with(density) {
                textMeasurer.measure(label, labelStyle, maxLines = 1, softWrap = false).size.width.toDp()
            }
        }
    }

    // 0f..1f per tab. A calm spring with no bounce: it can't overshoot and squash the label.
    val progress: List<Float> = items.map { (screen, _, _) ->
        animateFloatAsState(
            targetValue = if (isSelected(screen)) 1f else 0f,
            animationSpec = spring(dampingRatio = 1f, stiffness = 260f),
            label = "tabProgress",
        ).value.coerceIn(0f, 1f)
    }

    // Selection change: the lens squashes a little and wobbles back (it only scales, the geometry above is untouched)
    val selectedIndex = items.indexOfFirst { isSelected(it.screen) }
    val squish = remember { Animatable(0f) }
    var firstSelection by remember { mutableStateOf(true) }
    LaunchedEffect(selectedIndex) {
        if (firstSelection) { firstSelection = false; return@LaunchedEffect }
        squish.snapTo(1f)
        squish.animateTo(0f, spring(dampingRatio = 0.45f, stiffness = 300f))
    }
    val haptic = LocalHapticFeedback.current

    // While uploading, the Upload tab's icon is the orb, which is wider than the icon (38dp against 24dp), so its label
    // is pushed a little further away. It follows the orb's fade, so the label slides over instead of jumping.
    val uploadOrbShown by animateFloatAsState(
        targetValue = if (uploadStatus != null) 1f else 0f,
        animationSpec = tween(350),
        label = "uploadOrbShown",
    )
    val orbExtraGap = 7.dp
    val extraGaps = items.map { if (it.screen == Screen.UploadScreen) orbExtraGap * uploadOrbShown else 0.dp }

    // Tab geometry for the current progress values
    val widths = items.indices.map { i ->
        tabPadding * 2 + iconSize + (labelGap + extraGaps[i] + labelWidths[i]) * progress[i]
    }
    val lefts = items.indices.map { i ->
        var x = 0.dp
        for (j in 0 until i) x += widths[j] + tabSpacing
        x
    }
    // The lens is the average of the tab rectangles, weighted by progress: while one tab grows and the next
    // shrinks, it slides and resizes from one to the other in a single smooth motion.
    val total = progress.sum().coerceAtLeast(0.001f)
    var lensLeft = 0.dp
    var lensWidth = 0.dp
    items.indices.forEach { i ->
        val weight = progress[i] / total
        lensLeft += lefts[i] * weight
        lensWidth += widths[i] * weight
    }

    // The Upload tab's celebration: sparks fly a moment after the tick starts drawing. They are drawn here, not inside
    // the tab, because the tab clips what it holds.
    val uploadIndex = items.indexOfFirst { it.screen == Screen.UploadScreen }
    val uploadDone = uploadStatus is UploadTabStatus.Done
    var sparksOn by remember { mutableStateOf(false) }
    LaunchedEffect(uploadDone) {
        sparksOn = false
        if (uploadDone) {
            kotlinx.coroutines.delay(300)
            sparksOn = true
        }
    }

    // The lens is a little more opaque than the bar, so the selected tab stands out on the blur
    val lensFill = Brush.verticalGradient(
        if (isDark) listOf(Color.Black.copy(alpha = 0.50f), Color.Black.copy(alpha = 0.35f))
        else listOf(Color.White.copy(alpha = 0.95f), Color.White.copy(alpha = 0.70f))
    )
    val rim = if (isDark) Color.White.copy(alpha = 0.06f)
    else Color.Black.copy(alpha = 0.14f)

    Box(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .hazeGlass(hazeState, CircleShape, isDark, blurRadius = 16.dp)
                .padding(6.dp),
        ) {
            // The one glass lens behind all tabs
            Box(
                Modifier
                    .offset(x = lensLeft)
                    .width(lensWidth)
                    .height(tabHeight)
                    .graphicsLayer {
                        scaleX = 1f + 0.06f * squish.value
                        scaleY = 1f - 0.10f * squish.value
                    }
                    .clip(CircleShape)
                    .glass(CircleShape, isDark, elevation = 10.dp, fill = lensFill, rim = rim)
                    .border(0.8.dp, Color.White.copy(alpha = if (isDark) 0.35f else 0.9f), CircleShape),
            )

            Row(horizontalArrangement = Arrangement.spacedBy(tabSpacing)) {
                items.forEachIndexed { i, (screen, label, avd) ->
                    val p = progress[i]
                    val fg by animateColorAsState(
                        targetValue = if (isSelected(screen)) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f),
                        animationSpec = tween(380, easing = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1f)),
                        label = "tabColor",
                    )
                    val interaction = remember { MutableInteractionSource() }
                    val pressed by interaction.collectIsPressedAsState()
                    val pressScale by animateFloatAsState(
                        targetValue = if (pressed) 0.96f else 1f,
                        animationSpec = spring(dampingRatio = 1f, stiffness = 700f),
                        label = "tabPress",
                    )

                    val isUpload = screen == Screen.UploadScreen
                    val orbShown = if (isUpload) uploadOrbShown else 0f
                    val dim by animateFloatAsState(
                        targetValue = if (isUpload && uploadDimmed) 0.4f else 1f,
                        animationSpec = tween(250),
                        label = "uploadDim",
                    )
                    val canManage = isUpload && uploadStatus is UploadTabStatus.Uploading
                    var menuOpen by remember { mutableStateOf(false) }

                    Box(
                        Modifier
                            .width(widths[i])
                            .height(tabHeight)
                            .graphicsLayer { scaleX = pressScale; scaleY = pressScale }
                            .clip(CircleShape)
                            .combinedClickable(
                                interactionSource = interaction,
                                indication = null,
                                onLongClick = if (canManage) ({
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    menuOpen = true
                                }) else null,
                                onClick = {
                                    if (!isSelected(screen)) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onClick(screen)
                                },
                            ),
                    ) {
                        Row(
                            Modifier
                                .fillMaxHeight()
                                .padding(start = tabPadding)
                                .graphicsLayer { alpha = dim },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            // The icon's slot. While uploading, the orb (38dp, a little bigger than the icon) sits on
                            // top of it and the normal icon fades out underneath.
                            Box(Modifier.size(iconSize), contentAlignment = Alignment.Center) {
                                NavTabIcon(
                                    avd = avd,
                                    label = label,
                                    selected = isSelected(screen),
                                    tint = fg,
                                    modifier = Modifier
                                        .size(iconSize)
                                        .graphicsLayer {
                                            val s = 1f + 0.06f * p
                                            scaleX = s
                                            scaleY = s
                                            alpha = 1f - orbShown
                                        },
                                )
                                if (isUpload) {
                                    UploadTabOrb(
                                        status = uploadStatus,
                                        shown = orbShown,
                                        // Same colour as the plain icon, so the tab doesn't change colour when an upload starts
                                        glyphColor = fg,
                                        baseColor = if (isDark) OrbBase else Color.Black.copy(alpha = 0.08f),
                                        modifier = Modifier.wrapContentSize(unbounded = true),
                                    )
                                }
                            }
                            // The label is revealed by the tab's width; it fades in only once there is room for it
                            Box(
                                Modifier
                                    .width((labelGap + extraGaps[i] + labelWidths[i]) * p)
                                    .clipToBounds(),
                            ) {
                                Text(
                                    label,
                                    color = fg,
                                    style = labelStyle,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier
                                        .wrapContentWidth(Alignment.Start, unbounded = true)
                                        .padding(start = labelGap + extraGaps[i])
                                        .graphicsLayer { translationX = -6.dp.toPx() * (1f - p) }
                                        .alpha(((p - 0.35f) / 0.65f).coerceIn(0f, 1f)),
                                )
                            }
                        }
                        if (canManage) {
                            val paused = (uploadStatus as? UploadTabStatus.Uploading)?.paused == true
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem(
                                    text = { Text(if (paused) "Resume upload" else "Pause upload") },
                                    onClick = { menuOpen = false; onUploadPauseResume() },
                                )
                                DropdownMenuItem(
                                    text = { Text("Cancel upload") },
                                    onClick = { menuOpen = false; onUploadCancel() },
                                )
                            }
                        }
                    }
                }
            }

            // Sparks over the Upload tab's icon when a job completes (the glass is wider than the tab, so nothing clips)
            if (sparksOn && uploadIndex >= 0) {
                SparkBurst(
                    Mint,
                    Modifier
                        .align(Alignment.CenterStart)
                        .offset(x = lefts[uploadIndex] + tabPadding + iconSize / 2 - 28.dp),
                    size = 56.dp,
                )
            }
        }
    }
}

/** One bottom-bar tab: its icon and the animated drawable that plays when the tab becomes selected. */
data class NavTab(val screen: Screen, val label: String, @DrawableRes val avd: Int)

/**
 * Tab icon. The animated vector plays once every time the tab BECOMES selected (not when it is deselected, and not
 * when the bar first appears with the tab already selected). The animations return to their resting pose, so
 * flipping between the start and end state replays them.
 */
@OptIn(ExperimentalAnimationGraphicsApi::class)
@Composable
private fun NavTabIcon(
    @DrawableRes avd: Int,
    label: String,
    selected: Boolean,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    val image = AnimatedImageVector.animatedVectorResource(avd)
    var plays by remember { mutableIntStateOf(0) }
    var wasSelected by remember { mutableStateOf(selected) }
    LaunchedEffect(selected) {
        if (selected && !wasSelected) plays++
        wasSelected = selected
    }
    Icon(
        painter = rememberAnimatedVectorPainter(image, atEnd = plays % 2 == 1),
        contentDescription = label,
        tint = tint,
        modifier = modifier,
    )
}