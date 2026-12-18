package com.example.vaku.feature.viewer

import android.graphics.Bitmap
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix as ComposeColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.vaku.ui.components.EmptyArt
import com.example.vaku.ui.components.EmptyArtCanvas
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.example.vaku.R
import com.example.vaku.domain.model.MediaImage
import com.example.vaku.ui.theme.Mint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import androidx.annotation.DrawableRes
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.sp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.ui.input.pointer.positionChange
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.sqrt

private val EditorPanel = Color(0xFF1C1C1E)
private const val MIN_CROP = 0.1f   // the crop box never gets smaller than 10% of the photo

private enum class EditTool(val label: String, @DrawableRes val icon: Int, val min: Float = -1f) {
    Crop("Crop", R.drawable.rounded_crop_24),
    Exposure("Exposure", R.drawable.rounded_exposure_24),
    Brilliance("Brilliance", R.drawable.rounded_brilliance_24),
    Highlights("Highlights", R.drawable.rounded_highlights_24),
    Shadows("Shadows", R.drawable.rounded_shadows_24),
    Contrast("Contrast", R.drawable.rounded_contrast_24),
    Brightness("Brightness", R.drawable.rounded_brightness_24),
    Saturation("Saturation", R.drawable.rounded_water_drop_24),
    Vibrance("Vibrance", R.drawable.rounded_vibrance_24),
    Warmth("Warmth", R.drawable.rounded_thermostat_24),
    Tint("Tint", R.drawable.rounded_tint_24),
    Sharpness("Sharpness", R.drawable.rounded_sharpness_24),
    Definition("Definition", R.drawable.rounded_definition_24),
    NoiseReduction("Noise reduction", R.drawable.rounded_noise_24, min = 0f),
    Vignette("Vignette", R.drawable.rounded_vignette_24),
    Filters("Filters", R.drawable.rounded_auto_awesome_24),
}

/** The three groups on the bottom row. Adjust opens up into the sliders in [AdjustTools]. */
private enum class MainTool(val label: String, @DrawableRes val icon: Int) {
    Crop("Crop", R.drawable.rounded_crop_24),
    Adjust("Adjust", R.drawable.rounded_photo_edit_24),
    Filters("Filters", R.drawable.rounded_auto_awesome_24),
}

/** The sliders inside Adjust, in the order they are shown. */
private val AdjustTools = listOf(
    EditTool.Exposure, EditTool.Brilliance, EditTool.Highlights, EditTool.Shadows,
    EditTool.Contrast, EditTool.Brightness, EditTool.Saturation, EditTool.Vibrance,
    EditTool.Warmth, EditTool.Tint, EditTool.Sharpness, EditTool.Definition,
    EditTool.NoiseReduction, EditTool.Vignette,
)

/** The value a dial tool controls (-1..1, or 0..1 where [EditTool.min] is 0). Crop and Filters have none. */
private fun EditState.valueOf(t: EditTool): Float = when (t) {
    EditTool.Exposure -> exposure
    EditTool.Brilliance -> brilliance
    EditTool.Highlights -> highlights
    EditTool.Shadows -> shadows
    EditTool.Contrast -> contrast
    EditTool.Brightness -> brightness
    EditTool.Saturation -> saturation
    EditTool.Vibrance -> vibrance
    EditTool.Warmth -> warmth
    EditTool.Tint -> tint
    EditTool.Sharpness -> sharpness
    EditTool.Definition -> definition
    EditTool.NoiseReduction -> noiseReduction
    EditTool.Vignette -> vignette
    else -> 0f
}

private fun EditState.withValue(t: EditTool, v: Float): EditState = when (t) {
    EditTool.Exposure -> copy(exposure = v)
    EditTool.Brilliance -> copy(brilliance = v)
    EditTool.Highlights -> copy(highlights = v)
    EditTool.Shadows -> copy(shadows = v)
    EditTool.Contrast -> copy(contrast = v)
    EditTool.Brightness -> copy(brightness = v)
    EditTool.Saturation -> copy(saturation = v)
    EditTool.Vibrance -> copy(vibrance = v)
    EditTool.Warmth -> copy(warmth = v)
    EditTool.Tint -> copy(tint = v)
    EditTool.Sharpness -> copy(sharpness = v)
    EditTool.Definition -> copy(definition = v)
    EditTool.NoiseReduction -> copy(noiseReduction = v)
    EditTool.Vignette -> copy(vignette = v)
    else -> this
}

private enum class CropHandle(
    val left: Boolean = false, val right: Boolean = false, val top: Boolean = false, val bottom: Boolean = false,
) {
    TL(left = true, top = true), T(top = true), TR(right = true, top = true),
    L(left = true), R(right = true),
    BL(left = true, bottom = true), B(bottom = true), BR(right = true, bottom = true),
    Move;

    val isCorner get() = (left || right) && (top || bottom)
}

/** Where the picture is drawn on screen, and the size of the (turned) photo it shows. */
private class EditGeometry(val dst: Rect, val tw: Int, val th: Int)

/**
 * Full-screen photo editor: crop / rotate / flip, light and colour sliders, filters.
 * Nothing is written until "Save copy": the original photo is never touched.
 */
