package com.example.vaku.feature.upload

import com.example.vaku.ui.components.VakuSwitch
import com.example.vaku.ui.theme.VakuShape
import com.example.vaku.core.util.plural
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.vaku.R
import com.example.vaku.feature.collections.AlbumUi
import com.example.vaku.feature.collections.CollectionsUiState
import com.example.vaku.ui.components.GlassPill
import com.example.vaku.ui.components.MediaThumbnail
import com.example.vaku.ui.components.glass
import com.example.vaku.ui.theme.success
import kotlin.math.abs

private val Examples = listOf("birthday cake", "dog in the park", "sunset at the beach", "handwritten notes")

/** The big search field and a few example searches. [onSearch] gets null for the field itself. */
@Composable
internal fun VakuSearchStart(isDark: Boolean, showExamples: Boolean = true, onSearch: (String?) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Same glass pill as the search bar on Home
        Row(
            Modifier
                .fillMaxWidth()
                .height(56.dp)
                .glass(CircleShape, isDark)
                .clickable { onSearch(null) }
                .padding(start = 16.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(R.drawable.rounded_vaku_search_24), null, Modifier.size(22.dp), tint = colors.onSurface)
            Spacer(Modifier.width(12.dp))
            Text(
                "Describe a photo…",
                style = MaterialTheme.typography.bodyLarge,
                color = colors.onSurface.copy(alpha = 0.72f),
                maxLines = 1,
                softWrap = false,
            )
        }
        if (showExamples) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Examples.forEach { example ->
                GlassPill(isDark, onClick = { onSearch(example) }) {
                    Text(example, style = MaterialTheme.typography.labelMedium, color = colors.onSurface.copy(alpha = 0.65f))
                }
            }
        }
    }
}

private enum class Slot { Mosaic, Heading, Title, Detail, Toggle, Percent, Caption, Add }

private val CardPad = 16.dp
private val AddCompactMinWidth = 80.dp

/** Where the bar sits, worked out while measuring (it follows the title's height) and read when drawing. */
private class CardGeometry { var barY = 0f; var gridY = 0f }

/**
 * "n of m searchable". Compact: title, the progress bar and a small Add button. Expanded (tap the card): the bar
 * splits into a 10 x 10 mosaic (each square is 1%), the title glides down under the percentage, Add slides to
 * the bottom and stretches full width, and the Show more / Show less toggle moves to the top right. One value, [t], drives all of it, so it can be interrupted mid-way.
 */
