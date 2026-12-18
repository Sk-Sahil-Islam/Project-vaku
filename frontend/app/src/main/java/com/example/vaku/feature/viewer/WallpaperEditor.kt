package com.example.vaku.feature.viewer

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.vaku.ui.components.EmptyArt
import com.example.vaku.ui.components.EmptyArtCanvas
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.exifinterface.media.ExifInterface
import com.example.vaku.R
import com.example.vaku.domain.model.MediaImage
import com.example.vaku.ui.theme.Mint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToInt

/** Biggest side of the decoded photo. Keeps memory sane while still leaving room to zoom in. */
private const val MAX_DECODE_SIDE = 4096
private const val MAX_USER_ZOOM = 6f

/**
 * "Set as wallpaper": the photo fills the whole screen, exactly like the wallpaper will look.
 * Pinch to zoom, drag to move it around (it can never leave an empty edge), double-tap to zoom,
 * then choose Home screen, Lock screen or both. What you see is what gets saved.
 */
@Composable
fun WallpaperEditor(
    photo: MediaImage,
    onDismiss: () -> Unit,
    onResult: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var decoded by remember { mutableStateOf<Bitmap?>(null) }
    var decodeFailed by remember { mutableStateOf(false) }
    LaunchedEffect(photo.uri) {
        val bitmap = withContext(Dispatchers.IO) { runCatching { decodeForWallpaper(context, photo.uri) }.getOrNull() }
        if (bitmap == null) decodeFailed = true else decoded = bitmap
    }

    var box by remember { mutableStateOf(IntSize.Zero) }
    var zoom by remember { mutableFloatStateOf(1f) }          // 1 = the photo just covers the screen
    var offset by remember { mutableStateOf(Offset.Zero) }    // how far the photo was dragged from the centre
    var choosing by remember { mutableStateOf(false) }
    var working by remember { mutableStateOf(false) }

    val bmp = decoded
    // Scale at which the photo exactly covers the screen: the minimum, so there is never an empty edge
    val base = if (bmp != null && box.width > 0) {
        max(box.width / bmp.width.toFloat(), box.height / bmp.height.toFloat())
    } else 1f

    fun clampOffset(o: Offset, z: Float): Offset {
        val b = bmp ?: return Offset.Zero
        val maxX = ((b.width * base * z - box.width) / 2f).coerceAtLeast(0f)
        val maxY = ((b.height * base * z - box.height) / 2f).coerceAtLeast(0f)
        return Offset(o.x.coerceIn(-maxX, maxX), o.y.coerceIn(-maxY, maxY))
    }

    fun apply(which: Int) {
        val b = bmp ?: return
        val z = zoom
        val o = offset
        val screen = box
        val scale = base * z
        working = true
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val manager = WallpaperManager.getInstance(context)
                    check(manager.isWallpaperSupported && manager.isSetWallpaperAllowed) { "not allowed" }
                    val crop = cropToScreen(b, scale, o, screen)
                    manager.setBitmap(crop, null, true, which)
                }.isSuccess
            }
            working = false
            onResult(if (ok) "Wallpaper set" else "Couldn't set the wallpaper")
            if (ok) onDismiss()
        }
    }

    Dialog(
        onDismissRequest = { if (!working) { if (choosing) choosing = false else onDismiss() } },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        // Same full-screen window setup as the photo viewer, so the editor is exactly the size of the screen
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            dialogWindow?.let { w ->
                w.setLayout(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                )
                WindowCompat.setDecorFitsSystemWindows(w, false)
                w.statusBarColor = android.graphics.Color.TRANSPARENT
                w.navigationBarColor = android.graphics.Color.TRANSPARENT
                if (Build.VERSION.SDK_INT >= 28) {
                    w.attributes = w.attributes.also {
                        it.layoutInDisplayCutoutMode =
                            android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    }
                }
                WindowCompat.getInsetsController(w, w.decorView).apply {
                    isAppearanceLightStatusBars = false
                    isAppearanceLightNavigationBars = false
                }
            }
        }

        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black)
                .onSizeChanged { box = it },
        ) {
            val image = remember(bmp) { bmp?.asImageBitmap() }

            if (image != null) {
                Canvas(
                    Modifier
                        .fillMaxSize()
                        .pointerInput(bmp, box) {
                            detectTransformGestures { centroid, pan, gestureZoom, _ ->
                                val newZoom = (zoom * gestureZoom).coerceIn(1f, MAX_USER_ZOOM)
                                val ratio = newZoom / zoom
                                val c = centroid - Offset(box.width / 2f, box.height / 2f)
                                offset = clampOffset((offset - c) * ratio + c + pan, newZoom)
                                zoom = newZoom
                            }
                        }
                        .pointerInput(bmp, box) {
                            detectTapGestures(onDoubleTap = { tap ->
                                val target = if (zoom > 1.05f) 1f else 2.5f
                                val ratio = target / zoom
                                val c = tap - Offset(box.width / 2f, box.height / 2f)
                                offset = clampOffset((offset - c) * ratio + c, target)
                                zoom = target
                            })
                        },
                ) {
                    val scale = base * zoom
                    val dw = (image.width * scale).roundToInt()
                    val dh = (image.height * scale).roundToInt()
                    drawImage(
                        image,
                        dstOffset = IntOffset(
                            ((size.width - dw) / 2f + offset.x).roundToInt(),
                            ((size.height - dh) / 2f + offset.y).roundToInt(),
                        ),
                        dstSize = IntSize(dw, dh),
                        filterQuality = FilterQuality.Medium,
                    )
                }
            } else if (decodeFailed) {
                Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                    EmptyArtCanvas(EmptyArt.BrokenPhoto, width = 150.dp, onBlack = true)
                    Text(
                        "Couldn't open this photo",
                        color = Color.White,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            } else {
                CircularProgressIndicator(Modifier.align(Alignment.Center).size(32.dp), color = Mint, strokeWidth = 3.dp)
            }

            // ── Top: close + hint ──
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.5f))
                        .clickable(enabled = !working, onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(painterResource(R.drawable.rounded_close_24), "Close", Modifier.size(22.dp), tint = Color.White)
                }
                if (image != null) {
                    Text(
                        "Pinch to zoom · drag to move",
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.5f))
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }
            }

            // ── Bottom: Set wallpaper → where? ──
            if (image != null) {
                Column(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (!choosing) {
                        WallpaperPill("Set wallpaper", Mint, Color.Black, enabled = !working, modifier = Modifier.fillMaxWidth(0.7f)) {
                            choosing = true
                        }
                    } else {
                        Text(
                            if (working) "Setting wallpaper…" else "Set wallpaper on",
                            color = Color.White,
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.5f))
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val dark = Color.Black.copy(alpha = 0.6f)
                            WallpaperPill("Home", dark, Color.White, !working, Modifier.weight(1f)) {
                                apply(WallpaperManager.FLAG_SYSTEM)
                            }
                            WallpaperPill("Lock", dark, Color.White, !working, Modifier.weight(1f)) {
                                apply(WallpaperManager.FLAG_LOCK)
                            }
                            WallpaperPill("Both", Mint, Color.Black, !working, Modifier.weight(1f)) {
                                apply(WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WallpaperPill(
    text: String,
    container: Color,
    content: Color,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier
            .height(48.dp)
            .clip(CircleShape)
            .background(if (enabled) container else container.copy(alpha = 0.4f))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = content, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
    }
}

/**
 * The part of the photo that is on screen: the same rectangle the editor shows, cut out of the bitmap.
 * [scale] is screen pixels per bitmap pixel, [offset] how far the photo was dragged from the centre.
 */
private fun cropToScreen(source: Bitmap, scale: Float, offset: Offset, screen: IntSize): Bitmap {
    val left = ((source.width * scale - screen.width) / 2f - offset.x) / scale
    val top = ((source.height * scale - screen.height) / 2f - offset.y) / scale
    val x = left.roundToInt().coerceIn(0, source.width - 1)
    val y = top.roundToInt().coerceIn(0, source.height - 1)
    val w = (screen.width / scale).roundToInt().coerceIn(1, source.width - x)
    val h = (screen.height / scale).roundToInt().coerceIn(1, source.height - y)
    val crop = Bitmap.createBitmap(source, x, y, w, h)
    // Never hand the system more pixels than the screen has
    return if (w > screen.width) Bitmap.createScaledBitmap(crop, screen.width, screen.height, true) else crop
}

/** Decodes the photo upright (EXIF rotation applied) and no bigger than [MAX_DECODE_SIDE]. */
private fun decodeForWallpaper(context: Context, uri: Uri): Bitmap? {
    if (Build.VERSION.SDK_INT >= 28) {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE   // software: it must be croppable
            val longest = max(info.size.width, info.size.height)
            if (longest > MAX_DECODE_SIDE) {
                val f = MAX_DECODE_SIDE / longest.toFloat()
                decoder.setTargetSize(
                    (info.size.width * f).roundToInt().coerceAtLeast(1),
                    (info.size.height * f).roundToInt().coerceAtLeast(1),
                )
            }
        }
    }

    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (max(bounds.outWidth, bounds.outHeight) / sample > MAX_DECODE_SIDE) sample *= 2
    val raw = context.contentResolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
    } ?: return null

    val orientation = context.contentResolver.openInputStream(uri)?.use {
        ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
    } ?: ExifInterface.ORIENTATION_NORMAL
    val matrix = Matrix()
    when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
        ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
        ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
        else -> return raw
    }
    return Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
}