@Composable
fun PhotoEditor(
    photo: MediaImage,
    onDismiss: () -> Unit,
    onResult: (String) -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current

    var source by remember { mutableStateOf<Bitmap?>(null) }
    var decodeFailed by remember { mutableStateOf(false) }
    LaunchedEffect(photo.uri) {
        val bmp = withContext(Dispatchers.IO) {
            try { decodeUpright(context, photo.uri, EDIT_PREVIEW_SIDE) } catch (_: Exception) { null } catch (_: OutOfMemoryError) { null }
        }
        source = bmp
        decodeFailed = bmp == null
    }

    var state by remember { mutableStateOf(EditState()) }
    var mainTool by remember { mutableStateOf(MainTool.Crop) }
    var adjustTool by remember { mutableStateOf(EditTool.Exposure) }
    var autoApplied by remember { mutableStateOf<AutoAdjust?>(null) }   // what Auto last chose
    var autoBusy by remember { mutableStateOf(false) }
    val adjustScroll = rememberScrollState()   // kept here so the strip stays where it was when Adjust is closed and opened again
    var cameFrom by remember { mutableStateOf(MainTool.Crop) }   // where Back from Adjust goes
    val tool = when (mainTool) {
        MainTool.Crop -> EditTool.Crop
        MainTool.Filters -> EditTool.Filters
        MainTool.Adjust -> adjustTool
    }
    var comparing by remember { mutableStateOf(false) }   // finger held on the photo: show the original colours
    var askSave by remember { mutableStateOf(false) }
    var askDiscard by remember { mutableStateOf(false) }
    var keepInfo by remember { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var box by remember { mutableStateOf(IntSize.Zero) }

    // Undo / redo: every finished change is one step: a tap (rotate, flip, shape, filter, reset)
    // or one whole drag (the crop box, a slider)
    val undoStack = remember { mutableStateListOf<EditState>() }
    val redoStack = remember { mutableStateListOf<EditState>() }
    var gestureStart by remember { mutableStateOf<EditState?>(null) }   // how it looked before the drag began

    // The photo as the person has turned it. Crop and colours are drawn on top of this.
    val turned = remember(source, state.rotation, state.flipped) { source?.let { transformed(it, state.rotation, state.flipped) } }
    val turnedImage = remember(turned) { turned?.asImageBitmap() }
    val thumb = remember(source) { source?.let { squareThumb(it, 200).asImageBitmap() } }

    val tw = turned?.width ?: 1
    val th = turned?.height ?: 1
    val cropMode = tool == EditTool.Crop

    // Highlights, shadows, sharpness and the like can't be done by a colour matrix: they are worked out on a
    // background thread and the result is drawn instead of the plain photo. Only the newest slider position
    // matters, so an older pass is dropped as soon as a newer one starts.
    var detailImage by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(turned) {
        val bmp = turned
        detailImage = null
        if (bmp == null) return@LaunchedEffect
        var processor: DetailProcessor? = null
        val pool = arrayOfNulls<Bitmap>(3)   // three buffers in turn: one is shown while the next is being filled
        var slot = 0
        snapshotFlow { state.detail() }.collectLatest { d ->
            if (d.isIdentity) {
                detailImage = null
                return@collectLatest
            }
            try {
                val target = pool[slot] ?: Bitmap.createBitmap(bmp.width, bmp.height, Bitmap.Config.ARGB_8888).also { pool[slot] = it }
                val done = withContext(Dispatchers.Default) {
                    val p = processor ?: DetailProcessor(bmp).also { processor = it }
                    p.render(d, target) { !isActive }
                }
                if (done) {
                    detailImage = target.asImageBitmap()
                    slot = (slot + 1) % pool.size
                }
            } catch (_: OutOfMemoryError) {
                detailImage = null
            }
        }
    }

    val colorFilter = remember(state.filter, state.filterStrength, state.brightness, state.contrast, state.saturation, state.warmth, state.tint) {
        ColorFilter.colorMatrix(ComposeColorMatrix(state.colorMatrixValues()))
    }
    val shownFilter = if (comparing) null else colorFilter

    // Where the picture sits: the whole photo while cropping, only the kept part otherwise
    val pad = with(density) { 16.dp.toPx() }
    val contentW = if (cropMode) tw.toFloat() else (state.crop.width * tw).coerceAtLeast(1f)
    val contentH = if (cropMode) th.toFloat() else (state.crop.height * th).coerceAtLeast(1f)
    val fit = min((box.width - 2 * pad) / contentW, (box.height - 2 * pad) / contentH).coerceAtLeast(0.01f)
    val dw = contentW * fit
    val dh = contentH * fit
    val dst = Rect(Offset((box.width - dw) / 2f, (box.height - dh) / 2f), Size(dw, dh))
    val geometry by rememberUpdatedState(EditGeometry(dst, tw, th))

    // ── History ──

    fun pushHistory(before: EditState) {
        if (before == state) return
        undoStack.add(before)
        if (undoStack.size > 50) undoStack.removeAt(0)
        redoStack.clear()
    }

    /** One tap = one step. */
    fun change(block: () -> Unit) {
        val before = state
        block()
        pushHistory(before)
    }

    /**
     * Auto: look at the photo and set the sliders it controls, as one step you can undo. While those sliders still
     * hold what Auto chose, tapping it again switches them all off.
     */
    fun toggleAuto() {
        if (autoBusy) return
        val applied = autoApplied
        if (applied != null && state.matchesAuto(applied)) {
            change { state = state.withoutAuto() }
            return
        }
        val bmp = turned ?: return
        val crop = state.crop
        autoBusy = true
        scope.launch {
            val result = try {
                withContext(Dispatchers.Default) { analyzeAuto(bmp, crop) }
            } catch (_: Exception) { null }
            autoBusy = false
            when {
                result == null -> onResult("Couldn't check this photo")
                result.isNothing -> onResult("This photo already looks balanced")
                else -> {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    change { state = state.withAuto(result) }
                    autoApplied = result
                }
            }
        }
    }

    /** A drag = one step, however many small moves it has: remembered when it starts, stored when it ends. */
    fun beginGesture() { if (gestureStart == null) gestureStart = state }
    fun endGesture() {
        gestureStart?.let { pushHistory(it) }
        gestureStart = null
    }

    fun undo() {
        if (undoStack.isEmpty() || gestureStart != null) return
        redoStack.add(state)
        state = undoStack.removeAt(undoStack.lastIndex)
    }

    fun redo() {
        if (redoStack.isEmpty() || gestureStart != null) return
        undoStack.add(state)
        state = redoStack.removeAt(redoStack.lastIndex)
    }

    // ── Edits ──

    fun lockedRatio(s: EditState): Float? = when (s.ratio) {
        CropRatio.Free -> null
        CropRatio.Original -> tw.toFloat() / th
        else -> s.ratio.value
    }

    fun pickRatio(ratio: CropRatio) {
        val s = state.copy(ratio = ratio)
        val r = lockedRatio(s)
        state = if (r != null) s.copy(crop = fitRatio(s.crop, r, tw, th)) else s
    }

    fun rotate() {
        val c = state.crop
        val s = state.copy(rotation = (state.rotation + 1) % 4, crop = Crop(1f - c.b, c.l, 1f - c.t, c.r))
        // Turning swaps width and height, so a locked shape has to be fitted again
        val newW = if (s.rotation % 2 != 0) source?.height ?: 1 else source?.width ?: 1
        val newH = if (s.rotation % 2 != 0) source?.width ?: 1 else source?.height ?: 1
        val r = when (s.ratio) {
            CropRatio.Free -> null
            CropRatio.Original -> newW.toFloat() / newH
            else -> s.ratio.value
        }
        state = if (r != null) s.copy(crop = fitRatio(s.crop, r, newW, newH)) else s
    }

    fun flip() {
        // A mirror seen on screen = mirror the source AND turn the other way
        val c = state.crop
        state = state.copy(
            flipped = !state.flipped,
            straighten = -state.straighten,
            rotation = (4 - state.rotation) % 4,
            crop = Crop(1f - c.r, c.t, 1f - c.l, c.b),
        )
    }

    fun tryClose() {
        if (saving) return
        if (state.hasChanges) askDiscard = true else onDismiss()
    }

    fun save() {
        askSave = false
        saving = true
        val snapshot = state
        scope.launch {
            val result = withContext(Dispatchers.IO) { saveEditedCopy(context, photo, snapshot, keepInfo) }
            saving = false
            result.onSuccess {
                onResult("Saved a copy")
                onDismiss()
            }.onFailure { onResult(it.message ?: "Couldn't save the edited photo") }
        }
    }

    Dialog(
        onDismissRequest = { tryClose() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        // Same full-screen window as the photo viewer and the wallpaper editor
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            dialogWindow?.let { w ->
                w.setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT)
                WindowCompat.setDecorFitsSystemWindows(w, false)
                w.statusBarColor = android.graphics.Color.TRANSPARENT
                w.navigationBarColor = android.graphics.Color.TRANSPARENT
                if (Build.VERSION.SDK_INT >= 28) {
                    w.attributes = w.attributes.also {
                        it.layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    }
                }
                WindowCompat.getInsetsController(w, w.decorView).apply {
                    isAppearanceLightStatusBars = false
                    isAppearanceLightNavigationBars = false
                }
            }
        }

        Box(Modifier.fillMaxSize().background(Color.Black)) {
            Column(Modifier.fillMaxSize()) {

                // ── Top: close · reset · save ──
                Row(
                    Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        Modifier.size(40.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f)).clickable(enabled = !saving) { tryClose() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(painterResource(R.drawable.rounded_close_24), "Close", Modifier.size(20.dp), tint = Color.White)
                    }
                    EditorIconButton(R.drawable.rounded_undo_24, "Undo", undoStack.isNotEmpty() && !saving) { undo() }
                    EditorIconButton(R.drawable.rounded_redo_24, "Redo", redoStack.isNotEmpty() && !saving) { redo() }
                    Spacer(Modifier.weight(1f))
                    if (state.hasChanges && !saving) {
                        EditorPill("Reset", Color.White.copy(alpha = 0.12f), Color.White, true) { change { state = EditState() } }
                    }
                    EditorPill("Save", Mint, Color.Black, state.hasChanges && !saving) { askSave = true }
                }

                // ── Picture ──
                Box(Modifier.weight(1f).fillMaxWidth().onSizeChanged { box = it }) {
                    val image = turnedImage
                    if (image != null) {
                        // Holding a finger on the photo shows it as it was: no colours, no per-pixel changes, no vignette
                        val shownImage = if (comparing) image else (detailImage ?: image)
                        Canvas(
                            Modifier
                                .fillMaxSize()
                                .pointerInput(cropMode, image) {
                                    if (!cropMode) return@pointerInput
                                    var handle: CropHandle? = null
                                    val slop = 30.dp.toPx()
                                    detectDragGestures(
                                        onDragStart = { p ->
                                            handle = hitCrop(p, state.crop, geometry.dst, slop, lockedRatio(state) != null)
                                            if (handle != null) beginGesture()
                                        },
                                        onDragEnd = { handle = null; endGesture() },
                                        onDragCancel = { handle = null; endGesture() },
                                        onDrag = { change, drag ->
                                            val h = handle ?: return@detectDragGestures
                                            change.consume()
                                            val g = geometry
                                            state = state.copy(
                                                crop = dragCrop(h, state.crop, drag.x / g.dst.width, drag.y / g.dst.height, lockedRatio(state), g.tw, g.th),
                                            )
                                        },
                                    )
                                }
                                .pointerInput(cropMode, image) {
                                    // Hold a finger on the photo to see it as it was
                                    if (cropMode) return@pointerInput
                                    detectTapGestures(onPress = {
                                        comparing = true
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        tryAwaitRelease()
                                        comparing = false
                                    })
                                },
                        ) {
                            val dstOffset = IntOffset(dst.left.roundToInt(), dst.top.roundToInt())
                            val dstSize = IntSize(dst.width.roundToInt().coerceAtLeast(1), dst.height.roundToInt().coerceAtLeast(1))
                            if (state.straighten != 0f) {
                                // Where the whole photo frame sits on screen (while cropping that is the picture itself)
                                val frameW = tw * fit
                                val frameH = th * fit
                                val frameLeft = if (cropMode) dst.left else dst.left - state.crop.l * frameW
                                val frameTop = if (cropMode) dst.top else dst.top - state.crop.t * frameH
                                val frameCentre = Offset(frameLeft + frameW / 2f, frameTop + frameH / 2f)
                                val k = straightenScale(state.straighten, tw, th)
                                clipRect(dst.left, dst.top, dst.right, dst.bottom) {
                                    withTransform({
                                        rotate(state.straighten, frameCentre)
                                        scale(k, k, frameCentre)
                                    }) {
                                        drawImage(shownImage,
                                            dstOffset = IntOffset(frameLeft.roundToInt(), frameTop.roundToInt()),
                                            dstSize = IntSize(frameW.roundToInt().coerceAtLeast(1), frameH.roundToInt().coerceAtLeast(1)),
                                            colorFilter = shownFilter,
                                            filterQuality = FilterQuality.Medium,
                                        )
                                    }
                                }
                                if (cropMode) drawCropOverlay(dst, state.crop, lockedRatio(state) == null)
                            } else if (cropMode) {
                                drawImage(shownImage, dstOffset = dstOffset, dstSize = dstSize, colorFilter = shownFilter, filterQuality = FilterQuality.Medium)
                                drawCropOverlay(dst, state.crop, lockedRatio(state) == null)
                            } else {
                                drawImage(shownImage,
                                    srcOffset = IntOffset((state.crop.l * tw).roundToInt(), (state.crop.t * th).roundToInt()),
                                    srcSize = IntSize(
                                        (state.crop.width * tw).roundToInt().coerceIn(1, tw),
                                        (state.crop.height * th).roundToInt().coerceIn(1, th),
                                    ),
                                    dstOffset = dstOffset,
                                    dstSize = dstSize,
                                    colorFilter = shownFilter,
                                    filterQuality = FilterQuality.Medium,
                                )
                            }
                            if (!cropMode && !comparing) drawVignette(dst, state.vignette)
                        }
                    } else if (decodeFailed) {
                        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                            EmptyArtCanvas(EmptyArt.BrokenPhoto, width = 150.dp, onBlack = true)
                            Text("Couldn't open this photo", color = Color.White, style = MaterialTheme.typography.bodyLarge)
                        }
                    } else {
                        CircularProgressIndicator(Modifier.align(Alignment.Center).size(32.dp), color = Mint, strokeWidth = 3.dp)
                    }
                    if (comparing) {
                        Text(
                            "Original",
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 12.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.6f))
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                        )
                    }
                }

                // ── Bottom: one tool at a time ──
                if (turnedImage != null) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                            .background(EditorPanel)
                            .navigationBarsPadding()
                            .padding(top = 18.dp, bottom = 12.dp),
                    ) {
                        Box(Modifier.fillMaxWidth().height(172.dp), contentAlignment = Alignment.Center) {
                            when (tool) {
                                EditTool.Crop -> CropTools(
                                    ratio = state.ratio,
                                    onRatio = { r -> change { pickRatio(r) } },
                                    onRotate = { change { rotate() } },
                                    onFlip = { change { flip() } },
                                    angle = state.straighten,
                                    onAngleStart = { beginGesture() },
                                    onAngle = { state = state.copy(straighten = (it * 2f).roundToInt() / 2f) },
                                    onAngleFinished = { endGesture() },
                                    onAngleReset = { change { state = state.copy(straighten = 0f) } },
                                )
                                EditTool.Filters -> FilterTools(
                                    thumb = thumb,
                                    selected = state.filter,
                                    strength = state.filterStrength,
                                    onPick = { f -> change { state = state.copy(filter = f, filterStrength = 1f) } },
                                    onStrengthStart = { beginGesture() },
                                    onStrength = { state = state.copy(filterStrength = it) },
                                    onFinished = { endGesture() },
                                    onStrengthReset = { change { state = state.copy(filterStrength = 1f) } },
                                )
                                else -> DialTool(
                                    tool = tool,
                                    value = state.valueOf(tool),
                                    onStart = { beginGesture() },
                                    onChange = { state = state.withValue(tool, it) },
                                    onFinished = { endGesture() },
                                    onReset = { change { state = state.withValue(tool, 0f) } },
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Crossfade(targetState = mainTool == MainTool.Adjust, label = "tools") { inAdjust ->
                            if (inAdjust) {
                                AdjustStrip(
                                    adjustTool, adjustScroll,
                                    autoOn = autoApplied?.let { state.matchesAuto(it) } == true,
                                    onAuto = { toggleAuto() },
                                    onBack = { mainTool = cameFrom },
                                    onPick = { adjustTool = it },
                                )
                            } else {
                                MainStrip(mainTool) { m ->
                                    if (m == MainTool.Adjust) cameFrom = mainTool
                                    mainTool = m
                                }
                            }
                        }
                    }
                }
            }

            if (saving) {
                Box(
                    Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)).clickable(enabled = false) {},
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(Modifier.size(36.dp), color = Mint, strokeWidth = 3.dp)
                        Spacer(Modifier.height(14.dp))
                        Text("Saving…", color = Color.White, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }

    if (askSave) {
        EditorDialog(
            title = "Save a copy",
            message = "Your edits are saved as a new photo. The original stays exactly as it is.",
            confirmLabel = "Save",
            confirmColor = Mint,
            confirmTextColor = Color.Black,
            onConfirm = { save() },
            onCancel = { askSave = false },
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.White.copy(alpha = 0.08f))
                    .clickable { keepInfo = !keepInfo }
                    .padding(start = 16.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Keep location and camera info", color = Color.White, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Switch(
                    checked = keepInfo,
                    onCheckedChange = { keepInfo = it },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.Black,
                        checkedTrackColor = Mint,
                        uncheckedThumbColor = Color.White.copy(alpha = 0.8f),
                        uncheckedTrackColor = Color.White.copy(alpha = 0.2f),
                        uncheckedBorderColor = Color.Transparent,
                    ),
                )
            }
        }
    }

    if (askDiscard) {
        EditorDialog(
            title = "Discard your edits?",
            message = "The changes you made to this photo won't be saved.",
            confirmLabel = "Discard",
            confirmColor = Color(0xFFFF6B6B),
            confirmTextColor = Color.Black,
            onConfirm = { askDiscard = false; onDismiss() },
            onCancel = { askDiscard = false },
        )
    }
}

