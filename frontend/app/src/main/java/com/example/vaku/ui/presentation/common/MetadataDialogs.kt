package com.example.vaku.ui.presentation.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.vaku.R
import com.example.vaku.data.ImageMetadata
import com.example.vaku.data.LocationChange
import com.example.vaku.data.MediaImage
import com.example.vaku.data.MetaEdit
import com.example.vaku.data.MetaInfo

private val DarkPanel = Color(0xFF1C1C1E)
private val Danger = Color(0xFFFF453A)

/** Colours of a dialog card, so the same dialog fits the always-dark viewer and the themed Home screen. */
private data class DialogColors(val panel: Color, val text: Color, val muted: Color, val rim: Color, val chip: Color)

@Composable
private fun dialogColors(dark: Boolean): DialogColors {
    val c = MaterialTheme.colorScheme
    return if (dark) DialogColors(DarkPanel, Color.White, Color.White.copy(alpha = 0.7f), Color.White.copy(alpha = 0.12f), Color.White.copy(alpha = 0.1f))
    else DialogColors(c.surface, c.onSurface, c.onSurfaceVariant, c.outlineVariant, c.onSurface.copy(alpha = 0.08f))
}

// ───────────────────────────── Remove metadata ─────────────────────────────

/**
 * Confirms removing the hidden info (location, camera, dates, ...) from [count] photos. The photo files are changed,
 * so this says plainly that it can't be undone.
 */
