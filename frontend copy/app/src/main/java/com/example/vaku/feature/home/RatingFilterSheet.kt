package com.example.vaku.feature.home

import com.example.vaku.ui.components.staggerIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.vaku.R
import kotlinx.coroutines.launch
import com.example.vaku.feature.search.label

/** The sets the two quick picks stand for. */
private val BestRated = setOf(4, 5)
private val AllRated = setOf(1, 2, 3, 4, 5)

/**
 * "Rating" filter as a bottom sheet instead of a long list inside the three-dot menu.
 *
 *  - The menu stays short; it only shows what is on and opens this sheet.
 *  - Stars are laid out left to right (1..5) like the thing they stand for, with the number of photos under each.
 *  - The filter applies as you tap (the grid is already updating behind the scrim) and the big button tells you the
 *    result before you close: "Show 128 photos".
 *  - A level with no photos is dimmed and cannot be tapped, so you cannot land on an empty grid.
 *  - Quick picks for the two things people usually want: "4★ & up" and "All rated".
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RatingFilterSheet(
    selected: Set<Int>,
    counts: Map<Int, Int>,
    resultCount: Int,
    onToggle: (Int) -> Unit,
    onSet: (Set<Int>) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val colors = MaterialTheme.colorScheme

    fun tick() = haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surface,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp)
                .navigationBarsPadding(),
        ) {
            // Header: title + Clear (only when there is something to clear)
            Row(Modifier.fillMaxWidth().staggerIn(0), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Rating", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Pick one or more",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                }
                AnimatedVisibility(visible = selected.isNotEmpty(), enter = fadeIn(tween(150)), exit = fadeOut(tween(150))) {
                    TextButton(onClick = { tick(); onSet(emptySet()) }) { Text("Clear") }
                }
            }

            Spacer(Modifier.height(16.dp))

            // Quick picks
            Row(Modifier.staggerIn(1), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QuickPick("4", showStar = true, trail = "& up", selected = selected == BestRated) {
                    tick(); onSet(if (selected == BestRated) emptySet() else BestRated)
                }
                QuickPick("All rated", showStar = false, trail = "", selected = selected == AllRated) {
                    tick(); onSet(if (selected == AllRated) emptySet() else AllRated)
                }
            }

            Spacer(Modifier.height(16.dp))

            // 1..5 stars, left to right
            Row(Modifier.fillMaxWidth().staggerIn(2), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (1..5).forEach { level ->
                    val count = counts[level] ?: 0
                    val on = level in selected
                    StarTile(
                        level = level,
                        count = count,
                        selected = on,
                        enabled = on || count > 0,
                        onClick = { tick(); onToggle(level) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            // Unrated sits apart: it is "no stars", not "fewer stars"
            val unrated = counts[0] ?: 0
            UnratedRow(
                count = unrated,
                selected = 0 in selected,
                enabled = 0 in selected || unrated > 0,
                onClick = { tick(); onToggle(0) },
            )

            Spacer(Modifier.height(20.dp))

            // The result, before you leave
            val label = when {
                selected.isEmpty() -> "Done"
                resultCount == 0 -> "No photos match"
                resultCount == 1 -> "Show 1 photo"
                else -> "Show %,d photos".format(resultCount)
            }
            Button(
                onClick = { scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() } },
                modifier = Modifier.fillMaxWidth().height(52.dp).staggerIn(4),
                shape = RoundedCornerShape(16.dp),
            ) { Text(label, fontWeight = FontWeight.SemiBold) }
        }
    }
}

/** One of the five star tiles: "3 ★" with the number of photos below. */
@Composable
private fun StarTile(
    level: Int,
    count: Int,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val bg by animateColorAsState(
        if (selected) StarGold.copy(alpha = 0.16f) else colors.surfaceVariant.copy(alpha = 0.55f),
        tween(160), label = "tileBg",
    )
    val border by animateColorAsState(
        if (selected) StarGold else Color.Transparent,
        tween(160), label = "tileBorder",
    )
    // A small pop when a star is switched on
    val pop by animateFloatAsState(
        if (selected) 1.18f else 1f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "tilePop",
    )
    val desc = "$level star${if (level > 1) "s" else ""}, ${countLabel(count)} photo${if (count == 1) "" else "s"}"

    Column(
        modifier
            .height(76.dp)
            .alpha(if (enabled) 1f else 0.38f)
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .border(BorderStroke(1.5.dp, border), RoundedCornerShape(16.dp))
            .toggleable(value = selected, enabled = enabled, role = Role.Checkbox, onValueChange = { onClick() })
            .clearAndSetSemantics { contentDescription = desc },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "$level",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (selected) colors.onSurface else colors.onSurface.copy(alpha = 0.85f),
            )
            Spacer(Modifier.width(3.dp))
            Icon(
                painterResource(R.drawable.rounded_star_24), null,
                Modifier.size(16.dp).graphicsLayer { scaleX = pop; scaleY = pop },
                tint = if (selected) StarGold else colors.onSurface.copy(alpha = 0.4f),
            )
        }
        Spacer(Modifier.height(2.dp))
        Text(
            countLabel(count),
            style = MaterialTheme.typography.labelSmall,
            color = colors.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

/** "Unrated" as a full-width row with its count and a check when it is on. */
@Composable
private fun UnratedRow(count: Int, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val bg by animateColorAsState(
        if (selected) StarGold.copy(alpha = 0.16f) else colors.surfaceVariant.copy(alpha = 0.55f),
        tween(160), label = "unratedBg",
    )
    val border by animateColorAsState(
        if (selected) StarGold else Color.Transparent,
        tween(160), label = "unratedBorder",
    )
    val desc = "Unrated, ${countLabel(count)} photo${if (count == 1) "" else "s"}"

    Row(
        Modifier
            .fillMaxWidth()
            .height(52.dp)
            .alpha(if (enabled) 1f else 0.38f)
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .border(BorderStroke(1.5.dp, border), RoundedCornerShape(16.dp))
            .toggleable(value = selected, enabled = enabled, role = Role.Checkbox, onValueChange = { onClick() })
            .clearAndSetSemantics { contentDescription = desc }
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "Unrated",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.weight(1f),
        )
        Text(countLabel(count), style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
        if (selected) {
            Spacer(Modifier.width(10.dp))
            Icon(painterResource(R.drawable.rounded_check_24), null, Modifier.size(20.dp), tint = StarGold)
        }
    }
}

/** A small pill for a quick pick: [lead], an optional rounded star, then [trail] ("4 ★ & up"). */
@Composable
private fun QuickPick(lead: String, showStar: Boolean, trail: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val bg by animateColorAsState(
        if (selected) StarGold.copy(alpha = 0.16f) else Color.Transparent,
        tween(160), label = "pickBg",
    )
    val border by animateColorAsState(
        if (selected) StarGold else colors.outlineVariant,
        tween(160), label = "pickBorder",
    )
    val desc = if (showStar) "$lead stars $trail" else lead
    Row(
        Modifier
            .height(36.dp)
            .clip(CircleShape)
            .background(bg)
            .border(BorderStroke(1.dp, border), CircleShape)
            .toggleable(value = selected, role = Role.Checkbox, onValueChange = { onClick() })
            .clearAndSetSemantics { contentDescription = desc }
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(lead, style = MaterialTheme.typography.labelLarge)
        if (showStar) {
            Spacer(Modifier.width(2.dp))
            Icon(painterResource(R.drawable.rounded_star_24), null, Modifier.size(14.dp), tint = StarGold)
        }
        if (trail.isNotEmpty()) {
            Spacer(Modifier.width(4.dp))
            Text(trail, style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** 950 -> "950", 1 234 -> "1.2k", 12 345 -> "12k": fits under a small tile. */
private fun countLabel(n: Int): String = when {
    n < 1_000 -> n.toString()
    n < 10_000 -> "%.1fk".format(n / 1_000f)
    else -> "${n / 1_000}k"
}

/**
 * What the Rating row in the three-dot menu shows on its right: the chosen levels in short form
 * ("Unrated, 1–3, 5") and whether a rounded star follows it. The text star from the label is dropped on purpose:
 * the font draws it with sharp points, the icon is rounded like the rest of the app.
 */
internal fun ratingSummaryText(ratings: Set<Int>): Pair<String, Boolean>? {
    val label = ratingFilterLabel(ratings) ?: return null
    return label.replace("★", "") to (ratings.any { it in 1..5 })
}