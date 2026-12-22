package com.example.vaku.ui.selection

import com.example.vaku.ui.components.TagsOffDialog
import com.example.vaku.ui.theme.StarGold
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.vaku.R
import com.example.vaku.core.util.cleanTags
import com.example.vaku.domain.model.MediaImage
import com.example.vaku.domain.model.MetaEdit
import com.example.vaku.domain.model.StripOptions
import com.example.vaku.feature.metadata.EditInfoDialog
import com.example.vaku.feature.metadata.EditInfoSection
import com.example.vaku.feature.metadata.MetadataEditor
import com.example.vaku.feature.metadata.RemoveMetadataDialog
import com.example.vaku.feature.viewer.TagEditorDialog
import com.example.vaku.feature.viewer.ViewerRatingViewModel
import com.example.vaku.feature.viewer.WallpaperEditor
import com.example.vaku.ui.components.GlassIconButton


/**
 * The three-dot menu shown in the header while photos are selected. It has the same options as the photo viewer's
 * menu, applied to the selected [photos]: Add to…, Upload, Add tag, Remove metadata, Rating, Hide. Copy, Set as wallpaper and
 * Edit info only make sense for ONE photo, so they appear only when exactly one is selected.
 *
 * Screen-specific entries (Remove from collection, Unfavorite …) go in [extra]. Pass null for [onAddTo], [onHide] or
 * [onUpload] to leave an entry out.
 */
