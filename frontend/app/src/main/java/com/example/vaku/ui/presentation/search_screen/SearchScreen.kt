package com.example.vaku.ui.presentation.search_screen

import com.example.vaku.ui.presentation.common.blockTouchesBehind
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.vaku.R
import com.example.vaku.ui.presentation.common.CenteredMessage
import com.example.vaku.ui.presentation.common.GlassIconButton
import com.example.vaku.ui.presentation.common.MediaThumbnail
import com.example.vaku.ui.presentation.common.PhotoViewer
import com.example.vaku.ui.presentation.common.glass
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue as setStateValue

// ───────────────────────────── Screen ─────────────────────────────

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    hazeState: HazeState, // same state as the other screens
    dark: Boolean, // the in-app switch, not the system theme
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SearchViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val focusRequester = remember { FocusRequester() }
    val focus = LocalFocusManager.current

    // The header floats over the content, so its measured height becomes the content's top padding
    var headerPx by remember { mutableIntStateOf(0) }
    val headerHeight = with(LocalDensity.current) { headerPx.toDp() }
    val bottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 16.dp

    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    Box(modifier.fillMaxSize()) {
        // Everything the header should blur is drawn INSIDE hazeSource, including the background
        Box(
            Modifier
                .fillMaxSize()
                .hazeSource(state = hazeState)
                .background(MaterialTheme.colorScheme.background),
        ) {
            when {
                state.query.isBlank() -> Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(top = headerHeight + 8.dp, bottom = bottomPadding)
                        .padding(horizontal = 16.dp),
                ) {
                    if (state.recent.isNotEmpty()) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "Recent",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = viewModel::clearRecent) { Text("Clear") }
                        }
                        state.recent.forEach { item ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable { viewModel.onSuggestionClick(item); focus.clearFocus() }
                                    .padding(vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    painterResource(R.drawable.rounded_history_24), null,
                                    Modifier.size(20.dp),
                                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                )
                                Spacer(Modifier.width(14.dp))
                                Text(item, style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                        Spacer(Modifier.height(20.dp))
                    }
                    if (state.suggestions.isNotEmpty()) {
                        Text(
                            "Try searching by album or year",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(bottom = 12.dp),
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            state.suggestions.forEach { s ->
                                Text(
                                    s,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier
                                        .glass(CircleShape, dark, elevation = 4.dp)
                                        .clickable { viewModel.onSuggestionClick(s); focus.clearFocus() }
                                        .padding(horizontal = 16.dp, vertical = 9.dp),
                                )
                            }
                        }
                    } else if (state.recent.isEmpty()) {
                        Box(Modifier.fillMaxWidth().height(360.dp)) {
                            CenteredMessage(
                                "Search your gallery",
                                "Type an album name, a month, a year or part of a file name.",
                            )
                        }
                    }
                }

                state.results.isEmpty() && state.searching -> Box(
                    Modifier.fillMaxSize().padding(top = headerHeight),
                    contentAlignment = Alignment.Center,
                ) { CircularProgressIndicator() }

                state.results.isEmpty() -> Box(Modifier.fillMaxSize().padding(top = headerHeight)) {
                    CenteredMessage(
                        title = "No matches",
                        body = "Nothing found for “${state.query.trim()}”. Try an album, month or year.",
                    )
                }

                else -> LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = headerHeight, bottom = bottomPadding),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    item(key = "count", span = { GridItemSpan(maxLineSpan) }) {
                        Row(
                            Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "%,d photos".format(state.results.size),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f),
                            )
                            if (state.searching) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        }
                    }
                    items(state.results, key = { it.id }) { photo ->
                        MediaThumbnail(
                            uri = photo.uri,
                            contentDescription = photo.name,
                            modifier = Modifier
                                .aspectRatio(1f)
                                .clickable {
                                    focus.clearFocus()
                                    viewModel.openViewer(state.results.indexOfFirst { it.id == photo.id })
                                },
                        )
                    }
                }
            }
        }

        // Sibling of the backdrop, NOT a child
        SearchHeader(
            hazeState = hazeState,
            dark = dark,
            query = state.query,
            onQueryChange = viewModel::onQueryChange,
            onSearch = { viewModel.onSubmit(); focus.clearFocus() },
            onBack = onBack,
            focusRequester = focusRequester,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .onSizeChanged { headerPx = it.height },
        )
    }

    state.viewerIndex?.let { index ->
        PhotoViewer(photos = state.results, startIndex = index, onDismiss = viewModel::closeViewer)
    }
}

// ───────────────────────────── Header ─────────────────────────────

@Composable
private fun SearchHeader(
    hazeState: HazeState,
    dark: Boolean,
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onBack: () -> Unit,
    focusRequester: FocusRequester,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme

    Box(
        modifier
            .fillMaxWidth()
            // Real blur of whatever scrolls behind the header (status bar area included)
            .blockTouchesBehind()
            .hazeEffect(
                state = hazeState,
                style = HazeStyle(
                    blurRadius = 8.dp,
                    tint = HazeTint(colors.background.copy(alpha = 0.55f)),
                    noiseFactor = -1f,
                ),
            ),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(top = 6.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassIconButton(R.drawable.rounded_arrow_back_ios_24, "Back", dark, onBack)
            Spacer(Modifier.width(12.dp))
            SearchField(
                dark = dark,
                query = query,
                onQueryChange = onQueryChange,
                onSearch = onSearch,
                modifier = Modifier.weight(1f).focusRequester(focusRequester),
            )
        }
    }
}

/** Glass search pill, same look as the one on Home. */
@Composable
private fun SearchField(
    dark: Boolean,
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme

    Row(
        Modifier
            .fillMaxWidth()
            .height(48.dp)
            .glass(CircleShape, dark)
            .padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painterResource(R.drawable.rounded_search_24), null,
            Modifier.size(22.dp), tint = colors.onSurface.copy(alpha = 0.72f),
        )
        Spacer(Modifier.width(12.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) {
                Text(
                    "Search album, month, year…",
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.onSurface.copy(alpha = 0.55f),
                    maxLines = 1,
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                modifier = modifier.fillMaxWidth(),
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
                cursorBrush = SolidColor(colors.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch() }),
            )
        }
        if (query.isNotEmpty()) {
            IconButton(onClick = { onQueryChange("") }, modifier = Modifier.size(40.dp)) {
                Icon(
                    painterResource(R.drawable.rounded_close_24), "Clear search",
                    Modifier.size(20.dp), tint = colors.onSurface.copy(alpha = 0.72f),
                )
            }
        }
    }
}