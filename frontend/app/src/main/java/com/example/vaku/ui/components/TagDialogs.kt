package com.example.vaku.ui.components

import androidx.compose.runtime.Composable
import com.example.vaku.R

/** Shown before anything to do with tags while they are switched off, so the switch never changes by surprise. */
@Composable
fun TagsOffDialog(
    confirmLabel: String,
    onTurnOn: () -> Unit,
    onDismiss: () -> Unit,
    tone: DialogTone = DialogTone.Auto,
) {
    ConfirmDialog(
        iconRes = R.drawable.rounded_tag_24,
        title = "Tags are turned off",
        message = "Turn on tags to label your photos and find them later.",
        note = "You can also switch Tags on or off any time in Profile.",
        confirmLabel = confirmLabel,
        cancelLabel = "Not now",
        tone = tone,
        onConfirm = onTurnOn,
        onDismiss = onDismiss,
    )
}

/** Shown when the person opens Tags but no photo has one yet. */
@Composable
fun NoTagsDialog(onDismiss: () -> Unit) {
    ConfirmDialog(
        iconRes = R.drawable.rounded_tag_24,
        title = "No tags yet",
        message = "To add your first tag:\n\n" +
                "1. Press and hold a photo to select it. You can select more than one.\n" +
                "2. Tap ⋮ at the top and choose Add tag.\n" +
                "3. Type a name and tap the check button.",
        confirmLabel = "Got it",
        cancelLabel = "Close",
        onConfirm = onDismiss,
        onDismiss = onDismiss,
    )
}

/** Shown while the account's tags are still on their way to this phone. */
@Composable
fun TagsLoadingDialog(failed: Boolean, onDismiss: () -> Unit) {
    ConfirmDialog(
        iconRes = R.drawable.rounded_tag_24,
        title = if (failed) "Couldn't load your tags" else "Getting your tags",
        message = if (failed) "Check your internet connection. Vaku will keep trying."
        else "Your saved tags are still loading. They will open here when ready.",
        confirmLabel = "OK",
        cancelLabel = "Close",
        onConfirm = onDismiss,
        onDismiss = onDismiss,
    )
}