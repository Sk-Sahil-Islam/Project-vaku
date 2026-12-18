package com.example.vaku.feature.viewer

import android.graphics.Bitmap
import androidx.compose.runtime.Immutable
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/*
 * A colour matrix can only do "multiply and add" to each pixel on its own. Highlights, shadows, vibrance,
 * sharpness, definition and noise reduction need more (they look at the brightness of the pixel, or at its
 * neighbours), so they are worked out here, pixel by pixel.
 *
 * Order: noise reduction → sharpness → definition → exposure / brilliance / highlights / shadows → vibrance.
 * The colour matrix (brightness, contrast, saturation, warmth, tint, filter) and the vignette come after this.
 */

/** The sliders that need per-pixel work. All "0" = nothing to do. */
@Immutable
internal data class DetailParams(
    val exposure: Float = 0f,
    val brilliance: Float = 0f,
    val highlights: Float = 0f,
    val shadows: Float = 0f,
    val vibrance: Float = 0f,
    val sharpness: Float = 0f,
    val definition: Float = 0f,
    val noiseReduction: Float = 0f,
) {
    val needsTone: Boolean get() = exposure != 0f || brilliance != 0f || highlights != 0f || shadows != 0f
    val needsSmallBlur: Boolean get() = sharpness != 0f || noiseReduction != 0f
    val needsLargeBlur: Boolean get() = definition != 0f
    val isIdentity: Boolean get() = this == DetailParams()
}

internal fun EditState.detail() = DetailParams(
    exposure = exposure,
    brilliance = brilliance,
    highlights = highlights,
    shadows = shadows,
    vibrance = vibrance,
    sharpness = sharpness,
    definition = definition,
    noiseReduction = noiseReduction,
)

// ───────────────────────────── vignette ─────────────────────────────

/**
 * How the vignette fades from the middle of the picture (0) to the corners (1): the position and the opacity of each stop.
 * Positive strength darkens the edges, negative lightens them. Shared by the live preview and the saved photo.
 */
internal class VignetteLook(val positions: FloatArray, val alphas: FloatArray, val lightens: Boolean)

internal fun vignetteLook(strength: Float): VignetteLook? {
    if (strength == 0f) return null
    val a = abs(strength) * if (strength > 0f) 0.85f else 0.7f
    return VignetteLook(
        positions = floatArrayOf(0f, 0.35f, 0.7f, 1f),
        alphas = floatArrayOf(0f, 0f, 0.35f * a, a),
        lightens = strength < 0f,
    )
}

// ───────────────────────────── tone curve ─────────────────────────────

