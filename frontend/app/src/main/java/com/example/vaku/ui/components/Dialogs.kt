package com.example.vaku.ui.components

import com.example.vaku.ui.theme.VakuShape
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.unit.Dp
import androidx.compose.material3.OutlinedTextFieldDefaults
import com.example.vaku.ui.theme.Mint
import androidx.compose.ui.window.DialogProperties
import com.example.vaku.ui.theme.DarkPanel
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
import com.example.vaku.domain.model.CustomCollection

// ───────────────────────────── Shared pieces ─────────────────────────────

/** Which surface a dialog sits on. Same card shape, motion and buttons either way. */
enum class DialogTone {
    /** Follows the app theme. */
    Auto,

    /** Dark card with a light rim, for dialogs that open over a photo (viewer, editors) whatever the theme is. */
    Photo,
}

/** Rounded card used by every dialog in the app, so they all look the same. */
@Composable
fun AppDialog(
    onDismiss: () -> Unit,
    tone: DialogTone = DialogTone.Auto,
    properties: DialogProperties = DialogProperties(),
    /** The card fills the window width minus [margin] on each side (forms, calendars) instead of the platform's narrower dialog width. */
    wide: Boolean = false,
    margin: Dp = 20.dp,
    contentPadding: PaddingValues = PaddingValues(24.dp),
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    /** The content scrolls inside the card when it is taller than the screen. */
    scrollable: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shape = VakuShape.Dialog
    val surface = if (tone == DialogTone.Photo) DarkPanel else colors.surfaceContainerHigh
    val rim = if (tone == DialogTone.Photo) Color.White.copy(alpha = 0.12f) else colors.outlineVariant.copy(alpha = 0.5f)
    val scroll = rememberScrollState()
    val windowProperties = if (wide) {
        DialogProperties(
            dismissOnBackPress = properties.dismissOnBackPress,
            dismissOnClickOutside = properties.dismissOnClickOutside,
            usePlatformDefaultWidth = false,
        )
    } else properties
    // The card springs up from 90% while fading in, and the dim behind it fades up with it
    val reduce = rememberReduceMotion()
    val enter = remember { Animatable(if (reduce) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!reduce) enter.animateTo(1f, spring(dampingRatio = 0.75f, stiffness = 420f))
    }
    Dialog(onDismissRequest = onDismiss, properties = windowProperties) {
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
                .padding(horizontal = if (wide) margin else 0.dp)
                .graphicsLayer {
                    val p = enter.value
                    val sc = 0.9f + 0.1f * p
                    scaleX = sc
                    scaleY = sc
                    alpha = (p * 1.6f).coerceIn(0f, 1f)
                }
                .clip(shape)
                .background(surface)
                .border(1.dp, rim, shape)
                .padding(contentPadding)
                .then(if (scrollable) Modifier.verticalScroll(scroll) else Modifier),
            verticalArrangement = verticalArrangement,
            content = content,
        )
    }
}

@Composable
private fun CancelButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tone: DialogTone = DialogTone.Auto,
    label: String = "Cancel",
) {
    val colors = MaterialTheme.colorScheme
    if (tone == DialogTone.Photo) {
        CapsuleButton(label, Color.White.copy(alpha = 0.1f), Color.White, modifier, onClick = onClick)
    } else {
        CapsuleButton(label, colors.onSurface.copy(alpha = 0.08f), colors.onSurface, modifier, onClick = onClick)
    }
}

/** Cancel + a capsule Save/confirm button: the footer of every form dialog. */
@Composable
fun DialogActions(
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    tone: DialogTone = DialogTone.Auto,
    confirmLabel: String = "Save",
    enabled: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    val photo = tone == DialogTone.Photo
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        CancelButton(onCancel, Modifier.weight(1f), tone)
        CapsuleButton(
            confirmLabel,
            if (photo) Mint else colors.primary,
            if (photo) Color.Black else colors.onPrimary,
            Modifier.weight(1f),
            enabled = enabled,
            onClick = onConfirm,
        )
    }
}

