package com.example.vaku.ui.presentation.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.vaku.R
import com.example.vaku.data.MediaImage
import kotlinx.coroutines.delay

/** Full-screen, swipeable viewer. Back press or the close button dismisses it. */
@Composable
fun PhotoViewer(
    photos: List<MediaImage>,
    startIndex: Int,
    onDismiss: () -> Unit,
    favoriteIds: Set<Long> = emptySet(),
    onViewed: ((MediaImage) -> Unit)? = null,
    onToggleFavorite: ((MediaImage) -> Unit)? = null,
    onShare: ((MediaImage) -> Unit)? = null,
    onAddToCollection: ((MediaImage) -> Unit)? = null,
    onDelete: ((MediaImage) -> Unit)? = null,
) {
    if (photos.isEmpty()) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }
    val pagerState = rememberPagerState(initialPage = startIndex.coerceIn(0, photos.lastIndex)) { photos.size }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
                key = { photos[it].id },
            ) { page ->
                AsyncImage(
                    model = photos[page].uri,
                    contentDescription = photos[page].name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            val current = photos[pagerState.currentPage.coerceIn(0, photos.lastIndex)]

            LaunchedEffect(pagerState.currentPage) {
                delay(700)
                onViewed?.invoke(photos[pagerState.currentPage.coerceIn(0, photos.lastIndex)])
            }

            Row(
                Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.6f), Color.Transparent)))
                    .statusBarsPadding()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(painterResource(R.drawable.rounded_close_24), "Close", tint = Color.White)
                }
                Text(
                    "${pagerState.currentPage + 1} of ${photos.size}",
                    color = Color.White,
                    style = MaterialTheme.typography.titleSmall,
                )
            }

            Row(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.6f))))
                    .navigationBarsPadding()
                    .padding(start = 16.dp, end = 8.dp, top = 16.dp, bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(formatFullDate(current.takenAt), color = Color.White, style = MaterialTheme.typography.titleSmall)
                    Text("${current.albumName} • ${current.name}", color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.bodySmall)
                }
                onAddToCollection?.let { add ->
                    IconButton(onClick = { add(current) }) {
                        Icon(painterResource(R.drawable.rounded_add_24), "Add to collection", tint = Color.White)
                    }
                }
                onToggleFavorite?.let { fav ->
                    IconButton(onClick = { fav(current) }) {
                        Icon(
                            painterResource(R.drawable.rounded_favorite_24), "Favorite",
                            tint = if (current.id in favoriteIds) Color(0xFFFF5A6E) else Color.White,
                        )
                    }
                }
                onShare?.let { share ->
                    IconButton(onClick = { share(current) }) {
                        Icon(painterResource(R.drawable.rounded_share_24), "Share", tint = Color.White)
                    }
                }
                onDelete?.let { del ->
                    IconButton(onClick = { del(current) }) {
                        Icon(painterResource(R.drawable.rounded_delete_24), "Move to Recently Deleted", tint = Color.White)
                    }
                }
            }
        }
    }
}