// ───────────────────────────── tools ─────────────────────────────

/** Crop · Adjust · Filters. */
@Composable
private fun MainStrip(selected: MainTool, onPick: (MainTool) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterHorizontally),
    ) {
        MainTool.entries.forEach { t ->
            RoundTool(t.icon, t.label, t == selected, Modifier.width(64.dp)) { onPick(t) }
        }
    }
}

/** What Adjust opens into: Back and Auto stay put, then every slider in a row that scrolls sideways. */
@Composable
private fun AdjustStrip(
    selected: EditTool,
    scroll: androidx.compose.foundation.ScrollState,
    autoOn: Boolean,
    onAuto: () -> Unit,
    onBack: () -> Unit,
    onPick: (EditTool) -> Unit,
) {
    Row(Modifier.fillMaxWidth().padding(start = 8.dp)) {
        RoundTool(R.drawable.rounded_arrow_back_ios_24, "Back", false, Modifier.width(64.dp), onClick = onBack)
        RoundTool(R.drawable.rounded_auto_adjust_24, "Auto", autoOn, Modifier.width(64.dp), onClick = onAuto)
        Box(Modifier.padding(vertical = 8.dp).width(1.dp).height(30.dp).background(Color.White.copy(alpha = 0.15f)))
        Row(Modifier.weight(1f).horizontalScroll(scroll).padding(end = 8.dp)) {
            AdjustTools.forEach { t ->
                RoundTool(t.icon, t.label, t == selected, Modifier.width(72.dp)) { onPick(t) }
            }
        }
    }
}

