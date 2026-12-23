package com.example.vaku.feature.viewer

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.vaku.domain.model.MediaImage
import com.example.vaku.ui.components.AddToCollectionDialog
import com.example.vaku.ui.components.NameDialog
import com.example.vaku.ui.selection.rememberMediaTrasher
import com.example.vaku.ui.selection.sharePhotos
import com.example.vaku.ui.selection.systemTrashAvailable

/**
 * [PhotoViewer] with everything Home offers (heart, share, add to collection, upload, delete, hide),
 * for screens that only have a list of photos, such as the two searches.
 */
@Composable
fun LibraryPhotoViewer(
    photos: List<MediaImage>,
    startIndex: Int,
    onDismiss: () -> Unit,
    /** Show the strip of thumbnails along the bottom (when there is more than one photo), like a day in the calendar. */
    filmstrip: Boolean = false,
    viewModel: LibraryViewerViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var pickerId by remember { mutableStateOf<Long?>(null) }
    var newCollectionId by remember { mutableStateOf<Long?>(null) }

    var pendingTrash by remember { mutableStateOf<Long?>(null) }
    val systemTrasher = rememberMediaTrasher { approved, _ ->
        val id = pendingTrash
        pendingTrash = null
        if (approved && id != null) {
            viewModel.onMovedToSystemTrash(id)
            onDismiss()
        }
    }

    // The caller's list is a snapshot: take each photo's latest details, and drop deleted / hidden ones
    val shown = state.live?.let { live -> photos.mapNotNull { live[it.id] } } ?: photos

    PhotoViewer(
        photos = shown,
        startIndex = startIndex,
        filmstrip = filmstrip,
        onDismiss = onDismiss,
        favoriteIds = state.favorites,
        syncedIds = state.synced,
        inFlightIds = state.inFlight,
        uploadLocked = state.uploadLocked,
        events = viewModel.events,
        onViewed = { viewModel.recordViewed(it.id) },
        onToggleFavorite = { viewModel.toggleFavorite(it.id) },
        onShare = { photo ->
            context.sharePhotos(listOf(photo.uri))
            viewModel.recordShared(photo.id)
        },
        onAddToCollection = { pickerId = it.id },
        onUpload = if (state.signedIn) { photo -> viewModel.upload(photo.id) } else null,
        onDelete = { photo ->
            if (systemTrashAvailable) {
                pendingTrash = photo.id
                systemTrasher(listOf(photo.uri), true)
            } else {
                viewModel.trash(photo.id)
                onDismiss()
            }
        },
        // Stays open on the next photo, so Undo can be offered; it closes by itself when no photo is left
        onHide = { photo -> viewModel.hide(photo.id) },
        onUnhide = { photo -> viewModel.unhide(photo.id) },
    )

    pickerId?.let { id ->
        AddToCollectionDialog(
            collections = state.collections,
            onPick = { c ->
                viewModel.addToCollection(c, id)
                pickerId = null
            },
            onNew = { newCollectionId = id; pickerId = null },
            onDismiss = { pickerId = null },
        )
    }
    newCollectionId?.let { id ->
        NameDialog(
            title = "New collection",
            confirmLabel = "Create",
            onDismiss = { newCollectionId = null },
            onConfirm = { name ->
                viewModel.createCollection(name, id)
                newCollectionId = null
            },
        )
    }
}