@Composable
fun SelectionMenu(
    photos: List<MediaImage>,
    isDark: Boolean,
    onMessage: (String) -> Unit,
    onAddTo: (() -> Unit)?,
    onHide: (() -> Unit)?,
    // Created by the SCREEN, not here: this menu disappears when the selection is cleared, but the edit must go on
    metadata: MetadataEditor,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    onUpload: (() -> Unit)? = null,
    uploadEnabled: Boolean = true,
    onMetadataDone: () -> Unit = {},
    extra: (@Composable ColumnScope.(close: () -> Unit) -> Unit)? = null,
    ratingViewModel: ViewerRatingViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    var open by remember { mutableStateOf(false) }
    var ratingOpen by remember { mutableStateOf(false) }
    var editOpen by remember { mutableStateOf(false) }                    // "Edit info >" expanded in the menu
    LaunchedEffect(open) { if (!open) { ratingOpen = false; editOpen = false } }
    var showWallpaper by remember { mutableStateOf(false) }
    var editSection by remember { mutableStateOf<EditInfoSection?>(null) }  // the Edit info dialog that is open
    var showStrip by remember { mutableStateOf(false) }
    var showTags by remember { mutableStateOf(false) }
    var askTagsOn by remember { mutableStateOf(false) }

    val ratingsEnabled by ratingViewModel.enabled.collectAsStateWithLifecycle()
    val ratings by ratingViewModel.ratings.collectAsStateWithLifecycle()
    val tagsEnabled by ratingViewModel.tagsEnabled.collectAsStateWithLifecycle()
    val tags by ratingViewModel.tags.collectAsStateWithLifecycle()
    val tagSuggestions by ratingViewModel.allTags.collectAsStateWithLifecycle()

    val single = photos.singleOrNull()
    val colors = MaterialTheme.colorScheme
    val close = { open = false }

    Box(modifier) {
        GlassIconButton(
            icon = R.drawable.rounded_more_vert_24,
            contentDescription = "More",
            isDark = isDark,
            onClick = { open = true },
            size = size,
            iconAlpha = 1f,
        )
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            modifier = Modifier.widthIn(min = 220.dp),   // wide enough that labels like "Remove metadata" never feel cramped
        ) {
            if (onAddTo != null) {
                SelMenuItem("Add to…", R.drawable.rounded_add_24) { close(); onAddTo() }
            }
            if (onUpload != null) {
                SelMenuItem(if (uploadEnabled) "Add to Vaku Search" else "Checking…", R.drawable.rounded_vaku_search_24, enabled = uploadEnabled) {
                    close(); onUpload()
                }
            }
            if (single != null) {
                SelMenuItem("Copy", R.drawable.rounded_content_copy_24) {
                    close()
                    onMessage(if (copyPhoto(context, single)) "Photo copied" else "Couldn't copy this photo")
                }
                SelMenuItem("Set as wallpaper", R.drawable.rounded_wallpaper_24) { close(); showWallpaper = true }
                // "Edit info >" opens right here in the menu with Rename / Date & Time / Location
                val editArrow by animateFloatAsState(if (editOpen) 90f else 0f, tween(200), label = "editArrow")
                DropdownMenuItem(
                    text = { Text("Edit info") },
                    leadingIcon = { Icon(painterResource(R.drawable.rounded_edit_24), null, Modifier.size(20.dp), tint = colors.onSurface.copy(alpha = 0.8f)) },
                    trailingIcon = {
                        Icon(
                            painterResource(R.drawable.outline_chevron_right_24),
                            if (editOpen) "Hide edit options" else "Show edit options",
                            Modifier.size(20.dp).rotate(editArrow),
                            tint = colors.onSurface.copy(alpha = 0.8f),
                        )
                    },
                    onClick = { editOpen = !editOpen },
                )
                AnimatedVisibility(visible = editOpen, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                    Column {
                        EditInfoSection.entries.forEach { section ->
                            DropdownMenuItem(
                                modifier = Modifier.padding(start = 16.dp),
                                text = { Text(section.title) },
                                leadingIcon = { Icon(painterResource(editSectionIcon(section)), null, Modifier.size(20.dp), tint = colors.onSurface.copy(alpha = 0.8f)) },
                                onClick = { close(); editSection = section },
                            )
                        }
                    }
                }
            }
            // Always listed: while Tags is off it explains that first
            SelMenuItem("Add tag", R.drawable.rounded_tag_24) {
                close()
                if (tagsEnabled) showTags = true else askTagsOn = true
            }
            // Only while switched on in Profile > Metadata removal
            if (metadata.removalEnabled) {
                SelMenuItem("Remove metadata", R.drawable.rounded_shield_24) { close(); showStrip = true }
            }
            // Only while switched on in Profile > Star ratings
            if (ratingsEnabled) {
                val common = photos.map { ratings[it.id] ?: 0 }.distinct().singleOrNull() ?: 0
                DropdownMenuItem(
                    text = { Text(if (common > 0) "Rating" else "Set Rating") },
                    leadingIcon = { Icon(painterResource(R.drawable.rounded_star_24), null, Modifier.size(20.dp), tint = colors.onSurface.copy(alpha = 0.8f)) },
                    trailingIcon = {
                        Icon(
                            painterResource(R.drawable.outline_chevron_right_24), null,
                            Modifier.size(20.dp).then(if (ratingOpen) Modifier.androidRotate(90f) else Modifier),
                            tint = colors.onSurface.copy(alpha = 0.8f),
                        )
                    },
                    onClick = { ratingOpen = !ratingOpen },
                )
                AnimatedVisibility(visible = ratingOpen, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        for (star in 1..5) {
                            IconButton(
                                onClick = {
                                    // Set this rating on every selected photo; if they all have it already, clear it
                                    val allHave = photos.all { (ratings[it.id] ?: 0) == star }
                                    photos.forEach { p ->
                                        if (allHave || (ratings[p.id] ?: 0) != star) ratingViewModel.rate(p.id, star)
                                    }
                                    close()
                                },
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(
                                    painterResource(R.drawable.rounded_star_24),
                                    if (star == 1) "Rate 1 star" else "Rate $star stars",
                                    Modifier.size(24.dp),
                                    tint = if (star <= common) StarGold else colors.onSurface.copy(alpha = 0.3f),
                                )
                            }
                        }
                    }
                }
            }
            if (onHide != null) {
                SelMenuItem("Hide", R.drawable.rounded_visibility_off_24) { close(); onHide() }
            }
            extra?.invoke(this, close)
        }
    }

    if (showWallpaper && single != null) {
        WallpaperEditor(photo = single, onDismiss = { showWallpaper = false }, onResult = onMessage)
    }
    val openSection = editSection
    if (openSection != null && single != null) {
        EditInfoDialog(
            photo = single,
            editor = metadata,
            section = openSection,
            onSave = { metadata.run(listOf(single), it) },
            onDismiss = { editSection = null },
        )
    }
    if (askTagsOn) {
        TagsOffDialog(
            confirmLabel = "Turn on and add tag",
            onTurnOn = { askTagsOn = false; ratingViewModel.enableTags(); showTags = true },
            onDismiss = { askTagsOn = false },
        )
    }
    if (showTags && photos.isNotEmpty()) {
        // One photo: edit its tags. Several: only add, so each photo keeps the tags it already has
        TagEditorDialog(
            initial = single?.let { tags[it.id] }.orEmpty(),
            suggestions = tagSuggestions,
            title = if (single != null) "Tags" else "Add tags",
            subtitle = if (single != null) null else "Added to all ${photos.size} selected photos",
            onSave = { saved ->
                if (single != null) {
                    ratingViewModel.setTags(single.id, saved)
                    if (cleanTags(saved) != tags[single.id].orEmpty()) onMessage("Tags saved")
                } else if (saved.isNotEmpty()) {
                    ratingViewModel.addTags(photos.map { it.id }, saved)
                    onMessage("Tags added to ${photos.size} photos")
                }
            },
            onDismiss = { showTags = false },
        )
    }
    if (showStrip) {
        RemoveMetadataDialog(
            count = photos.size,
            dark = isDark,
            onConfirm = {
                showStrip = false
                metadata.run(photos, MetaEdit(strip = StripOptions()))
                onMetadataDone()
            },
            onDismiss = { showStrip = false },
        )
    }
}

@Composable
private fun SelMenuItem(text: String, @DrawableRes iconRes: Int, enabled: Boolean = true, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    DropdownMenuItem(
        text = { Text(text) },
        leadingIcon = { Icon(painterResource(iconRes), null, Modifier.size(20.dp), tint = colors.onSurface.copy(alpha = 0.8f)) },
        enabled = enabled,
        onClick = onClick,
    )
}

/** The icon shown next to each Edit info option. */
@DrawableRes
internal fun editSectionIcon(section: EditInfoSection): Int = when (section) {
    EditInfoSection.Rename -> R.drawable.rounded_rename_24
    EditInfoSection.DateTime -> R.drawable.rounded_calendar_month_24
    EditInfoSection.Location -> R.drawable.rounded_location_on_24
}

private fun Modifier.androidRotate(degrees: Float): Modifier = this.then(Modifier.rotate(degrees))

private fun copyPhoto(context: Context, photo: MediaImage): Boolean = runCatching {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newUri(context.contentResolver, "Photo", photo.uri))
}.isSuccess