/** A circular icon button with its name underneath. Mint tint when it is the active tool. */
@Composable
private fun RoundTool(
    @DrawableRes icon: Int,
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(if (selected) Mint.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.1f))
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(icon), label, Modifier.size(22.dp), tint = if (selected) Mint else Color.White)
        }
        Spacer(Modifier.height(5.dp))
        Text(
            label,
            color = if (selected) Mint else Color.White.copy(alpha = 0.6f),
            style = MaterialTheme.typography.labelMedium,
            textAlign = TextAlign.Center,
            maxLines = 2,
        )
    }
}

/** Any Adjust slider: the name, a big number, and a ruler to swipe. Double-tap the ruler to reset. */
@Composable
private fun DialTool(
    tool: EditTool,
    value: Float,
    onStart: () -> Unit,
    onChange: (Float) -> Unit,
    onFinished: () -> Unit,
    onReset: () -> Unit,
) {
    val shown = (value * 100).roundToInt()
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(tool.label, color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.labelMedium)
        Text(
            if (shown > 0 && tool.min < 0f) "+$shown" else "$shown",
            color = if (shown == 0) Color.White else Mint,
            fontSize = 32.sp,
            fontWeight = FontWeight.Medium,
        )
        Spacer(Modifier.height(8.dp))
        RulerDial(value, tool.min..1f, onChange, onStart, onFinished, onReset)
    }
}