private fun smooth(e0: Float, e1: Float, x: Float): Float {
    val t = ((x - e0) / (e1 - e0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/**
 * Exposure, brilliance, highlights and shadows as ONE curve over the brightness of a pixel.
 * Returns, for each brightness 0..255, the number to multiply the pixel's red, green and blue by (x1024),
 * so the colours keep their hue.
 */
private fun toneGains(p: DetailParams): IntArray {
    val ys = FloatArray(256)
    // Exposure is a gain in linear light: about +-1.3 stops at the ends of the slider
    val linearGain = 2.0.pow(1.5 * p.exposure)
    var prev = 0f
    for (i in 0..255) {
        var y = i / 255f
        if (p.exposure != 0f) y = (y.toDouble().pow(2.2) * linearGain).pow(1.0 / 2.2).toFloat()

        val shadowZone = (1f - y) * (1f - y) * smooth(0f, 0.25f, y)   // dark tones, but not pure black
        val highlightZone = smooth(0.35f, 1f, y)                       // bright tones
        val midPunch = smooth(0f, 1f, y) - y                           // an S-curve: contrast in the middle

        y += p.shadows * 0.42f * shadowZone
        y += p.highlights * 0.35f * highlightZone
        // Brilliance: open up the shadows, calm the highlights, add punch to the middle
        y += p.brilliance * (0.3f * shadowZone - 0.15f * highlightZone + 0.2f * midPunch)

        y = max(y.coerceIn(0f, 1f), prev)   // never let a brighter pixel come out darker than a darker one
        prev = y
        ys[i] = y
    }
    return IntArray(256) { i ->
        val g = if (i == 0) ys[1] * 255f else ys[i] / (i / 255f)
        (g * 1024f).roundToInt().coerceIn(0, 8 * 1024)
    }
}

// ───────────────────────────── blur ─────────────────────────────

/** A box blur on packed ARGB, the same cost whatever the radius. Edges repeat. Null if [cancelled] turned true. */
private fun boxBlur(src: IntArray, w: Int, h: Int, radius: Int, cancelled: () -> Boolean): IntArray? {
    if (radius < 1) return src
    val d = 2 * radius + 1
    val inv = 65536 / d
    val tmp = IntArray(src.size)

    // sideways
    for (y in 0 until h) {
        if ((y and 63) == 0 && cancelled()) return null
        val off = y * w
        var sr = 0; var sg = 0; var sb = 0
        for (k in -radius..radius) {
            val p = src[off + k.coerceIn(0, w - 1)]
            sr += (p shr 16) and 255; sg += (p shr 8) and 255; sb += p and 255
        }
        for (x in 0 until w) {
            tmp[off + x] = (0xFF shl 24) or
                (((sr * inv + 32768) shr 16) shl 16) or
                (((sg * inv + 32768) shr 16) shl 8) or
                ((sb * inv + 32768) shr 16)
            val a = src[off + min(x + radius + 1, w - 1)]
            val r = src[off + max(x - radius, 0)]
            sr += ((a shr 16) and 255) - ((r shr 16) and 255)
            sg += ((a shr 8) and 255) - ((r shr 8) and 255)
            sb += (a and 255) - (r and 255)
        }
    }

    // up and down, one row at a time so memory is read in order
    val out = IntArray(src.size)
    val cr = IntArray(w); val cg = IntArray(w); val cb = IntArray(w)
    for (k in -radius..radius) {
        val off = k.coerceIn(0, h - 1) * w
        for (x in 0 until w) {
            val p = tmp[off + x]
            cr[x] += (p shr 16) and 255; cg[x] += (p shr 8) and 255; cb[x] += p and 255
        }
    }
    for (y in 0 until h) {
        if ((y and 63) == 0 && cancelled()) return null
        val off = y * w
        for (x in 0 until w) {
            out[off + x] = (0xFF shl 24) or
                (((cr[x] * inv + 32768) shr 16) shl 16) or
                (((cg[x] * inv + 32768) shr 16) shl 8) or
                ((cb[x] * inv + 32768) shr 16)
        }
        val addOff = min(y + radius + 1, h - 1) * w
        val remOff = max(y - radius, 0) * w
        for (x in 0 until w) {
            val a = tmp[addOff + x]
            val r = tmp[remOff + x]
            cr[x] += ((a shr 16) and 255) - ((r shr 16) and 255)
            cg[x] += ((a shr 8) and 255) - ((r shr 8) and 255)
            cb[x] += (a and 255) - (r and 255)
        }
    }
    return out
}

// ───────────────────────────── the pass ─────────────────────────────

/**
 * Holds one photo's pixels and its two blurred copies (made once, when first needed), so moving a slider only
 * costs one quick pass over the pixels. Radii scale with the size of the photo, so the preview and the
 * saved copy look alike.
 */
internal class DetailProcessor(bitmap: Bitmap) {
    private val w = bitmap.width
    private val h = bitmap.height
    private val base = IntArray(w * h).also { bitmap.getPixels(it, 0, w, 0, 0, w, h) }
    private val scale = max(w, h) / 2048f

    private var result: IntArray? = null
    private var small: IntArray? = null   // for sharpness and noise reduction
    private var large: IntArray? = null   // for definition

    private fun smallBlur(cancelled: () -> Boolean): IntArray? =
        small ?: boxBlur(base, w, h, (2f * scale).roundToInt().coerceAtLeast(1), cancelled)?.also { small = it }

    private fun largeBlur(cancelled: () -> Boolean): IntArray? {
        large?.let { return it }
        // Two passes of a box blur come close to a soft, round blur
        val r = (28f * scale).roundToInt().coerceAtLeast(2)
        val once = boxBlur(base, w, h, r, cancelled) ?: return null
        return boxBlur(once, w, h, r, cancelled)?.also { large = it }
    }

    /**
     * Draws the photo with [p] applied into [out] (same size as the photo).
     * [destroyBase]: for a one-off (saving), write over the photo's own pixels instead of keeping a second copy in memory.
     * Returns false if [cancelled] turned true half way: [out] is then not to be used.
     */
    fun render(p: DetailParams, out: Bitmap, destroyBase: Boolean = false, cancelled: () -> Boolean = { false }): Boolean {
        val sm = if (p.needsSmallBlur) (smallBlur(cancelled) ?: return false) else null
        val lg = if (p.needsLargeBlur) (largeBlur(cancelled) ?: return false) else null
        val gains = if (p.needsTone) toneGains(p) else null
        val dest = if (destroyBase) base else (result ?: IntArray(w * h).also { result = it })

        val nrThreshold = p.noiseReduction * 32f          // differences smaller than this count as noise
        val nrT2 = nrThreshold * nrThreshold
        val sharpAmount = if (p.sharpness >= 0f) p.sharpness * 1.4f else p.sharpness
        val defAmount = p.definition * 1.1f
        val vib = p.vibrance
        val gainStep = 1f / 1024f

        for (y in 0 until h) {
            if ((y and 31) == 0 && cancelled()) return false
            var i = y * w
            val end = i + w
            while (i < end) {
                val px = base[i]
                var r = ((px shr 16) and 255).toFloat()
                var g = ((px shr 8) and 255).toFloat()
                var b = (px and 255).toFloat()

                if (sm != null) {
                    val q = sm[i]
                    val qr = ((q shr 16) and 255).toFloat()
                    val qg = ((q shr 8) and 255).toFloat()
                    val qb = (q and 255).toFloat()
                    if (nrT2 > 0f) {
                        // Flat areas (small difference from the blur) are smoothed, edges (big difference) are kept
                        val dr = r - qr; val dg = g - qg; val db = b - qb
                        val mag = max(abs(dr), max(abs(dg), abs(db)))
                        val m2 = mag * mag
                        val keep = m2 / (m2 + nrT2)
                        r = qr + dr * keep; g = qg + dg * keep; b = qb + db * keep
                    }
                    if (sharpAmount != 0f) {
                        // Only the brightness is sharpened, so no coloured fringes appear
                        val dl = (0.299f * (r - qr) + 0.587f * (g - qg) + 0.114f * (b - qb)) * sharpAmount
                        r += dl; g += dl; b += dl
                    }
                }

                if (lg != null) {
                    val q = lg[i]
                    val qr = ((q shr 16) and 255).toFloat()
                    val qg = ((q shr 8) and 255).toFloat()
                    val qb = (q and 255).toFloat()
                    val blurLuma = (0.299f * qr + 0.587f * qg + 0.114f * qb) / 255f
                    val mid = 1f - (2f * blurLuma - 1f) * (2f * blurLuma - 1f)   // 1 in the middle tones, 0 at black / white
                    val dl = (0.299f * (r - qr) + 0.587f * (g - qg) + 0.114f * (b - qb)) * defAmount * (0.4f + 0.6f * mid)
                    r += dl; g += dl; b += dl
                }

                if (gains != null) {
                    val yi = (0.299f * r + 0.587f * g + 0.114f * b + 0.5f).toInt().coerceIn(0, 255)
                    val k = gains[yi] * gainStep
                    r *= k; g *= k; b *= k
                }

                if (vib != 0f) {
                    val mx = max(r, max(g, b))
                    val mn = min(r, min(g, b))
                    val s = if (mx > 0f) (mx - mn) / mx else 0f
                    // More colour for the dull ones; when going down, the strong ones lose the most
                    var amount = if (vib > 0f) vib * (1f - s) * 0.9f else vib * (0.4f + 0.6f * s)
                    if (vib > 0f && r >= g && g >= b) amount *= 0.65f   // reds, oranges, yellows (skin) are boosted less
                    val l = 0.299f * r + 0.587f * g + 0.114f * b
                    val f = 1f + amount
                    r = l + (r - l) * f; g = l + (g - l) * f; b = l + (b - l) * f
                }

                val ri = (r + 0.5f).toInt().coerceIn(0, 255)
                val gi = (g + 0.5f).toInt().coerceIn(0, 255)
                val bi = (b + 0.5f).toInt().coerceIn(0, 255)
                dest[i] = (px and 0xFF000000.toInt()) or (ri shl 16) or (gi shl 8) or bi
                i++
            }
        }
        out.setPixels(dest, 0, w, 0, 0, w, h)
        return true
    }
}

/** A one-off: a copy of [source] with [d] applied. For saving. */
internal fun applyDetail(source: Bitmap, d: DetailParams): Bitmap {
    val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
    DetailProcessor(source).render(d, out, destroyBase = true)
    return out
}
