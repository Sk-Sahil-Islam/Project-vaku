package com.example.vaku.feature.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.vaku.R
import com.example.vaku.core.util.MAX_TAG_LENGTH
import com.example.vaku.ui.components.ConfirmDialog
import com.example.vaku.ui.components.EmptyArt
import com.example.vaku.ui.components.EmptyArtCanvas

/**
 * All the tags in one place, like the iPhone's keywords list: how many photos use each one, rename (merges with an
 * existing tag of that name) and delete (removes the tag from every photo; the photos stay).
 */
@Composable
fun ManageTagsDialog(
    tags: List<Pair<String, Int>>,
    onRename: (old: String, new: String) -> Unit,
    onDelete: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    var renaming by remember { mutableStateOf<String?>(null) }
    var deleting by remember { mutableStateOf<Pair<String, Int>?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tags", fontWeight = FontWeight.SemiBold) },
        text = {
            if (tags.isEmpty()) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    EmptyArtCanvas(EmptyArt.Tags, width = 150.dp)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "No tags yet. Open a photo, tap Info and choose Add Tags. Tags you add can be searched.",
                        color = colors.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                LazyColumn(Modifier.heightIn(max = 380.dp)) {
                    items(tags, key = { it.first.lowercase() }) { (tag, count) ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                                Text(tag, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                                Text(
                                    if (count == 1) "1 photo" else "$count photos",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant,
                                )
                            }
                            TagAction(R.drawable.rounded_rename_24, "Rename $tag", colors.primary) { renaming = tag }
                            Spacer(Modifier.width(8.dp))
                            TagAction(R.drawable.rounded_delete_24, "Delete $tag", colors.error) { deleting = tag to count }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )

    renaming?.let { old ->
        var text by remember(old) { mutableStateOf(old) }
        val done = { onRename(old, text); renaming = null }
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text("Rename tag") },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(MAX_TAG_LENGTH) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { done() }),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = done, enabled = text.isNotBlank()) { Text("Rename", fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("Cancel") } },
        )
    }

    deleting?.let { (tag, count) ->
        ConfirmDialog(
            iconRes = R.drawable.rounded_delete_24,
            title = "Delete \"$tag\"?",
            message = "This removes the tag from ${if (count == 1) "1 photo" else "$count photos"}. The photos themselves are not deleted.",
            confirmLabel = "Delete tag",
            destructive = true,
            onConfirm = { onDelete(tag); deleting = null },
            onDismiss = { deleting = null },
        )
    }
}

/** Small tinted tile with one icon: the same treatment as the icons on the profile screen's rows. */
@Composable
private fun TagAction(iconRes: Int, description: String, accent: Color, onClick: () -> Unit) {
    Box(
        Modifier
            .size(38.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(accent.copy(alpha = 0.12f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(iconRes), description, Modifier.size(20.dp), tint = accent)
    }
}