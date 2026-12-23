package com.example.vaku.feature.search

import com.example.vaku.ui.theme.VakuShape
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

private class Layer(val path: Path, val color: Color, val stroke: Boolean)

private fun path(d: String) = PathParser().parsePathString(d).toPath()

/** "RRGGBB path" is filled, "~RRGGBB path" is stroked; layers are split by '|'. */
private fun layers(art: String) = art.split('|').map {
    val stroke = it.startsWith('~')
    val s = it.removePrefix("~")
    Layer(path(s.substring(7)), Color(0xFF000000 or s.substring(0, 6).toLong(16)), stroke)
}

private val SPOTS = listOf(.09f to 14f, .31f to 30f, .15f to 47f, .48f to 9f, .9f to 58f, .62f to 60f)

/** The label's own scene, or the generic one. */
@Composable
fun LabelArt(label: String, modifier: Modifier = Modifier) {
    val scene = SCENES[label.lowercase()] ?: GENERIC_SCENE
    val art = remember(scene) { layers(scene.art) }
    val motif = remember(scene) { path(scene.motif) }
    Canvas(modifier.clipToBounds()) {
        val u = size.height / 68f
        val c = Offset(size.width * scene.x / 120f, scene.y * u)
        drawRect(Brush.linearGradient(listOf(scene.top, scene.bottom)))
        drawCircle(
            Brush.radialGradient(listOf(Color.White.copy(alpha = .33f), Color.Transparent), c, 52f * u),
            52f * u, c,
        )
        SPOTS.forEachIndexed { i, (fx, y) ->
            withTransform({
                translate(fx * size.width, y * u)
                rotate(i * 47f, Offset.Zero)
                scale(u, u, Offset.Zero)
            }) { drawPath(motif, Color.White.copy(alpha = .28f)) }
        }
        withTransform({
            translate(c.x, c.y)
            rotate(scene.angle, Offset.Zero)
            scale(u * scene.scale, u * scene.scale, Offset.Zero)
            translate(-60f, -40f)
        }) {
            val line = Stroke(4f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            translate(0f, 5f) {
                drawPath(art[0].path, Color.Black.copy(alpha = .2f), style = if (art[0].stroke) line else Fill)
            }
            art.forEach { drawPath(it.path, it.color, style = if (it.stroke) line else Fill) }
        }
    }
}

@Preview(widthDp = 360, heightDp = 11500)
@Composable
private fun LabelArtPreview() {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        (SCENES.keys + "unknown label").chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { LabelArt(it, Modifier.width(104.dp).height(68.dp).clip(VakuShape.Control)) }
            }
        }
    }
}