/**
 * A ruler that slides under a fixed mint pointer. [stepsPerSide] steps run from zero to the end of [range] (-1..1 or 0..1).
 * Every tick you pass gives a very light tap; zero and the two ends give one slightly firmer tap.
 * Ticks stand on one baseline and only grow upward near the pointer. Let go and the ruler springs onto the
 * nearest whole step.
 */
@Composable
private fun RulerDial(
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    onStart: () -> Unit,
    onFinished: () -> Unit,
    onReset: () -> Unit,
    enabled: Boolean = true,
    stepsPerSide: Int = 100,
) {
    val current by rememberUpdatedState(value)
    // The touch handlers below are set up once and keep running while the tool changes, so they must always
    // call the newest callbacks, not the ones from the first tool that was shown
    val latestOnChange by rememberUpdatedState(onChange)
    val latestOnStart by rememberUpdatedState(onStart)
    val latestOnFinished by rememberUpdatedState(onFinished)
    val latestOnReset by rememberUpdatedState(onReset)
    val scope = rememberCoroutineScope()
    // 1 right after a tick goes by, then eases back to 0. The pointer swells with it.
    val kick = remember { Animatable(0f) }
    val stepPx = with(LocalDensity.current) { 5.dp.toPx() }
    val lo = (range.start * stepsPerSide).roundToInt()
    val hi = (range.endInclusive * stepsPerSide).roundToInt()

    // Moves the ruler from one value to another
    fun moveTo(from: Float, to: Float) {
        if (from == to) return
        val a = from * stepsPerSide
        val b = to * stepsPerSide
        val tick = floor(a / 2f) != floor(b / 2f)
        if (tick) scope.launch { kick.snapTo(0.9f); kick.animateTo(0f, tween(140)) }
        latestOnChange(to)
    }

    Canvas(
        Modifier
            .fillMaxWidth()
            .height(50.dp)
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures(onDoubleTap = { latestOnReset() })
            }
            .pointerInput(enabled, lo, hi, stepsPerSide) {
                if (!enabled) return@pointerInput
                coroutineScope {
                    val sc = this
                    var settle: Job? = null
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        // Touching a coasting ruler stops it. That swipe is still open (onFinished has not run yet)
                        val coasting = settle?.isActive == true
                        settle?.cancel()
                        var acc = current
                        val slop = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
                        if (slop == null) {
                            if (coasting) latestOnFinished()
                            return@awaitEachGesture
                        }
                        if (!coasting) latestOnStart()
                        horizontalDrag(slop.id) { change ->
                            val dx = change.positionChange().x
                            change.consume()
                            val before = acc
                            // The ruler follows the finger, so moving right reads a lower number
                            acc = (acc - dx / stepPx / stepsPerSide).coerceIn(range.start, range.endInclusive)
                            moveTo(before, acc)
                        }
                        val from = acc
                        settle = sc.launch {
                            val anim = Animatable(from).apply { updateBounds(range.start, range.endInclusive) }
                            var last = from
                            val target = (anim.value * stepsPerSide).roundToInt() / stepsPerSide.toFloat()
                            if (target != anim.value) {
                                anim.animateTo(target, spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMedium)) {
                                    moveTo(last, anim.value)
                                    last = anim.value
                                }
                            }
                            latestOnFinished()
                        }
                    }
                }
            },
    ) {
        val cx = size.width / 2f
        val baseY = size.height - 6.dp.toPx()
        val topLimit = 2.dp.toPx()
        val steps = current * stepsPerSide
        val k = kick.value
        for (u in lo..hi step 2) {
            val x = cx + (u - steps) * stepPx
            if (x < -4f || x > size.width + 4f) continue
            val major = u % 50 == 0
            val dist = abs(x - cx)
            val near = exp(-(dist / 9.dp.toPx()).let { it * it })
            val nearMajor = exp(-(dist / 10.5.dp.toPx()).let { it * it })
            // Every tick stands on the same baseline; growing only moves the top edge up
            val length = (if (major) 16.dp else 14.dp).toPx() + near * 6.dp.toPx() + (if (major) nearMajor * 4.dp.toPx() else 0f)
            val fade = (1f - dist / cx).coerceIn(0f, 1f)
            drawLine(
                Color.White.copy(alpha = (0.15f + 0.55f * fade) * (if (major) 1f else 0.8f)),
                Offset(x, baseY - length), Offset(x, baseY),
                1.5.dp.toPx(), StrokeCap.Round,
            )
        }
        val pointerLength = 28.dp.toPx() + k * 5.dp.toPx()
        drawLine(
            Mint,
            Offset(cx, max(topLimit, baseY - pointerLength)), Offset(cx, baseY),
            2.dp.toPx() + k * 3.2.dp.toPx(), StrokeCap.Round,
        )
    }
}

