package com.example.vaku.ui.presentation.home_screen

import com.example.vaku.ui.presentation.common.staggerIn
import com.example.vaku.ui.presentation.common.pressScale
import com.example.vaku.ui.presentation.common.Motion
import com.example.vaku.ui.presentation.common.DrawnCheck
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.LocalIndication
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.scaleOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * "Tags" filter as a bottom sheet, built like [RatingFilterSheet]: the three-dot menu only shows what is on and opens
 * this sheet.
 *
 *  - Every tag in use is a chip with the number of photos it would show (inside the current Show / rating filters).
 *  - Pick one or more: photos that have ANY of the picked tags are shown. The grid updates as you tap.
 *  - A tag with no photos in the current filters is dimmed and cannot be tapped (unless it is already on).
 *  - With many tags a small search box finds one by name.
 *  - The big button tells you the result before you close: "Show 24 photos".
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun TagFilterSheet(
    tags: List<String>,
    counts: Map<String, Int>,
    selected: Set<String>,
    resultCount: Int,
    onToggle: (String) -> Unit,
    onSet: (Set<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val colors = MaterialTheme.colorScheme
    var search by remember { mutableStateOf("") }

    fun tick() = haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    fun isOn(tag: String) = selected.any { it.equals(tag, ignoreCase = true) }

    val shown = remember(tags, search) {
        val q = search.trim().lowercase()
        if (q.isEmpty()) tags else tags.filter { it.lowercase().contains(q) }
    }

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
            Row(Modifier.fillMaxWidth().staggerIn(0), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Tags", style = MaterialTheme.typography.titleLarge)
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

            if (tags.size > 8) {
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Find a tag") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().staggerIn(1),
                    shape = RoundedCornerShape(16.dp),
                )
            }

            Spacer(Modifier.height(16.dp))

            Column(Modifier.heightIn(max = 320.dp).staggerIn(2).verticalScroll(rememberScrollState())) {
                if (shown.isEmpty()) {
                    Text("No tags match", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        shown.forEach { tag ->
                            val count = counts[tag.lowercase()] ?: 0
                            val on = isOn(tag)
                            TagFilterChip(
                                tag = tag,
                                count = count,
                                selected = on,
                                enabled = on || count > 0,
                                onClick = { tick(); onToggle(tag) },
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(20.dp))

            val label = when {
                selected.isEmpty() -> "Done"
                resultCount == 0 -> "No photos match"
                resultCount == 1 -> "Show 1 photo"
                else -> "Show %,d photos".format(resultCount)
            }
            Button(
                onClick = { scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() } },
                modifier = Modifier.fillMaxWidth().height(52.dp).staggerIn(3),
                shape = RoundedCornerShape(16.dp),
            ) { Text(label, fontWeight = FontWeight.SemiBold) }
        }
    }
}

/** One tag as a pill: its name and the number of photos. */
@Composable
private fun TagFilterChip(tag: String, count: Int, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val bg by animateColorAsState(
        if (selected) colors.primary.copy(alpha = 0.16f) else colors.surfaceVariant.copy(alpha = 0.55f),
        tween(160), label = "tagBg",
    )
    val border by animateColorAsState(
        if (selected) colors.primary else Color.Transparent,
        tween(160), label = "tagBorder",
    )
    val desc = "$tag, ${tagCountLabel(count)} photo${if (count == 1) "" else "s"}"
    val interaction = remember { MutableInteractionSource() }
    Row(
        Modifier
            .animateContentSize(Motion.snappy())
            .height(40.dp)
            .pressScale(interaction, 0.94f)
            .alpha(if (enabled) 1f else 0.38f)
            .clip(CircleShape)
            .background(bg)
            .border(BorderStroke(1.5.dp, border), CircleShape)
            .toggleable(
                value = selected,
                enabled = enabled,
                interactionSource = interaction,
                indication = LocalIndication.current,
                role = Role.Checkbox,
                onValueChange = { onClick() },
            )
            .clearAndSetSemantics { contentDescription = desc }
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AnimatedVisibility(
            visible = selected,
            enter = expandHorizontally(Motion.snappy()) + scaleIn(Motion.bouncy(), initialScale = 0.3f) + fadeIn(tween(Motion.Short)),
            exit = shrinkHorizontally(tween(Motion.Short)) + scaleOut(tween(Motion.Short)) + fadeOut(tween(Motion.Short)),
        ) {
            Row {
                DrawnCheck(colors.primary, size = 16.dp, strokeWidth = 2.dp, durationMillis = 240)
                Spacer(Modifier.width(6.dp))
            }
        }
        Text(
            tag,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 180.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(tagCountLabel(count), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
    }
}

/** 950 -> "950", 1 234 -> "1.2k", 12 345 -> "12k". */
private fun tagCountLabel(n: Int): String = when {
    n < 1_000 -> n.toString()
    n < 10_000 -> "%.1fk".format(n / 1_000f)
    else -> "${n / 1_000}k"
}

/** What the Tags row of the three-dot menu shows on its right: the tag, or "3 tags" when several are on. */
internal fun tagSummaryText(tags: Set<String>): String? = when (tags.size) {
    0 -> null
    1 -> tags.first()
    else -> "${tags.size} tags"
}