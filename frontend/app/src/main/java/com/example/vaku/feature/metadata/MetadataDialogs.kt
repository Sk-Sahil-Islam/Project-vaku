package com.example.vaku.feature.metadata

import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalFocusManager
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TimeInput
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.mutableLongStateOf
import java.util.Calendar
import java.util.TimeZone
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.delay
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
import com.example.vaku.feature.metadata.ImageMetadata
import com.example.vaku.domain.model.LocationChange
import com.example.vaku.domain.model.MediaImage
import com.example.vaku.domain.model.MetaEdit
import com.example.vaku.domain.model.MetaInfo
import com.example.vaku.data.repository.PlaceSearch
import com.example.vaku.data.repository.PlaceSuggestion
import com.example.vaku.ui.components.Motion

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

/** Which part of a photo's info the Edit info dialog changes. Each is its own entry in the three-dot menu. */
enum class EditInfoSection(val title: String) { Rename("Rename"), DateTime("Date & Time"), Location("Location") }

/**
 * Changes ONE part of a photo's info: its name, its date & time, or its location ([section]). The three-dot menus
 * list the three as "Edit info >" and open this for the one that was tapped. Nothing is written until "Save".
 * The name and date are written to the photo; the date is also written into JPEG files so other apps agree.
 * The location is found by typing a place ("Gateway of India") and picking it from the suggestions; coordinates such
 * as "12.9716, 77.5946" are still accepted. Clear the field to remove the location.
 */