@Composable
private fun CropTools(
    ratio: CropRatio,
    onRatio: (CropRatio) -> Unit,
    onRotate: () -> Unit,
    onFlip: () -> Unit,
    angle: Float,
    onAngleStart: () -> Unit,
    onAngle: (Float) -> Unit,
    onAngleFinished: () -> Unit,
    onAngleReset: () -> Unit,
) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CropRatio.entries.forEach { r -> RatioChip(r.label, r == ratio) { onRatio(r) } }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            RoundTool(R.drawable.rounded_rotate_24, "Rotate", false, Modifier.width(56.dp), onClick = onRotate)
            // Straighten: -45° to +45° in half-degree steps
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Straighten", color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.labelMedium)
                    Text(
                        if (angle == 0f) "0°" else "%+.1f°".format(angle),
                        color = if (angle == 0f) Color.White else Mint,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium,
                    )
                }
                RulerDial(
                    value = angle / 45f,
                    range = -1f..1f,
                    onChange = { onAngle(it * 45f) },
                    onStart = onAngleStart,
                    onFinished = onAngleFinished,
                    onReset = onAngleReset,
                    stepsPerSide = 90,
                )
            }
            RoundTool(R.drawable.rounded_flip_24, "Flip", false, Modifier.width(56.dp), onClick = onFlip)
        }
    }
}

@Composable
private fun RatioChip(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .height(34.dp)
            .clip(CircleShape)
            .background(if (selected) Mint else Color.White.copy(alpha = 0.12f))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = if (selected) Color.Black else Color.White,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
        )
    }
}