@Composable
internal fun CoverageCard(
    state: CollectionsUiState,
    isDark: Boolean,
    showAdd: Boolean,
    locked: Boolean,
    onAdd: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    // Bright mint is too faint on the pale card in light mode, so it gets the same deeper mint Home uses
    val mint = colors.success
    var expanded by rememberSaveable { mutableStateOf(false) }
    val uploading = state.upload.running
    val progress = animateFloatAsState(if (uploading) state.upload.fraction else state.syncFraction, label = "coverage")
    val t = animateFloatAsState(
        if (expanded) 1f else 0f,
        animationSpec = tween(650, easing = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)),
        label = "coverageExpand",
    )
    val addShown = animateFloatAsState(if (showAdd) 1f else 0f, animationSpec = tween(250), label = "coverageAdd")
    val addVisible by remember { derivedStateOf { showAdd || addShown.value > 0.01f } }
    // Rounded down, so it only says 100% when everything really is searchable
    val percent = if (state.shareablePhotos == 0) 0 else (state.syncedPhotos * 100L / state.shareablePhotos).toInt()
    val track = colors.onSurface.copy(alpha = 0.12f)
    val geo = remember { CardGeometry() }
    val toggleAtTop by remember { derivedStateOf { t.value >= 0.5f } }
    // The compact button grows with its count, so a large one is never clipped
    val addLabel = "Add %,d".format(state.uploadablePhotos)
    val addStyle = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
    val textMeasurer = rememberTextMeasurer()
    val addTextWidth = textMeasurer.measure(addLabel, addStyle, maxLines = 1).size.width
    val addCompactWidth = with(LocalDensity.current) { maxOf(AddCompactMinWidth, addTextWidth.toDp() + 28.dp) }

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(colors.surfaceVariant)
            // Same outline as the smart list tiles in Collections
            .border(1.dp, colors.outlineVariant.copy(alpha = 0.4f), RoundedCornerShape(20.dp))
            .clickable(onClickLabel = if (expanded) "Show less" else "Show more") { expanded = !expanded },
    ) {
        CoverageLayout(t, addCompactWidth, geo) {
            // The bar and the mosaic are the same 100 squares, so one canvas draws both
            Canvas(Modifier.layoutId(Slot.Mosaic)) {
                val pad = CardPad.toPx()
                val inner = size.width - pad * 2
                val barH = 6.dp.toPx()
                val barY = geo.barY
                val gx = pad
                val gy = geo.gridY
                val gap = 5.dp.toPx()
                val cell = (inner - gap * 9) / 10
                val spread = 0.4f   // how far apart the squares start moving: row by row
                val filled = progress.value * 100f
                // Squares that have not started moving are clipped to a pill, so the bar has rounded ends
                val pill = Path().apply {
                    addRoundRect(RoundRect(pad, barY, pad + inner, barY + barH, CornerRadius(barH / 2f)))
                }
                val cw = inner / 100f
                repeat(100) { i ->
                    val p = (t.value * (1f + spread) - (i / 99f) * spread).coerceIn(0f, 1f)
                    val color = lerpColor(track, mint, (filled - i).coerceIn(0f, 1f))
                    val topLeft = Offset(
                        lerp(pad + i * cw, gx + (i % 10) * (cell + gap), p),
                        lerp(barY, gy + (i / 10) * (cell + gap), p),
                    )
                    val sq = Size(lerp(cw + 0.5f, cell, p), lerp(barH, cell, p))
                    val corner = CornerRadius(lerp(0f, 6.dp.toPx(), p))
                    if (p <= 0f) clipPath(pill) { drawRoundRect(color, topLeft, sq, corner) }
                    else drawRoundRect(color, topLeft, sq, corner)
                }
            }
            // Compact text. It glides down while fading into the expanded "n added, m waiting"
            Text(
                when {
                    uploading -> "Getting ready: ${state.upload.done + state.upload.failed} of ${state.upload.total}"
                    state.shareablePhotos == 0 -> "No photos to add yet"
                    else -> "%,d of %,d searchable".format(state.syncedPhotos, state.shareablePhotos)
                },
                Modifier.layoutId(Slot.Title).graphicsLayer { alpha = (1f - t.value * 2.5f).coerceIn(0f, 1f) },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "%,d added · %,d waiting".format(state.syncedPhotos, state.pendingPhotos),
                Modifier.layoutId(Slot.Detail).graphicsLayer { alpha = ((t.value - 0.4f) * 2.5f).coerceIn(0f, 1f) },
                style = MaterialTheme.typography.bodyLarge,
                color = colors.onSurfaceVariant,
                maxLines = 1,
            )
            Text(
                if (toggleAtTop) "Show less" else "Show more",
                // Fades out, changes corner while invisible, fades back in, so it never crosses the mosaic
                Modifier.layoutId(Slot.Toggle).graphicsLayer { alpha = abs(1f - t.value * 2f).coerceIn(0f, 1f) },
                style = MaterialTheme.typography.labelLarge,
                color = colors.primary,
            )
            // Big mint number with a small "searchable" beside it, on one baseline
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(fontSize = 52.sp, fontWeight = FontWeight.Bold, color = mint)) { append("$percent%") }
                    withStyle(SpanStyle(fontSize = 16.sp, color = colors.onSurfaceVariant)) { append(" searchable") }
                },
                Modifier.layoutId(Slot.Percent).graphicsLayer { alpha = ((t.value - 0.4f) * 2.5f).coerceIn(0f, 1f) },
                maxLines = 1,
            )
            Text(
                "Your library",
                Modifier.layoutId(Slot.Heading).graphicsLayer { alpha = ((t.value - 0.4f) * 2.5f).coerceIn(0f, 1f) },
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            Text(
                "Each square is 1% of your photos",
                Modifier.layoutId(Slot.Caption).graphicsLayer { alpha = ((t.value - 0.4f) * 2.5f).coerceIn(0f, 1f) },
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
            if (addVisible) {
                Button(
                    onClick = onAdd,
                    enabled = !locked,
                    shape = CircleShape,
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier.layoutId(Slot.Add).graphicsLayer { alpha = addShown.value },
                ) {
                    // "Add 830" when compact, "Add 830 photos" once there is room
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            addLabel,
                            Modifier.graphicsLayer { alpha = (1f - t.value * 2.5f).coerceIn(0f, 1f) },
                            style = addStyle,
                            maxLines = 1,
                            softWrap = false,
                        )
                        Text(
                            "Add ${plural(state.uploadablePhotos, "photo")}",
                            Modifier.wrapContentWidth(unbounded = true).graphicsLayer { alpha = ((t.value - 0.4f) * 2.5f).coerceIn(0f, 1f) },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }

        // Hashing + server check: uploading is locked while this shows
        if (state.indexing.running) {
            Text(
                if (state.indexing.hashing) "Checking your photos · %,d of %,d".format(state.indexing.done, state.indexing.total)
                else "Checking which photos are ready…",
                Modifier.padding(start = CardPad, end = CardPad, bottom = 14.dp),
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceVariant,
            )
        }
    }
}

/**
 * Lays the card out for any [t] between compact (0) and expanded (1); the height follows it.
 * Compact: title, the bar, then a row with "Show more" on the left and Add on the right.
 * Expanded: "Your library" with "Show less" at the top right, a note, the full-width mosaic, big percentage,
 * "n added, m waiting" and a full-width Add.
 */
@Composable
private fun CoverageLayout(
    t: State<Float>,
    addCompactWidth: Dp,
    geo: CardGeometry,
    content: @Composable () -> Unit,
) {
    Layout(content, Modifier.fillMaxWidth()) { measurables, c ->
        val w = c.maxWidth
        val pad = CardPad.roundToPx()
        val inner = w - pad * 2
        val tt = t.value
        fun find(s: Slot) = measurables.firstOrNull { it.layoutId == s }

        val toggle = find(Slot.Toggle)!!.measure(Constraints())
        val title = find(Slot.Title)!!.measure(Constraints(maxWidth = inner))
        val heading = find(Slot.Heading)!!.measure(
            Constraints(maxWidth = (inner - toggle.width - 12.dp.roundToPx()).coerceAtLeast(0))
        )
        val detail = find(Slot.Detail)!!.measure(Constraints(maxWidth = inner))
        val percent = find(Slot.Percent)!!.measure(Constraints(maxWidth = inner))
        val caption = find(Slot.Caption)!!.measure(Constraints(maxWidth = inner))
        val addCompactW = addCompactWidth.roundToPx()
        val addH = lerp(36.dp.roundToPx(), 48.dp.roundToPx(), tt)
        val add = find(Slot.Add)?.measure(Constraints.fixed(lerp(addCompactW, inner, tt), addH))

        // Compact
        val titleYc = 16.dp.roundToPx()
        val barY = titleYc + title.height + 10.dp.roundToPx()
        val rowY = barY + 6.dp.roundToPx() + 12.dp.roundToPx()
        val compactH = rowY + 36.dp.roundToPx() + 14.dp.roundToPx()
        val addXc = w - pad - addCompactW
        val toggleXc = pad
        val toggleYc = rowY + (36.dp.roundToPx() - toggle.height) / 2

        // Expanded
        val headingY = 16.dp.roundToPx()
        val captionY = headingY + heading.height + 2.dp.roundToPx()
        val gridY = captionY + caption.height + 14.dp.roundToPx()
        val percentY = gridY + inner + 16.dp.roundToPx()
        val detailY = percentY + percent.height
        val addYe = detailY + detail.height + 14.dp.roundToPx()
        val toggleXe = w - pad - toggle.width
        val toggleYe = headingY + (heading.height - toggle.height) / 2
        val expandedH = addYe + 48.dp.roundToPx() + 16.dp.roundToPx()

        val h = lerp(compactH, expandedH, tt)
        geo.barY = barY.toFloat()
        geo.gridY = gridY.toFloat()
        val canvas = find(Slot.Mosaic)!!.measure(Constraints.fixed(w, h))
        layout(w, h) {
            canvas.place(0, 0)
            val textY = lerp(titleYc, detailY, tt)
            title.place(pad, textY)
            detail.place(pad, textY)
            heading.place(pad, headingY)
            caption.place(pad, captionY)
            percent.place(pad, percentY)
            if (tt < 0.5f) toggle.place(toggleXc, toggleYc)
            else toggle.place(toggleXe, toggleYe)
            add?.place(lerp(addXc, pad, tt), lerp(rowY, addYe, tt))
        }
    }
}

/** One album: how much of it is searchable and a switch to include it. Press and hold selects albums. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun AlbumRow(
    album: AlbumUi,
    selecting: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onInclude: (Boolean) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shape = VakuShape.Medium
    val waiting = (album.count - album.syncedCount).coerceAtLeast(0)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.surfaceVariant)
            // Outlined like the smart list tiles in Collections; a thicker primary ring when selected
            .border(
                if (selected) 3.dp else 1.dp,
                if (selected) colors.primary else colors.outlineVariant.copy(alpha = 0.4f),
                shape,
            )
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(52.dp).clip(VakuShape.Small)) {
            album.cover?.let { MediaThumbnail(it, Modifier.fillMaxSize()) }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(album.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                when {
                    !album.included -> "Left out"
                    waiting == 0 -> "All %,d searchable".format(album.count)
                    else -> "%,d of %,d · %,d waiting".format(album.syncedCount, album.count, waiting)
                },
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
        }
        if (!selecting) {
            Spacer(Modifier.width(12.dp))
            VakuSwitch(album.included, onInclude)
        }
    }
}