@Composable
fun RemoveMetadataDialog(
    count: Int,
    dark: Boolean,
    onConfirm: (keepDate: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = dialogColors(dark)
    var keepDate by remember { mutableStateOf(true) }
    val what = if (count == 1) "this photo" else "$count photos"

    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(colors.panel)
                .border(BorderStroke(1.dp, colors.rim), RoundedCornerShape(28.dp))
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier.size(52.dp).clip(CircleShape).background(colors.chip),
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(R.drawable.rounded_shield_24), null, Modifier.size(24.dp), tint = colors.text)
            }
            Spacer(Modifier.height(16.dp))
            Text(
                "Remove metadata from $what?",
                color = colors.text,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Location, camera details, dates and other hidden info are erased from the file. The picture itself doesn't change.",
                color = colors.muted,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(16.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { keepDate = !keepDate }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(
                    checked = keepDate,
                    onCheckedChange = { keepDate = it },
                    colors = CheckboxDefaults.colors(
                        uncheckedColor = colors.muted,
                        checkedColor = MaterialTheme.colorScheme.primary,
                        checkmarkColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                )
                Column(Modifier.weight(1f)) {
                    Text("Keep the date taken", color = colors.text, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "So the photo stays where it is in your gallery",
                        color = colors.muted,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                "This changes the original file and can't be undone. The way the photo is turned is kept. " +
                        "A Motion Photo's video and HDR data are removed too. Only JPEG and PNG photos can be cleaned. " +
                        "Photos already in your Vaku account stay there and stay in sync.",
                color = colors.muted,
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(24.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PillButton("Cancel", colors.chip, colors.text, Modifier.weight(1f), onDismiss)
                PillButton("Remove", Danger, Color.White, Modifier.weight(1f)) { onConfirm(keepDate) }
            }
        }
    }
}

// ───────────────────────────── Edit info ─────────────────────────────

/**
 * Change a photo's name and location. Both are written into the photo file itself.
 * Location is typed as "latitude, longitude" (for example 12.9716, 77.5946); leave it empty to remove it.
 */
@Composable
fun EditInfoDialog(
    photo: MediaImage,
    editor: MetadataEditor,
    onSave: (MetaEdit) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = dialogColors(dark = true)

    val dot = photo.name.lastIndexOf('.')
    val originalBase = if (dot > 0) photo.name.substring(0, dot) else photo.name
    val extension = if (dot > 0) photo.name.substring(dot) else ""

    var info by remember { mutableStateOf<MetaInfo?>(null) }
    var name by remember { mutableStateOf(originalBase) }
    var coords by remember { mutableStateOf("") }
    var coordsTouched by remember { mutableStateOf(false) }

    LaunchedEffect(photo.id) {
        val loaded = editor.info(photo)
        info = loaded
        if (!coordsTouched && loaded.latitude != null && loaded.longitude != null) {
            coords = ImageMetadata.formatLatLong(loaded.latitude, loaded.longitude)
        }
    }

    val canEditLocation = info?.canEditLocation ?: (extension.lowercase() in listOf(".jpg", ".jpeg"))
    val hadLocation = info?.latitude != null && info?.longitude != null
    val parsed = ImageMetadata.parseLatLong(coords)
    val coordsError = canEditLocation && coords.isNotBlank() && parsed == null
    val nameValid = name.trim().isNotEmpty()

    fun save() {
        val newName = name.trim().takeIf { it.isNotEmpty() && it != originalBase }
        val location: LocationChange? = when {
            !canEditLocation -> null
            coords.isBlank() -> if (hadLocation) LocationChange.Clear else null
            parsed == null -> null
            hadLocation && info?.latitude != null && info?.longitude != null &&
                    ImageMetadata.formatLatLong(info!!.latitude!!, info!!.longitude!!) ==
                    ImageMetadata.formatLatLong(parsed.first, parsed.second) -> null
            else -> LocationChange.Set(parsed.first, parsed.second)
        }
        if (newName == null && location == null) {
            onDismiss()
            return
        }
        onSave(MetaEdit(newBaseName = newName, location = location))
        onDismiss()
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = colors.text,
        unfocusedTextColor = colors.text,
        disabledTextColor = colors.muted,
        cursorColor = colors.text,
        focusedBorderColor = colors.text.copy(alpha = 0.6f),
        unfocusedBorderColor = colors.text.copy(alpha = 0.25f),
        disabledBorderColor = colors.text.copy(alpha = 0.12f),
        focusedLabelColor = colors.muted,
        unfocusedLabelColor = colors.muted,
        disabledLabelColor = colors.muted.copy(alpha = 0.6f),
        errorTextColor = colors.text,
        errorBorderColor = Danger,
        errorLabelColor = Danger,
        errorSupportingTextColor = Danger,
        focusedSupportingTextColor = colors.muted,
        unfocusedSupportingTextColor = colors.muted,
        disabledSupportingTextColor = colors.muted.copy(alpha = 0.6f),
        focusedSuffixColor = colors.muted,
        unfocusedSuffixColor = colors.muted,
    )

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(colors.panel)
                .border(BorderStroke(1.dp, colors.rim), RoundedCornerShape(28.dp))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("Edit info", color = colors.text, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)

            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(100) },
                label = { Text("Name") },
                suffix = if (extension.isNotEmpty()) ({ Text(extension) }) else null,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = fieldColors,
            )

            OutlinedTextField(
                value = coords,
                onValueChange = { coords = it; coordsTouched = true },
                label = { Text("Location (latitude, longitude)") },
                placeholder = { Text("12.9716, 77.5946", color = colors.muted.copy(alpha = 0.5f)) },
                supportingText = {
                    Text(
                        when {
                            !canEditLocation -> "A location can only be added to JPEG photos."
                            coordsError -> "Enter two numbers like 12.9716, 77.5946 (latitude −90 to 90, longitude −180 to 180)."
                            hadLocation -> "Empty it to remove the location from this photo."
                            else -> "Saved inside the photo file."
                        },
                    )
                },
                isError = coordsError,
                enabled = canEditLocation,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = fieldColors,
            )

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("Cancel") }
                TextButton(onClick = ::save, enabled = nameValid && !coordsError) {
                    Text("Save", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

// ───────────────────────────── Restore an interrupted edit ─────────────────────────────

/**
 * An earlier edit was cut short (the app was closed or the phone switched off while a photo was being rewritten),
 * and the photo may be damaged. Vaku kept a copy of the original and offers to put it back.
 */
@Composable
fun RestorePhotoDialog(name: String, onRestore: () -> Unit, onLater: () -> Unit) {
    val colors = dialogColors(dark = false)
    Dialog(onDismissRequest = onLater) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(colors.panel)
                .border(BorderStroke(1.dp, colors.rim), RoundedCornerShape(28.dp))
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                "A photo edit was interrupted",
                color = colors.text,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "\"$name\" may be damaged because the app was closed while it was being changed. " +
                        "Vaku kept a copy of the original. Put it back now?",
                color = colors.muted,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(24.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PillButton("Later", colors.chip, colors.text, Modifier.weight(1f), onLater)
                PillButton("Restore", MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.onPrimary, Modifier.weight(1f), onRestore)
            }
        }
    }
}

// ───────────────────────────── Progress ─────────────────────────────

/** Shown while photos are being rewritten. Can't be dismissed: stopping halfway helps nobody. */
@Composable
fun MetadataProgressDialog(done: Int, total: Int) {
    val colors = dialogColors(dark = true)
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(colors.panel)
                .border(BorderStroke(1.dp, colors.rim), RoundedCornerShape(28.dp))
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (total <= 1) {
                CircularProgressIndicator(Modifier.size(36.dp), color = colors.text, strokeWidth = 3.dp)
            } else {
                LinearProgressIndicator(
                    progress = { (done.toFloat() / total).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = colors.chip,
                )
            }
            Spacer(Modifier.height(16.dp))
            Text(
                if (total <= 1) "Updating photo…" else "Updating ${minOf(done + 1, total)} of $total…",
                color = colors.text,
                style = MaterialTheme.typography.bodyLarge,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "Please keep the app open.",
                color = colors.muted,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun PillButton(text: String, container: Color, content: Color, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .height(48.dp)
            .clip(CircleShape)
            .background(container)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = content, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
    }
}