/** Filter cards, and under them a ruler for how strongly the picked filter is applied. */
@Composable
private fun FilterTools(
    thumb: ImageBitmap?,
    selected: PhotoFilter,
    strength: Float,
    onPick: (PhotoFilter) -> Unit,
    onStrengthStart: () -> Unit,
    onStrength: (Float) -> Unit,
    onFinished: () -> Unit,
    onStrengthReset: () -> Unit,
) {
    val active = selected != PhotoFilter.None
    Column(Modifier.fillMaxWidth()) {
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(PhotoFilter.entries.toList()) { f ->
                val on = f == selected
                val shape = RoundedCornerShape(16.dp)
                Box(
                    Modifier
                        .size(width = 68.dp, height = 96.dp)
                        .clip(shape)
                        .border(if (on) 2.5.dp else 1.dp, if (on) Mint else Color.White.copy(alpha = 0.15f), shape)
                        .clickable { onPick(f) },
                ) {
                    if (thumb != null) {
                        Image(
                            bitmap = thumb,
                            contentDescription = f.label,
                            contentScale = ContentScale.Crop,
                            colorFilter = ColorFilter.colorMatrix(ComposeColorMatrix(filterMatrixValues(f))),
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    Text(
                        f.label,
                        color = if (on) Mint else Color.White,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .background(Color.Black.copy(alpha = 0.55f))
                            .padding(vertical = 5.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Column(Modifier.fillMaxWidth().alpha(if (active) 1f else 0.35f), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Intensity", color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.labelMedium)
                Text(
                    (strength * 100).roundToInt().toString(),
                    color = if (active) Mint else Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium,
                )
            }
            RulerDial(strength, 0f..1f, onStrength, onStrengthStart, onFinished, onStrengthReset, enabled = active)
        }
    }
}

/** A round icon button for the top bar (undo / redo). Dimmed while there is nothing to undo or redo. */
@Composable
private fun EditorIconButton(@androidx.annotation.DrawableRes iconRes: Int, description: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = if (enabled) 0.12f else 0.06f))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(iconRes), description, Modifier.size(20.dp), tint = Color.White.copy(alpha = if (enabled) 1f else 0.35f))
    }
}

@Composable
private fun EditorPill(
    text: String,
    container: Color,
    content: Color,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier
            .height(44.dp)
            .clip(CircleShape)
            .background(if (enabled) container else container.copy(alpha = 0.35f))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = if (enabled) content else content.copy(alpha = 0.6f), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
    }
}