@Composable
fun EditInfoDialog(
    photo: MediaImage,
    editor: MetadataEditor,
    section: EditInfoSection,
    onSave: (MetaEdit) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = dialogColors(dark = true)
    val context = LocalContext.current
    val places = remember { PlaceSearch(context) }

    val dot = photo.name.lastIndexOf('.')
    val originalBase = if (dot > 0) photo.name.substring(0, dot) else photo.name
    val extension = if (dot > 0) photo.name.substring(dot) else ""

    var info by remember { mutableStateOf<MetaInfo?>(null) }
    var name by remember { mutableStateOf(originalBase) }

    // Whole seconds, like the photo file keeps them
    val initialTaken = remember(photo.id) {
        (if (photo.takenAt > 0) photo.takenAt else System.currentTimeMillis()) / 1000 * 1000
    }
    var takenAt by remember { mutableLongStateOf(initialTaken) }
    val dateChanged = takenAt / 1000 != initialTaken / 1000

    var place by remember { mutableStateOf("") }                              // what the location field shows
    var chosen by remember { mutableStateOf<PlaceSuggestion?>(null) }          // the place the field stands for
    var placeTouched by remember { mutableStateOf(false) }
    var suggestions by remember { mutableStateOf<List<PlaceSuggestion>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var searchMessage by remember { mutableStateOf<String?>(null) }
    var showMap by remember { mutableStateOf(false) }

    LaunchedEffect(photo.id) {
        val loaded = editor.info(photo)
        info = loaded
        val lat = loaded.latitude
        val lon = loaded.longitude
        if (section == EditInfoSection.Location && !placeTouched && lat != null && lon != null) {
            // Show the numbers straight away, then swap in the place's name once it is looked up
            val coordinates = PlaceSuggestion(ImageMetadata.formatLatLong(lat, lon), "", lat, lon)
            place = coordinates.label
            chosen = coordinates
            val found = places.nameFor(lat, lon)
            if (!placeTouched && found != null) {
                val named = PlaceSuggestion(found, "", lat, lon)
                place = named.label
                chosen = named
            }
        }
    }

    val canEditLocation = info?.canEditLocation ?: (extension.lowercase() in listOf(".jpg", ".jpeg"))
    val hadLocation = info?.latitude != null && info?.longitude != null

    // Where the field points: a picked place, or coordinates typed by hand
    val typedCoordinates = if (chosen == null) ImageMetadata.parseLatLong(place) else null
    val target: Pair<Double, Double>? = chosen?.let { it.latitude to it.longitude } ?: typedCoordinates
    val unresolved = canEditLocation && place.isNotBlank() && target == null
    val nameValid = name.trim().isNotEmpty()

    // Search as the person types: wait for a short pause, then ask
    LaunchedEffect(place, chosen, canEditLocation) {
        suggestions = emptyList()
        searchMessage = null
        searching = false
        val query = place.trim()
        if (!canEditLocation || chosen != null || query.length < 3 || ImageMetadata.parseLatLong(query) != null) return@LaunchedEffect
        delay(450)
        searching = true
        val result = places.search(query)
        suggestions = result.places
        searchMessage = when {
            result.failed -> "Couldn't search for places. Check your connection."
            result.places.isEmpty() -> "No places found. Try a different spelling or add the city."
            else -> null
        }
        searching = false
    }

    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    fun pick(suggestion: PlaceSuggestion) {
        chosen = suggestion
        place = suggestion.label
        placeTouched = true
        // Choosing from the list ends the search: the field gives up focus and the keyboard closes
        keyboard?.hide()
        focusManager.clearFocus(force = true)
    }

    if (showMap) {
        // Open where the photo already points; failing that, on the first suggestion
        val firstGuess = target ?: suggestions.firstOrNull()?.let { it.latitude to it.longitude }
        LocationMapPickerDialog(
            startLatitude = firstGuess?.first,
            startLongitude = firstGuess?.second,
            places = places,
            onPick = { picked -> pick(picked); showMap = false },
            onDismiss = { showMap = false },
        )
    }

    fun save() {
        // Only the part that was opened can change
        val newName = name.trim().takeIf { section == EditInfoSection.Rename && it.isNotEmpty() && it != originalBase }
        val location: LocationChange? = when {
            section != EditInfoSection.Location || !canEditLocation -> null
            place.isBlank() -> if (hadLocation) LocationChange.Clear else null
            target == null -> null
            hadLocation && info?.latitude != null && info?.longitude != null &&
                    ImageMetadata.formatLatLong(info!!.latitude!!, info!!.longitude!!) ==
                    ImageMetadata.formatLatLong(target.first, target.second) -> null
            else -> LocationChange.Set(target.first, target.second)
        }
        val newTaken = takenAt.takeIf { section == EditInfoSection.DateTime && dateChanged }
        if (newName == null && location == null && newTaken == null) {
            onDismiss()
            return
        }
        onSave(MetaEdit(newBaseName = newName, location = location, takenAt = newTaken))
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

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(colors.panel)
                .border(BorderStroke(1.dp, colors.rim), RoundedCornerShape(28.dp))
                .padding(20.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(section.title, color = colors.text, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)

            when (section) {
                EditInfoSection.Rename -> Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it.take(100) },
                        label = { Text("Name") },
                        suffix = if (extension.isNotEmpty()) ({ Text(extension) }) else null,
                        singleLine = true,
                        isError = !nameValid,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = fieldColors,
                    )
                }

                EditInfoSection.DateTime -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        formatTaken(takenAt),
                        color = colors.text,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium,
                    )
                    DateTimeEditor(colors = colors, takenAt = takenAt, onChange = { takenAt = it })
                    Text(
                        if (info?.canEditLocation == false) "Moves the photo in your gallery."
                        else "Moves the photo in your gallery and is saved inside the photo file.",
                        color = colors.muted,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }

                EditInfoSection.Location -> Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    OutlinedTextField(
                        value = place,
                        onValueChange = { v ->
                            place = v.take(120)
                            placeTouched = true
                            // typing again after picking a place means "something else"
                            if (chosen != null && v != chosen?.label) chosen = null
                        },
                        label = { Text("Location") },
                        placeholder = { Text("Search for a place", color = colors.muted.copy(alpha = 0.5f)) },
                        leadingIcon = {
                            Icon(painterResource(R.drawable.rounded_location_on_24), null, Modifier.size(20.dp), tint = colors.muted)
                        },
                        trailingIcon = if (place.isNotEmpty() && canEditLocation) ({
                            IconButton(onClick = { place = ""; chosen = null; placeTouched = true }) {
                                Icon(painterResource(R.drawable.rounded_close_24), "Clear location", Modifier.size(20.dp), tint = colors.muted)
                            }
                        }) else null,
                        supportingText = {
                            Text(
                                when {
                                    !canEditLocation -> "A location can only be added to JPEG photos."
                                    unresolved -> "Pick a place from the list, or clear the field."
                                    place.isBlank() && hadLocation -> "The location will be removed from this photo."
                                    typedCoordinates != null -> "These coordinates will be saved inside the photo file."
                                    hadLocation -> "Clear the field to remove the location."
                                    else -> "Saved inside the photo file. Place names are looked up online."
                                },
                            )
                        },
                        isError = unresolved && !searching && suggestions.isEmpty() && searchMessage != null,
                        enabled = canEditLocation,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Done),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = fieldColors,
                    )

                    if (searching) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            CircularProgressIndicator(Modifier.size(16.dp), color = colors.muted, strokeWidth = 2.dp)
                            Text("Searching…", color = colors.muted, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    if (suggestions.isNotEmpty()) {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(colors.chip),
                        ) {
                            suggestions.forEach { suggestion ->
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .clickable { pick(suggestion) }
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Icon(painterResource(R.drawable.rounded_location_on_24), null, Modifier.size(20.dp), tint = colors.muted)
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            suggestion.title, color = colors.text, fontWeight = FontWeight.Medium,
                                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                                            style = MaterialTheme.typography.bodyLarge,
                                        )
                                        if (suggestion.subtitle.isNotBlank()) {
                                            Text(
                                                suggestion.subtitle, color = colors.muted,
                                                maxLines = 2, overflow = TextOverflow.Ellipsis,
                                                style = MaterialTheme.typography.bodySmall,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    searchMessage?.let {
                        Text(it, color = colors.muted, style = MaterialTheme.typography.bodyMedium)
                    }

                    if (canEditLocation) {
                        Row(
                            Modifier
                                .clip(RoundedCornerShape(50))
                                .background(colors.chip)
                                .clickable { showMap = true }
                                .padding(horizontal = 14.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(painterResource(R.drawable.rounded_push_pin_24), null, Modifier.size(18.dp), tint = colors.text)
                            Text("Choose on map", color = colors.text, fontWeight = FontWeight.Medium, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("Cancel") }
                TextButton(
                    onClick = ::save,
                    enabled = when (section) {
                        EditInfoSection.Rename -> nameValid
                        EditInfoSection.Location -> !unresolved
                        EditInfoSection.DateTime -> true
                    },
                ) {
                    Text("Save", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

private fun formatTaken(millis: Long): String =
    java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT).format(java.util.Date(millis))

/** A calendar for the day and a two-box field for the time, always in the phone's own time zone. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateTimeEditor(colors: DialogColors, takenAt: Long, onChange: (Long) -> Unit) {
    val context = LocalContext.current
    val local = remember { Calendar.getInstance().apply { timeInMillis = takenAt } }
    val thisYear = remember { Calendar.getInstance().get(Calendar.YEAR) }

    // The date picker counts days as UTC midnights, so convert the local day to one (and back below)
    val dateState = rememberDatePickerState(
        initialSelectedDateMillis = remember {
            Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                clear()
                set(local.get(Calendar.YEAR), local.get(Calendar.MONTH), local.get(Calendar.DAY_OF_MONTH))
            }.timeInMillis
        },
        yearRange = 1970..maxOf(thisYear, local.get(Calendar.YEAR)),
    )
    val timeState = rememberTimePickerState(
        initialHour = local.get(Calendar.HOUR_OF_DAY),
        initialMinute = local.get(Calendar.MINUTE),
        is24Hour = android.text.format.DateFormat.is24HourFormat(context),
    )

    LaunchedEffect(dateState.selectedDateMillis, timeState.hour, timeState.minute) {
        val day = dateState.selectedDateMillis ?: return@LaunchedEffect
        val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = day }
        val picked = Calendar.getInstance().apply {
            clear()
            set(utc.get(Calendar.YEAR), utc.get(Calendar.MONTH), utc.get(Calendar.DAY_OF_MONTH), timeState.hour, timeState.minute, 0)
        }.timeInMillis
        // Opening the page must not count as a change (the photo's own seconds would be lost)
        if (picked / 60_000 != takenAt / 60_000) onChange(picked)
    }

    val base = MaterialTheme.colorScheme
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = base.primary,
            onPrimary = base.onPrimary,
            primaryContainer = base.primary.copy(alpha = 0.35f),
            onPrimaryContainer = Color.White,
            surface = DarkPanel,
            onSurface = Color.White,
            onSurfaceVariant = Color.White.copy(alpha = 0.7f),
            surfaceContainerHigh = Color.White.copy(alpha = 0.10f),
            surfaceContainerHighest = Color.White.copy(alpha = 0.12f),
            outline = Color.White.copy(alpha = 0.35f),
            outlineVariant = Color.White.copy(alpha = 0.15f),
        ),
        typography = MaterialTheme.typography,
        shapes = MaterialTheme.shapes,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            DatePicker(
                state = dateState,
                title = null,
                headline = null,
                showModeToggle = false,
                colors = DatePickerDefaults.colors(containerColor = Color.Transparent),
            )
            Text("Time", color = colors.muted, style = MaterialTheme.typography.labelLarge)
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { TimeInput(state = timeState) }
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