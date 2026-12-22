package com.example.vaku.ui.components

import androidx.compose.foundation.shape.CircleShape
import com.example.vaku.ui.theme.VakuShape
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * The bottom sheet every small sheet in the app is built on: opens fully (no half-open state), sits on the surface
 * colour, pads its content and keeps it clear of the navigation bar.
 *
 * [content] gets `closeThen(action)`: slides the sheet away, reports [onDismiss], then runs [action]. Use `closeThen {}`
 * for a plain close.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VakuSheet(
    onDismiss: () -> Unit,
    horizontalPadding: Dp = 20.dp,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    content: @Composable ColumnScope.(closeThen: (() -> Unit) -> Unit) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val closeThen: (() -> Unit) -> Unit = { action ->
        scope.launch { sheetState.hide() }.invokeOnCompletion {
            onDismiss()
            action()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPadding)
                .padding(bottom = 16.dp)
                .navigationBarsPadding(),
            horizontalAlignment = horizontalAlignment,
        ) {
            content(this, closeThen)
        }
    }
}

/**
 * A "pick one or more" filter sheet (Rating, Tags): a title with a Clear button that appears once something is picked,
 * your [content], and a big button that tells you the result before you leave: "Show 24 photos".
 * The filter itself applies as the person taps; the sheet only reports the picks through [onClear] and [content].
 *
 * [buttonStagger] is the entrance order of the big button, after however many staggered pieces [content] has.
 */
@Composable
fun FilterSheet(
    title: String,
    hasSelection: Boolean,
    resultCount: Int,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
    buttonStagger: Int,
    content: @Composable ColumnScope.() -> Unit,
) {
    val haptics = LocalHapticFeedback.current

    VakuSheet(onDismiss) { closeThen ->
        // Header: title + Clear (only when there is something to clear)
        Row(Modifier.fillMaxWidth().staggerIn(0), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleLarge)
                Text(
                    "Pick one or more",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            AnimatedVisibility(visible = hasSelection, enter = fadeIn(tween(150)), exit = fadeOut(tween(150))) {
                TextButton(onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClear()
                },
                shape = CircleShape,
                ) { Text("Clear") }
            }
        }

        content()

        Spacer(Modifier.height(20.dp))

        // The result, before you leave
        val label = when {
            !hasSelection -> "Done"
            resultCount == 0 -> "No photos match"
            resultCount == 1 -> "Show 1 photo"
            else -> "Show %,d photos".format(resultCount)
        }
        Button(
            onClick = { closeThen {} },
            modifier = Modifier.fillMaxWidth().height(52.dp).staggerIn(buttonStagger),
            shape = CircleShape,
        ) { Text(label, fontWeight = FontWeight.SemiBold) }
    }
}