/** Same look as the viewer's confirm dialogs: dark rounded card, thin rim, pill buttons. */
@Composable
private fun EditorDialog(
    title: String,
    message: String,
    confirmLabel: String,
    confirmColor: Color,
    confirmTextColor: Color,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    extra: (@Composable () -> Unit)? = null,
) {
    Dialog(onDismissRequest = onCancel) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(EditorPanel)
                .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(28.dp))
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.size(52.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.1f)), contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.rounded_photo_edit_24), null, Modifier.size(24.dp), tint = Color.White)
            }
            Spacer(Modifier.height(16.dp))
            Text(title, color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Text(message, color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
            if (extra != null) {
                Spacer(Modifier.height(16.dp))
                extra()
            }
            Spacer(Modifier.height(24.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    Modifier.weight(1f).height(48.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.1f)).clickable(onClick = onCancel),
                    contentAlignment = Alignment.Center,
                ) { Text("Cancel", color = Color.White, style = MaterialTheme.typography.labelLarge) }
                Box(
                    Modifier.weight(1f).height(48.dp).clip(CircleShape).background(confirmColor).clickable(onClick = onConfirm),
                    contentAlignment = Alignment.Center,
                ) { Text(confirmLabel, color = confirmTextColor, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}

// ───────────────────────────── vignette ─────────────────────────────

/** Dark (or light) edges over the picture at [dst]: an ellipse through the corners, so it follows the shape of the picture. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawVignette(dst: Rect, strength: Float) {
    val look = vignetteLook(strength) ?: return
    val tint = if (look.lightens) Color.White else Color.Black
    val stops = Array(look.positions.size) { look.positions[it] to tint.copy(alpha = look.alphas[it]) }
    val brush = Brush.radialGradient(colorStops = stops, center = Offset.Zero, radius = dst.width / sqrt(2f))
    clipRect(dst.left, dst.top, dst.right, dst.bottom) {
        withTransform({
            translate(dst.center.x, dst.center.y)
            scale(1f, dst.height / dst.width, Offset.Zero)
        }) {
            drawRect(brush, topLeft = Offset(-dst.width / 2f, -dst.width / 2f), size = Size(dst.width, dst.width))
        }
    }
}

// ───────────────────────────── crop box ─────────────────────────────

/** Dimmed outside, white frame, thirds grid, corner brackets (and edge bars when the shape is free). */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCropOverlay(dst: Rect, crop: Crop, showEdgeBars: Boolean) {
    val l = dst.left + crop.l * dst.width
    val t = dst.top + crop.t * dst.height
    val r = dst.left + crop.r * dst.width
    val b = dst.top + crop.b * dst.height
    val dim = Color.Black.copy(alpha = 0.55f)

    drawRect(dim, Offset(dst.left, dst.top), Size(dst.width, t - dst.top))
    drawRect(dim, Offset(dst.left, b), Size(dst.width, dst.bottom - b))
    drawRect(dim, Offset(dst.left, t), Size(l - dst.left, b - t))
    drawRect(dim, Offset(r, t), Size(dst.right - r, b - t))

    drawRect(Color.White, Offset(l, t), Size(r - l, b - t), style = Stroke(1.5.dp.toPx()))
    val grid = Color.White.copy(alpha = 0.35f)
    val g = 1.dp.toPx()
    for (i in 1..2) {
        val x = l + (r - l) * i / 3f
        val y = t + (b - t) * i / 3f
        drawLine(grid, Offset(x, t), Offset(x, b), g)
        drawLine(grid, Offset(l, y), Offset(r, y), g)
    }

    val len = min(22.dp.toPx(), min(r - l, b - t) / 3f)
    val w = 4.dp.toPx()
    fun bracket(cx: Float, cy: Float, dx: Float, dy: Float) {
        drawLine(Color.White, Offset(cx, cy), Offset(cx + dx * len, cy), w, StrokeCap.Round)
        drawLine(Color.White, Offset(cx, cy), Offset(cx, cy + dy * len), w, StrokeCap.Round)
    }
    bracket(l, t, 1f, 1f); bracket(r, t, -1f, 1f); bracket(l, b, 1f, -1f); bracket(r, b, -1f, -1f)

    if (showEdgeBars) {
        val half = min(14.dp.toPx(), min(r - l, b - t) / 6f)
        val mx = (l + r) / 2f
        val my = (t + b) / 2f
        drawLine(Color.White, Offset(mx - half, t), Offset(mx + half, t), w, StrokeCap.Round)
        drawLine(Color.White, Offset(mx - half, b), Offset(mx + half, b), w, StrokeCap.Round)
        drawLine(Color.White, Offset(l, my - half), Offset(l, my + half), w, StrokeCap.Round)
        drawLine(Color.White, Offset(r, my - half), Offset(r, my + half), w, StrokeCap.Round)
    }
}

/** Which part of the crop box a finger landed on. Edges only count when the shape is free. */
private fun hitCrop(p: Offset, crop: Crop, dst: Rect, slop: Float, locked: Boolean): CropHandle? {
    val l = dst.left + crop.l * dst.width
    val t = dst.top + crop.t * dst.height
    val r = dst.left + crop.r * dst.width
    val b = dst.top + crop.b * dst.height

    val corners = listOf(
        CropHandle.TL to Offset(l, t), CropHandle.TR to Offset(r, t),
        CropHandle.BL to Offset(l, b), CropHandle.BR to Offset(r, b),
    )
    corners.filter { (_, o) -> (o - p).getDistance() <= slop }
        .minByOrNull { (_, o) -> (o - p).getDistance() }
        ?.let { return it.first }

    if (!locked) {
        if (abs(p.y - t) <= slop && p.x in l..r) return CropHandle.T
        if (abs(p.y - b) <= slop && p.x in l..r) return CropHandle.B
        if (abs(p.x - l) <= slop && p.y in t..b) return CropHandle.L
        if (abs(p.x - r) <= slop && p.y in t..b) return CropHandle.R
    }
    return if (p.x in l..r && p.y in t..b) CropHandle.Move else null
}

/**
 * Moves one handle by (dx, dy), given as fractions of the photo.
 * With a locked [ratio] (width / height in pixels) only corners resize, and the shape is kept.
 */
private fun dragCrop(handle: CropHandle, c: Crop, dx: Float, dy: Float, ratio: Float?, tw: Int, th: Int): Crop {
    if (handle == CropHandle.Move) {
        val w = c.width
        val h = c.height
        val l = (c.l + dx).coerceIn(0f, 1f - w)
        val t = (c.t + dy).coerceIn(0f, 1f - h)
        return Crop(l, t, l + w, t + h)
    }

    if (ratio == null || !handle.isCorner) {
        var l = c.l; var t = c.t; var r = c.r; var b = c.b
        if (handle.left) l = (c.l + dx).coerceIn(0f, c.r - MIN_CROP)
        if (handle.right) r = (c.r + dx).coerceIn(c.l + MIN_CROP, 1f)
        if (handle.top) t = (c.t + dy).coerceIn(0f, c.b - MIN_CROP)
        if (handle.bottom) b = (c.b + dy).coerceIn(c.t + MIN_CROP, 1f)
        return Crop(l, t, r, b)
    }

    // Locked shape, corner drag: the opposite corner stays where it is
    val anchorX = if (handle.left) c.r else c.l
    val anchorY = if (handle.top) c.b else c.t
    val movingX = (if (handle.left) c.l else c.r) + dx
    val movingY = (if (handle.top) c.t else c.b) + dy

    val roomX = if (handle.left) anchorX else 1f - anchorX        // how far the box can grow, as fractions
    val roomY = if (handle.top) anchorY else 1f - anchorY
    val maxW = min(roomX * tw, roomY * th * ratio)                // in pixels

    var w = max(abs(movingX - anchorX) * tw, abs(movingY - anchorY) * th * ratio)
    w = max(w, MIN_CROP * tw).coerceAtMost(maxW)
    val h = w / ratio

    val wn = w / tw
    val hn = h / th
    val l = if (handle.left) anchorX - wn else anchorX
    val t = if (handle.top) anchorY - hn else anchorY
    return Crop(l, t, l + wn, t + hn)
}

/** Largest box of the given shape inside [c], centred in it. [ratio] is width / height in pixels. */
private fun fitRatio(c: Crop, ratio: Float, tw: Int, th: Int): Crop {
    val boxW = c.width * tw
    val boxH = c.height * th
    var w = boxW
    var h = w / ratio
    if (h > boxH) { h = boxH; w = h * ratio }
    val wn = w / tw
    val hn = h / th
    val cx = (c.l + c.r) / 2f
    val cy = (c.t + c.b) / 2f
    val l = (cx - wn / 2f).coerceIn(0f, 1f - wn)
    val t = (cy - hn / 2f).coerceIn(0f, 1f - hn)
    return Crop(l, t, l + wn, t + hn)
}

/** A small centred square of the photo, for the filter previews. */
private fun squareThumb(src: Bitmap, side: Int): Bitmap {
    val s = min(src.width, src.height)
    val square = Bitmap.createBitmap(src, (src.width - s) / 2, (src.height - s) / 2, s, s)
    return Bitmap.createScaledBitmap(square, side, side, true)
}