package com.example.vaku.ui.presentation.home_screen

import android.app.Activity
import android.app.RecoverableSecurityException
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.vaku.R
import com.example.vaku.data.Album
import com.example.vaku.data.MediaImage
import com.example.vaku.ui.presentation.common.AddToCollectionDialog
import com.example.vaku.ui.presentation.common.CenteredMessage
import com.example.vaku.ui.presentation.common.LoadingBox
import com.example.vaku.ui.presentation.common.MediaPermissionGate
import com.example.vaku.ui.presentation.common.MediaThumbnail
import com.example.vaku.ui.presentation.common.NameDialog
import com.example.vaku.ui.presentation.common.PhotoViewer
import com.example.vaku.ui.theme.AccentGradient
import kotlinx.coroutines.launch

private fun plural(n: Int, word: String) = "%,d $word${if (n == 1) "" else "s"}".format(n)

@Composable
fun HomeScreen(
    onProfileClick: () -> Unit,
    onSearchClick: () -> Unit,
    modifier: Modifier = Modifier,
    userName: String = "Aarav",
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    // Dialog targets (photo ids the action applies to)
    var pickerIds by remember { mutableStateOf<Set<Long>?>(null) }
    var newCollectionIds by remember { mutableStateOf<Set<Long>?>(null) }
    var confirmDeleteIds by remember { mutableStateOf<Set<Long>?>(null) }

    fun notify(message: String, undo: (() -> Unit)? = null) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(
                message,
                actionLabel = if (undo != null) "Undo" else null,
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) undo?.invoke()
        }
    }

    val deleteLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                viewModel.onDeleted()
                notify("Deleted")
            } else {
                // Android 10: the user just granted access to one photo; delete again to finish
                notify("Access granted. Tap Delete again.")
            }
        }
    }

    fun requestDelete(ids: Set<Long>) {
        val uris = state.photos.filter { it.id in ids }.map { it.uri }
        if (uris.isEmpty()) return
        val resolver = context.contentResolver
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                // System shows its own "Allow Vaku to delete N photos?" dialog
                val sender = MediaStore.createDeleteRequest(resolver, uris).intentSender
                deleteLauncher.launch(IntentSenderRequest.Builder(sender).build())
            } else {
                uris.forEach { resolver.delete(it, null, null) }
                viewModel.onDeleted()
                notify("Deleted ${plural(uris.size, "photo")}")
            }
        } catch (e: SecurityException) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && e is RecoverableSecurityException) {
                deleteLauncher.launch(IntentSenderRequest.Builder(e.userAction.actionIntent.intentSender).build())
            } else {
                notify("Couldn't delete ${plural(uris.size, "photo")}")
            }
        }
    }

    /** Android 11+ already asks for confirmation; older versions get our own dialog. */
    fun askDelete(ids: Set<Long>) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) requestDelete(ids) else confirmDeleteIds = ids
    }

    BackHandler(enabled = state.selecting || (state.selectedAlbum != null && state.tab == HomeTab.Photos)) {
        if (state.selecting) viewModel.clearSelection() else viewModel.clearAlbum()
    }

    pickerIds?.let { ids ->
        AddToCollectionDialog(
            collections = state.collections,
            onPick = { c ->
                viewModel.addToCollection(c.id, ids)
                viewModel.clearSelection()
                pickerIds = null
                notify("Added ${plural(ids.size, "photo")} to “${c.name}”") {
                    viewModel.removeFromCollection(c.id, ids)
                }
            },
            onNew = { newCollectionIds = ids; pickerIds = null },
            onDismiss = { pickerIds = null },
        )
    }
    newCollectionIds?.let { ids ->
        NameDialog(
            title = "New collection",
            confirmLabel = "Create",
            onDismiss = { newCollectionIds = null },
            onConfirm = { name ->
                viewModel.createCollection(name, ids)
                viewModel.clearSelection()
                newCollectionIds = null
                notify("Created “${name.trim()}”")
            },
        )
    }
    confirmDeleteIds?.let { ids ->
        AlertDialog(
            onDismissRequest = { confirmDeleteIds = null },
            title = { Text("Delete ${plural(ids.size, "photo")}?") },
            text = { Text("They will be permanently removed from this device.") },
            confirmButton = {
                TextButton(onClick = { confirmDeleteIds = null; requestDelete(ids) }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDeleteIds = null }) { Text("Cancel") } },
        )
    }

    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(Modifier.fillMaxSize()) {
            GalleryHeader(
                userName = userName,
                tab = state.tab,
                onTabSelected = viewModel::selectTab,
                onSearchClick = onSearchClick,
                onProfileClick = onProfileClick,
            )
            Box(Modifier.weight(1f).fillMaxWidth()) {
                MediaPermissionGate(onAccessChanged = viewModel::refresh) {
                    when {
                        state.isLoading -> LoadingBox()
                        state.tab == HomeTab.Albums -> AlbumsGrid(state.albums, onAlbumClick = viewModel::openAlbum)
                        state.photos.isEmpty() -> CenteredMessage(
                            title = "No photos yet",
                            body = "Photos you take or save will show up here.",
                        )
                        else -> PhotosGrid(
                            state = state,
                            onPhotoClick = viewModel::openViewer,
                            onToggleSelected = viewModel::toggleSelected,
                            onClearAlbum = viewModel::clearAlbum,
                        )
                    }
                }
            }
        }

        HomeSelectionBar(
            visible = state.selecting,
            count = state.selectedIds.size,
            onClose = viewModel::clearSelection,
            onAdd = { pickerIds = state.selectedIds },
            onDelete = { askDelete(state.selectedIds) },
            modifier = Modifier.align(Alignment.BottomCenter),
        )

        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(16.dp))
    }

    state.viewerIndex?.let { index ->
        PhotoViewer(
            photos = state.photos,
            startIndex = index,
            onDismiss = viewModel::closeViewer,
            onAddToCollection = { photo -> pickerIds = setOf(photo.id) },
            onDelete = { photo -> askDelete(setOf(photo.id)) },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GalleryHeader(
    userName: String,
    tab: HomeTab,
    onTabSelected: (HomeTab) -> Unit,
    onSearchClick: () -> Unit,
    onProfileClick: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp)
            .padding(top = 8.dp, bottom = 4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Photos",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(AccentGradient).clickable(onClick = onProfileClick),
                contentAlignment = Alignment.Center,
            ) { Text(userName.take(1), color = Color.White, style = MaterialTheme.typography.titleMedium) }
        }
        Spacer(Modifier.height(12.dp))
        Surface(
            onClick = onSearchClick,
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) {
            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painterResource(R.drawable.rounded_search_24),
                    null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(12.dp))
                Text(
                    "Search your photos",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HomeTab.entries.forEach { t ->
                FilterChip(
                    selected = tab == t,
                    onClick = { onTabSelected(t) },
                    label = { Text(t.name) },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PhotosGrid(
    state: HomeUiState,
    onPhotoClick: (Int) -> Unit,
    onToggleSelected: (Long) -> Unit,
    onClearAlbum: () -> Unit,
) {
    val indexById = remember(state.photos) {
        state.photos.withIndex().associate { it.value.id to it.index }
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = if (state.selecting) 110.dp else 16.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        state.selectedAlbum?.let { album ->
            item(key = "album_chip", span = { GridItemSpan(maxLineSpan) }) {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    InputChip(
                        selected = true,
                        onClick = onClearAlbum,
                        label = { Text("${album.name} · ${album.count}") },
                        trailingIcon = {
                            Icon(painterResource(R.drawable.rounded_close_24), "Remove album filter", Modifier.size(18.dp))
                        },
                    )
                }
            }
        }
        state.sections.forEach { section ->
            item(key = "day_${section.dayStart}", span = { GridItemSpan(maxLineSpan) }, contentType = "header") {
                Text(
                    section.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
                )
            }
            items(section.photos, key = { it.id }, contentType = { "photo" }) { photo ->
                SelectablePhoto(
                    photo = photo,
                    selected = photo.id in state.selectedIds,
                    selecting = state.selecting,
                    onClick = {
                        if (state.selecting) onToggleSelected(photo.id)
                        else indexById[photo.id]?.let(onPhotoClick)
                    },
                    onLongClick = { onToggleSelected(photo.id) },
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SelectablePhoto(
    photo: MediaImage,
    selected: Boolean,
    selecting: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val scale by animateFloatAsState(if (selected) 0.84f else 1f, label = "photoScale")
    Box(Modifier.aspectRatio(1f).combinedClickable(onClick = onClick, onLongClick = onLongClick)) {
        MediaThumbnail(
            uri = photo.uri,
            contentDescription = photo.name,
            modifier = Modifier
                .fillMaxSize()
                .scale(scale)
                .clip(RoundedCornerShape(if (selected) 10.dp else 0.dp)),
        )
        if (selecting) {
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(if (selected) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.25f))
                    .border(2.dp, Color.White, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Icon(
                        painterResource(R.drawable.rounded_check_24), null,
                        Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeSelectionBar(
    visible: Boolean,
    count: Int,
    onClose: () -> Unit,
    onAdd: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = slideInVertically { it } + fadeIn(),
        exit = slideOutVertically { it } + fadeOut(),
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            shadowElevation = 12.dp,
            modifier = Modifier.fillMaxWidth().padding(16.dp),
        ) {
            Row(
                Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                IconButton(onClick = onClose) { Icon(painterResource(R.drawable.rounded_close_24), "Cancel selection") }
                Text("$count selected", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                TextButton(onClick = onAdd) { Text("Add to…") }
                Button(
                    onClick = onDelete,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) {
                    Icon(painterResource(R.drawable.rounded_delete_24), null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Delete")
                }
            }
        }
    }
}

@Composable
private fun AlbumsGrid(albums: List<Album>, onAlbumClick: (Long) -> Unit) {
    if (albums.isEmpty()) {
        CenteredMessage("No albums", "Albums on your phone will appear here.")
        return
    }
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        items(albums, key = { it.id }) { album ->
            Column(Modifier.clip(RoundedCornerShape(20.dp)).clickable { onAlbumClick(album.id) }) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    album.cover?.let { MediaThumbnail(it, Modifier.fillMaxSize()) }
                }
                Spacer(Modifier.height(8.dp))
                Text(album.name, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                Text(
                    "%,d".format(album.count),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}