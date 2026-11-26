package com.example.vaku.ui.presentation.common

import kotlin.math.sin
import kotlin.math.PI
import kotlinx.coroutines.delay
import android.view.WindowManager
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.LocalIndication
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Animatable
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.vaku.R
import com.example.vaku.data.CustomCollection

// ───────────────────────────── Shared pieces ─────────────────────────────

/** Rounded card used by every dialog in the app, so they all look the same. */
@Composable
private fun AppDialog(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(28.dp)
    // The card springs up from 90% while fading in, and the dim behind it fades up with it
    val reduce = rememberReduceMotion()
    val enter = remember { Animatable(if (reduce) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!reduce) enter.animateTo(1f, spring(dampingRatio = 0.75f, stiffness = 420f))
    }
    Dialog(onDismissRequest = onDismiss) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        LaunchedEffect(window) {
            window?.let { w ->
                w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                snapshotFlow { enter.value }.collect { w.setDimAmount(0.5f * it.coerceIn(0f, 1f)) }
            }
        }
        Column(
            Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    val p = enter.value
                    val sc = 0.9f + 0.1f * p
                    scaleX = sc
                    scaleY = sc
                    alpha = (p * 1.6f).coerceIn(0f, 1f)
                }
                .clip(shape)
                .background(colors.surfaceContainerHigh)
                .border(1.dp, colors.outlineVariant.copy(alpha = 0.5f), shape)
                .padding(24.dp),
            content = content,
        )
    }
}

@Composable
private fun DialogButton(
    text: String,
    onClick: () -> Unit,
    container: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier
            .height(48.dp)
            .pressScale(interaction)
            .clip(CircleShape)
            .background(if (enabled) container else container.copy(alpha = 0.4f))
            .clickable(interactionSource = interaction, indication = LocalIndication.current, enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = if (enabled) contentColor else contentColor.copy(alpha = 0.6f),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun CancelButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    DialogButton("Cancel", onClick, colors.onSurface.copy(alpha = 0.08f), colors.onSurface, modifier)
}

// ───────────────────────────── Confirm ─────────────────────────────

/**
 * Warning / confirmation card: round icon, title, text and two pill buttons.
 * [destructive] makes the icon and the confirm button red.
 */
@Composable
fun ConfirmDialog(
    @DrawableRes iconRes: Int,
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = false,
    note: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    val accent = if (destructive) colors.error else colors.primary
    val onAccent = if (destructive) colors.onError else colors.onPrimary

    // Once the card has settled the icon draws a little attention: a quick shake for a destructive action, a soft pop otherwise
    val reduce = rememberReduceMotion()
    val attention = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        if (!reduce) {
            delay(260)
            attention.animateTo(1f, tween(560, easing = LinearEasing))
        }
    }

    AppDialog(onDismiss) {
        Box(
            Modifier
                .align(Alignment.CenterHorizontally)
                .size(52.dp)
                .graphicsLayer {
                    val t = attention.value
                    if (destructive) rotationZ = sin(t * PI.toFloat() * 4f) * (1f - t) * 14f
                    val pop = 1f + 0.12f * sin(t * PI.toFloat())
                    scaleX = pop
                    scaleY = pop
                }
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(iconRes), null, Modifier.size(24.dp), tint = accent)
        }
        Spacer(Modifier.height(16.dp))
        Text(
            title,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            message,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
        )
        if (note != null) {
            Spacer(Modifier.height(10.dp))
            Text(
                note,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(24.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CancelButton(onDismiss, Modifier.weight(1f))
            DialogButton(confirmLabel, onConfirm, accent, onAccent, Modifier.weight(1f))
        }
    }
}

// ───────────────────────────── Name ─────────────────────────────

@Composable
fun NameDialog(
    title: String,
    confirmLabel: String,
    initial: String = "",
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    var name by remember { mutableStateOf(initial) }

    AppDialog(onDismiss) {
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.take(40) },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            placeholder = { Text("Name") },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(24.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CancelButton(onDismiss, Modifier.weight(1f))
            DialogButton(
                text = confirmLabel,
                onClick = { onConfirm(name) },
                container = colors.primary,
                contentColor = colors.onPrimary,
                modifier = Modifier.weight(1f),
                enabled = name.isNotBlank(),
            )
        }
    }
}

// ───────────────────────────── Add to collection ─────────────────────────────

@Composable
fun AddToCollectionDialog(
    collections: List<CustomCollection>,
    onPick: (CustomCollection) -> Unit,
    onNew: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme

    AppDialog(onDismiss) {
        Text("Add to collection", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Text(
            if (collections.isEmpty()) "You don't have any collections yet." else "Pick a collection or start a new one.",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))

        Column(
            Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            // New collection
            CollectionRow(onClick = onNew) {
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(colors.primary.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) { Icon(painterResource(R.drawable.rounded_add_24), null, Modifier.size(20.dp), tint = colors.primary) }
                Spacer(Modifier.width(12.dp))
                Text(
                    "New collection",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.primary,
                )
            }

            collections.forEach { c ->
                CollectionRow(onClick = { onPick(c) }) {
                    Box(
                        Modifier.size(40.dp).clip(CircleShape).background(colors.onSurface.copy(alpha = 0.08f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            c.name.trim().take(1).uppercase(),
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.onSurface,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(c.name, maxLines = 1, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }

        Spacer(Modifier.height(20.dp))
        CancelButton(onDismiss, Modifier.fillMaxWidth())
    }
}

@Composable
private fun CollectionRow(onClick: () -> Unit, content: @Composable () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) { content() }
}