/** Text field colours for fields that sit on the dark card of a [DialogTone.Photo] dialog. */
@Composable
fun photoTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Color.White,
    unfocusedTextColor = Color.White,
    cursorColor = Color.White,
    focusedBorderColor = Color.White.copy(alpha = 0.6f),
    unfocusedBorderColor = Color.White.copy(alpha = 0.25f),
)

// ───────────────────────────── Confirm ─────────────────────────────

/**
 * Warning / confirmation card: round icon, title, text and two pill buttons.
 * [destructive] makes the icon and the confirm button red. [tone] = Photo gives the dark card used over photos, with a
 * neutral white icon. [confirmColor]/[confirmTextColor] override the confirm button, [cancelLabel] renames Cancel, and
 * [extra] adds your own content (a toggle, say) under the text.
 */
@Composable
fun ConfirmDialog(
    @DrawableRes iconRes: Int,
    title: String,
    message: String = "",
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = false,
    note: String? = null,
    tone: DialogTone = DialogTone.Auto,
    cancelLabel: String = "Cancel",
    confirmColor: Color? = null,
    confirmTextColor: Color? = null,
    extra: (@Composable () -> Unit)? = null,
    confirmEnabled: Boolean = true,
    points: List<String> = emptyList(),
) {
    val colors = MaterialTheme.colorScheme
    val photo = tone == DialogTone.Photo
    val accent = if (destructive) colors.error else colors.primary
    val onAccent = if (destructive) colors.onError else colors.onPrimary
    val iconTint = if (photo) Color.White else accent
    val iconDisc = if (photo) Color.White.copy(alpha = 0.1f) else accent.copy(alpha = 0.14f)
    val titleColor = if (photo) Color.White else Color.Unspecified
    val bodyColor = if (photo) Color.White.copy(alpha = 0.7f) else colors.onSurfaceVariant

    // Once the card has settled the icon draws a little attention: a quick shake for a destructive action, a soft pop otherwise
    val reduce = rememberReduceMotion()
    val attention = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        if (!reduce) {
            delay(260)
            attention.animateTo(1f, tween(560, easing = LinearEasing))
        }
    }

    AppDialog(onDismiss, tone) {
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
                .background(iconDisc),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(iconRes), null, Modifier.size(24.dp), tint = iconTint)
        }
        Spacer(Modifier.height(16.dp))
        Text(
            title,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
            color = titleColor,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(8.dp))
        if (message.isNotEmpty()) {
            Text(
                message,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyMedium,
                color = bodyColor,
            )
        }
        points.forEach { point ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Text("•", style = MaterialTheme.typography.bodyMedium, color = confirmColor ?: accent)
                Spacer(Modifier.width(10.dp))
                Text(point, style = MaterialTheme.typography.bodyMedium, color = bodyColor)
            }
        }
        if (note != null) {
            Spacer(Modifier.height(10.dp))
            Text(
                note,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyMedium,
                color = if (points.isNotEmpty() && destructive) confirmColor ?: accent else bodyColor,
                fontWeight = if (points.isNotEmpty()) FontWeight.SemiBold else null,
            )
        }
        if (extra != null) {
            Spacer(Modifier.height(16.dp))
            extra()
        }
        Spacer(Modifier.height(24.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CancelButton(onDismiss, Modifier.weight(1f), tone, cancelLabel)
            CapsuleButton(
                confirmLabel, confirmColor ?: accent, confirmTextColor ?: onAccent, Modifier.weight(1f),
                enabled = confirmEnabled, onClick = onConfirm,
            )
        }
    }
}

// ───────────────────────────── Name ─────────────────────────────

@Composable
fun NameDialog(
    title: String,
    confirmLabel: String,
    initial: String = "",
    maxLength: Int = 40,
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
            onValueChange = { name = it.take(maxLength) },
            singleLine = true,
            shape = VakuShape.Control,
            placeholder = { Text("Name") },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(24.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CancelButton(onDismiss, Modifier.weight(1f))
            CapsuleButton(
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
            .clip(VakuShape.Control)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) { content() }
}