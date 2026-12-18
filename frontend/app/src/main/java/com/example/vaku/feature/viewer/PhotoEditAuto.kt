package com.example.vaku.feature.viewer

import android.graphics.Bitmap
import androidx.compose.runtime.Immutable
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/*
 * "Auto": looks at the photo and picks values for the sliders that usually matter most. It only fills in the
 * sliders; everything stays editable afterwards. The choices are deliberately mild: a wrong guess should be
 * barely noticeable, and one tap on Auto again (or Undo) takes it all back.
 */

/** What Auto chose. Same scale as the sliders (-1..1). */
@Immutable
internal data class AutoAdjust(
    val exposure: Float = 0f,
    val highlights: Float = 0f,
    val shadows: Float = 0f,
    val contrast: Float = 0f,
    val vibrance: Float = 0f,
    val warmth: Float = 0f,
    val tint: Float = 0f,
) {
    val isNothing: Boolean get() = this == AutoAdjust()
}

internal fun EditState.withAuto(a: AutoAdjust): EditState = copy(
    exposure = a.exposure, highlights = a.highlights, shadows = a.shadows, contrast = a.contrast,
    vibrance = a.vibrance, warmth = a.warmth, tint = a.tint,
)

internal fun EditState.withoutAuto(): EditState = withAuto(AutoAdjust())

/** True while the sliders Auto controls still hold exactly what Auto chose. */
internal fun EditState.matchesAuto(a: AutoAdjust): Boolean =
    exposure == a.exposure && highlights == a.highlights && shadows == a.shadows && contrast == a.contrast &&
        vibrance == a.vibrance && warmth == a.warmth && tint == a.tint

private fun Float.hundredth() = (this * 100f).roundToInt() / 100f

private fun Float.deadZone(limit: Float) = if (kotlin.math.abs(this) < limit) 0f else this

/**
 * Works out [AutoAdjust] from the part of [src] that is kept ([crop], as fractions of this bitmap).
 * Samples about 50 000 pixels, so it takes a few milliseconds. Call it off the main thread.
 */
internal fun analyzeAuto(src: Bitmap, crop: Crop): AutoAdjust {
    val w = src.width
    val h = src.height
    val x0 = (crop.l * w).toInt().coerceIn(0, w - 1)
    val x1 = (crop.r * w).toInt().coerceIn(x0 + 1, w)
    val y0 = (crop.t * h).toInt().coerceIn(0, h - 1)
    val y1 = (crop.b * h).toInt().coerceIn(y0 + 1, h)
    val step = max(1, sqrt((x1 - x0).toDouble() * (y1 - y0) / 50_000.0).toInt())

    val hist = IntArray(256)
    var n = 0
    var sumR = 0.0; var sumG = 0.0; var sumB = 0.0; var sumSat = 0.0
    var y = y0
    while (y < y1) {
        var x = x0
        while (x < x1) {
            val p = src.getPixel(x, y)
            val r = (p shr 16) and 255
            val g = (p shr 8) and 255
            val b = p and 255
            hist[(0.299f * r + 0.587f * g + 0.114f * b + 0.5f).toInt().coerceIn(0, 255)]++
            sumR += r; sumG += g; sumB += b
            val mx = max(r, max(g, b))
            if (mx > 0) sumSat += (mx - min(r, min(g, b))).toDouble() / mx
            n++
            x += step
        }
        y += step
    }
    if (n == 0) return AutoAdjust()

    fun percentile(q: Float): Float {
        val target = q * n
        var acc = 0
        for (i in 0..255) {
            acc += hist[i]
            if (acc >= target) return i / 255f
        }
        return 1f
    }
    fun share(from: Int, to: Int): Float = (from..to).sumOf { hist[it] }.toFloat() / n

    val p1 = percentile(0.01f)
    val p50 = percentile(0.5f)
    val p99 = percentile(0.99f)
    val dark = share(0, 38)        // below about 15% brightness
    val bright = share(230, 255)   // above about 90% brightness

    // Exposure: bring the middle tone towards 46%, but never push the brightest parts into white
    var gain = 0.46f / max(p50, 0.02f)
    gain = min(gain, 1.08f / max(p99, 0.5f)).coerceIn(0.75f, 1.6f)
    // The slider is a gain of 2^(0.68 * value) on the picture; go only 60% of the way there
    val exposure = (ln(gain) / ln(2f) / 0.6818f * 0.6f).coerceIn(-0.45f, 0.5f).deadZone(0.04f)

    val shadows = ((dark - 0.12f) * 1.6f).coerceIn(0f, 0.55f)
    val highlights = -((bright - 0.03f) * 3f).coerceIn(0f, 0.6f)
    val contrast = ((0.88f - (p99 - p1)) * 0.7f).coerceIn(0f, 0.3f)

    val meanSat = (sumSat / n).toFloat()
    val mr = (sumR / n).toFloat() / 255f
    val mg = (sumG / n).toFloat() / 255f
    val mb = (sumB / n).toFloat() / 255f
    val avg = max((mr + mg + mb) / 3f, 0.02f)

    var vibrance = 0f
    var warmth = 0f
    var tint = 0f
    if (meanSat >= 0.05f) {   // a black and white photo has no colour to improve
        vibrance = (0.12f + (0.3f - meanSat).coerceAtLeast(0f) * 1.5f).coerceAtMost(0.4f)
        // Colour balance: assume the scene averages out to grey. That is wrong for a sunset or a green field,
        // so it is trusted less the more colourful the photo is, and kept small.
        val trust = if (meanSat < 0.3f) 1f else 0.4f
        warmth = ((mb - mr) / avg * 0.5f * trust).coerceIn(-0.15f, 0.15f).deadZone(0.03f)
        tint = (-((mr + mb) / 2f - mg) / avg * 0.5f * trust).coerceIn(-0.1f, 0.1f).deadZone(0.02f)
    }

    return AutoAdjust(
        exposure = exposure.hundredth(),
        highlights = highlights.hundredth(),
        shadows = shadows.hundredth(),
        contrast = contrast.hundredth(),
        vibrance = vibrance.hundredth(),
        warmth = warmth.hundredth(),
        tint = tint.hundredth(),
    )
}