package com.example.vaku.feature.vakusearch

import androidx.compose.foundation.layout.height
import androidx.compose.runtime.saveable.rememberSaveable
import com.example.vaku.ui.components.VakuSearchField
import com.example.vaku.ui.components.GuestActions
import com.example.vaku.feature.collections.AmbientHazeBackdrop
import com.example.vaku.ui.components.HeaderContainer
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.vaku.R
import com.example.vaku.data.remote.dto.image.SearchQuotaDto
import com.example.vaku.domain.model.MediaImage
import com.example.vaku.feature.viewer.LibraryPhotoViewer
import com.example.vaku.ui.components.CenteredMessage
import com.example.vaku.ui.components.EmptyArt
import com.example.vaku.ui.components.GlassIconButton
import com.example.vaku.ui.components.MediaThumbnail
import dev.chrisbanes.haze.HazeState
import java.text.DateFormat
import java.util.Date

/**
 * Vaku search: describe a photo in your own words and the server finds it. Opened from the Vaku tab. This is the
 * only search that talks to the server; the search on Home is on-device only.
 */
@Composable
fun VakuSearchScreen(
    hazeState: HazeState,
    dark: Boolean,
    onBack: () -> Unit,
    onLogin: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: VakuSearchViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val quota by viewModel.quota.collectAsStateWithLifecycle()
    val quotaStatus by viewModel.quotaStatus.collectAsStateWithLifecycle()
    val focus = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }

    var headerPx by remember { mutableIntStateOf(0) }
    val headerHeight = with(LocalDensity.current) { headerPx.toDp() }
    val bottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 16.dp

    // The viewer gets its own copy of the list, so it cannot change under an open pager
    var viewerPhotos by remember { mutableStateOf(emptyList<MediaImage>()) }

    // A tapped example waits here until the quota has loaded
    var example by rememberSaveable { mutableStateOf<String?>(null) }
    var wantsKeyboard by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.refreshQuota()
        val tapped = PendingVakuQuery.take()
        if (tapped == null) wantsKeyboard = true
        else {
            example = tapped
            viewModel.onQueryChange(tapped)
        }
    }

    LaunchedEffect(quotaStatus, example, wantsKeyboard) {
        if (quotaStatus != QuotaStatus.Ready) return@LaunchedEffect
        if (example != null) {
            viewModel.onSubmit()
            example = null
        } else if (wantsKeyboard) {
            focusRequester.requestFocus()
            wantsKeyboard = false
        }
    }

    fun search() {
        viewModel.onSubmit()
        focus.clearFocus()
    }

    Box(modifier.fillMaxSize()) {
        AmbientHazeBackdrop(hazeState, dark) {
            val top = Modifier.fillMaxSize().padding(top = headerHeight)
            // With nothing left, say so up front instead of inviting another search
            val phase = if (state.phase == VakuSearchPhase.Idle && quota?.remaining == 0) {
                VakuSearchPhase.LimitReached
            } else {
                state.phase
            }
            if (quotaStatus == QuotaStatus.Loading) {
                Column(top, Arrangement.Center, Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(12.dp))
                    Text("Checking your searches for today…", style = MaterialTheme.typography.bodyMedium)
                }
            } else if (quotaStatus == QuotaStatus.Failed) {
                Box(top) {
                    CenteredMessage(
                        title = "Couldn’t check your searches",
                        body = "You can search once today’s limit has loaded. Check your connection and try again.",
                        actionLabel = "Try again",
                        onAction = viewModel::refreshQuota,
                        art = EmptyArt.Offline,
                    )
                }
            } else when (phase) {
                VakuSearchPhase.Idle -> Box(top) {
                    CenteredMessage(
                        title = "Search in your own words",
                        body = "Describe the photo, like “a dog playing on the beach at sunset”, then press search.",
                        art = EmptyArt.AskInWords,
                    )
                }

                VakuSearchPhase.SignedOut -> Box(top) {
                    CenteredMessage(
                        title = "Log in to use Vaku Search",
                        body = "Vaku Search finds the photos you have added to Vaku.",
                        actionLabel = GuestActions.LogIn,
                        onAction = onLogin,
                        art = EmptyArt.Vault,
                    )
                }

                VakuSearchPhase.Searching -> Box(top, contentAlignment = Alignment.Center) { CircularProgressIndicator() }

                VakuSearchPhase.Failed -> Box(top) {
                    CenteredMessage(
                        title = "Couldn’t search right now",
                        body = "Check your connection and try again.",
                        actionLabel = "Try again",
                        onAction = ::search,
                        art = EmptyArt.Offline,
                    )
                }

                VakuSearchPhase.LimitReached -> Box(top) {
                    val resets = quota?.let { " You can search again after ${resetTime(it)}." }.orEmpty()
                    CenteredMessage(
                        title = "That’s all your searches for today",
                        body = "We’re still testing Vaku Search, so there is a daily limit.$resets " +
                                "The search on Home still works.",
                        art = EmptyArt.AskInWords,
                    )
                }

                VakuSearchPhase.Done -> if (state.results.isEmpty()) {
                    Box(top) {
                        CenteredMessage(
                            title = "No matches",
                            body = "Vaku Search only finds photos that were added to Vaku. For the rest, use the search on Home.",
                            art = EmptyArt.NoResults,
                        )
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(top = headerHeight, bottom = bottomPadding),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        item(key = "count", span = { GridItemSpan(maxLineSpan) }) {
                            Text(
                                "%,d photos".format(state.results.size),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            )
                        }
                        items(state.results, key = { it.id }) { photo ->
                            MediaThumbnail(
                                uri = photo.uri,
                                contentDescription = photo.name,
                                hero = 0.dp,
                                modifier = Modifier
                                    .aspectRatio(1f)
                                    .clickable {
                                        focus.clearFocus()
                                        viewerPhotos = state.results
                                        viewModel.openViewer(viewerPhotos.indexOfFirst { it.id == photo.id })
                                    },
                            )
                        }
                    }
                }
            }
        }

        // Sibling of the backdrop, NOT a child
        HeaderContainer(
            hazeState = hazeState,
            modifier = Modifier.align(Alignment.TopCenter).onSizeChanged { headerPx = it.height },
        ) {
            Column(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    GlassIconButton(R.drawable.rounded_arrow_back_ios_24, "Back", dark, onBack)
                    Spacer(Modifier.width(12.dp))
                    VakuSearchField(
                        isDark = dark,
                        modifier = Modifier.weight(1f),
                        value = viewModel.queryText,
                        onValueChange = viewModel::onQueryChange,
                        enabled = quotaStatus == QuotaStatus.Ready,
                        onSearch = ::search,
                        focusRequester = focusRequester,
                    )
                }
                quota?.let { QuotaNotice(it) }
            }
        }
    }

    state.viewerIndex?.let { index ->
        if (index in viewerPhotos.indices) {
            LibraryPhotoViewer(photos = viewerPhotos, startIndex = index, onDismiss = viewModel::closeViewer)
        }
    }
}

/** Tells testers about the daily limit and how many searches they have left. */
@Composable
private fun QuotaNotice(quota: SearchQuotaDto) {
    val left = if (quota.remaining > 0) {
        "${quota.remaining} of ${quota.limit} left today."
    } else {
        "None left until ${resetTime(quota)}."
    }
    Text(
        "We’re in testing, so Vaku Search is limited to ${quota.limit} searches a day. $left",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 8.dp),
    )
}

/** The reset moment as a time of day on this phone. */
private fun resetTime(quota: SearchQuotaDto): String =
    DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(quota.resetsAt))