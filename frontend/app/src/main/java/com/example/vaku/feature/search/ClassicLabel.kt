package com.example.vaku.feature.search

import com.example.vaku.ui.theme.BrandAqua
import com.example.vaku.ui.theme.ClassicLabelBase
import com.example.vaku.ui.theme.HandlePink
import com.example.vaku.ui.theme.HandleSky
import com.example.vaku.ui.theme.LensBlue
import com.example.vaku.ui.theme.LensNavy
import com.example.vaku.ui.theme.LensPink
import com.example.vaku.ui.theme.RingIce
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import kotlin.random.Random

private val SYMBOLS: Map<String, String> = (
        "person:🧑,people:👥,selfie:🤳,smile:😊,baby:👶,crowd:👨‍👩‍👧‍👦,team:🤝,bride:👰,hair:💇,hand:✋,mouth:👄,beard:🧔," +
                "dog:🐶,cat:🐱,pet:🐾,bird:🐦,horse:🐴,bear:🐻,duck:🦆,deer:🦌,cattle:🐄,butterfly:🦋,insect:🐞," +
                "flower:🌸,plant:🌿,petal:🌷,garden:🏡,forest:🌲,jungle:🌴,field:🌾,branch:🌳," +
                "food:🍽️,cake:🍰,fruit:🍎,vegetable:🥕,bread:🍞,pizza:🍕,juice:🧃,coffee:☕,cup:🥤,lunch:🥪,supper:🍲," +
                "mountain:⛰️,sky:☁️,desert:🏜️,cliff:🧗,snow:❄️,sunset:🌇,building:🏢,skyline:🌆,beach:🏖️,lake:🛶,river:🏞️," +
                "waterfall:💦,swimming:🏊,surfing:🏄,sailing:⛵,boat:🚤,car:🚗,vehicle:🚙,bus:🚌,van:🚐,bicycle:🚲," +
                "motorcycle:🏍️,train:🚆,aircraft:✈️,airplane:🛫,poster:🖼️,paper:📄,receipt:🧾,menu:📋,mobile phone:📱," +
                "computer:💻,television:📺,musical instrument:🎸,concert:🎤,dance:💃,party:🎉,wedding:💍,sports:🏅," +
                "soccer:⚽,stadium:🏟️,toy:🧸,shoe:👟,jeans:👖,dress:👗,jacket:🧥,sunglasses:🕶️,glasses:👓,hat:🎩,bag:👜," +
                "chair:🪑,couch:🛋️,bed:🛏️,room:🚪,christmas:🎄,fireworks:🎆,star:⭐,moon:🌙,rainbow:🌈,fire:🔥"
        ).split(',').associate { it.substringBefore(':') to it.substringAfter(':') }

/**
 * Card art in the app icon's style. Colours, card angles and background pattern come from the
 * label's name, so each label looks different and stays the same between launches.
 */
@Composable
fun ClassicLabelArt(label: String, modifier: Modifier = Modifier) {
    val key = label.lowercase()
    val symbol = SYMBOLS[key] ?: label.take(2)
    val measurer = rememberTextMeasurer()
    Canvas(modifier) {
        val u = size.height / 80f
        val c = Offset(size.width / 2f, 32f * u)
        val random = Random(key.hashCode())
        val hue = random.nextInt(360).toFloat()
        fun tone(shift: Float, s: Float, v: Float) = Color.hsv((hue + shift) % 360f, s, v)

        drawRect(Brush.linearGradient(listOf(tone(0f, 0.85f, 0.5f), ClassicLabelBase)))
        pattern(random, u, tone(180f, 0.4f, 1f).copy(alpha = 0.18f))
        val spread = 16f + random.nextInt(8)
        card(c + Offset(-spread * u, 3f * u), -18f - random.nextInt(20), u, tone(40f, 0.5f, 1f), tone(70f, 0.85f, 0.7f))
        card(c + Offset(spread * u, 3f * u), 16f + random.nextInt(20), u, tone(300f, 0.45f, 1f), tone(280f, 0.8f, 0.65f))
        card(c, random.nextInt(25) - 12f, u, tone(150f, 0.55f, 0.95f), tone(230f, 0.75f, 0.9f))
        lens(c, u)

        val text = measurer.measure(symbol, TextStyle(color = Color.White, fontSize = (14f * u).toSp()))
        drawText(text, topLeft = c - Offset(text.size.width / 2f, text.size.height / 2f))
    }
}

private fun DrawScope.pattern(random: Random, u: Float, ink: Color) {
    when (random.nextInt(4)) {
        0 -> repeat(14) { // bubbles
            drawCircle(ink, (2 + random.nextInt(5)) * u, Offset(random.nextFloat() * size.width, random.nextFloat() * size.height))
        }
        1 -> repeat(4) { // rings from one corner
            drawCircle(ink, (18 + it * 18) * u, Offset(size.width, 0f), style = Stroke(3f * u))
        }
        2 -> repeat(8) { // slanted stripes
            val x = (it * 24 - 40) * u
            drawLine(ink, Offset(x, size.height), Offset(x + size.height, 0f), 5f * u)
        }
        else -> repeat(5) { row -> // dot grid
            repeat(8) { col -> drawCircle(ink, 1.5f * u, Offset((col * 18 + 6) * u, (row * 18 + 6) * u)) }
        }
    }
}

private fun DrawScope.card(c: Offset, angle: Float, u: Float, from: Color, to: Color) = rotate(angle, c) {
    val topLeft = c - Offset(17f * u, 22f * u)
    drawRoundRect(
        Brush.linearGradient(listOf(from, to), start = topLeft, end = topLeft + Offset(34f * u, 44f * u)),
        topLeft, Size(34f * u, 44f * u), CornerRadius(6f * u),
    )
}

private fun DrawScope.lens(c: Offset, u: Float) {
    drawLine(
        Brush.linearGradient(listOf(HandleSky, HandlePink), c, c + Offset(24f * u, 24f * u)),
        c + Offset(12f * u, 12f * u), c + Offset(22f * u, 22f * u), 6f * u, StrokeCap.Round,
    )
    drawCircle(RingIce, 19f * u, c)
    drawCircle(LensNavy, 15f * u, c)
    drawCircle(
        Brush.linearGradient(
            listOf(BrandAqua, LensBlue, LensPink),
            start = c - Offset(9f * u, 9f * u), end = c + Offset(9f * u, 9f * u),
        ),
        12.5f * u, c,
    )
}