package com.example.vaku.ui.components

import com.example.vaku.ui.theme.VakuShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The one card surface of the app: rounded, softly filled, with a thin outline. Info cards, smart-list tiles, the
 * "allow location" prompt and the how-it-works steps all use it, so they match.
 *
 * Give [onClick] for a card that is one big button. For long-press or other gestures, add them to [modifier]: the
 * card clips to its shape first, so a ripple added there stays inside the rounded corners.
 */
@Composable
fun VakuCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val shape = VakuShape.Card
    val color = MaterialTheme.colorScheme.surfaceContainer
    val border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
    val outer = Modifier.fillMaxWidth().clip(shape).then(modifier)
    if (onClick != null) {
        Surface(onClick = onClick, shape = shape, color = color, border = border, modifier = outer, content = content)
    } else {
        Surface(shape = shape, color = color, border = border, modifier = outer, content = content)
    }
}

/**
 * One card holding a list of rows (Profile settings, the Collections utility albums). Put [GroupedDivider]
 * between rows, inset to line up with where the row's text starts.
 */
@Composable
fun GroupedCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    VakuCard(modifier) { Column(content = content) }
}

@Composable
fun GroupedDivider(startInset: Dp, endInset: Dp = 0.dp) {
    HorizontalDivider(
        Modifier.padding(start = startInset, end = endInset),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
    )
}
