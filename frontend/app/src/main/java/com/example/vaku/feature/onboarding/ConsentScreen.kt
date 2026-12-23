package com.example.vaku.feature.onboarding

import com.example.vaku.ui.theme.progressColors
import androidx.compose.ui.graphics.Brush
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import com.example.vaku.R
import com.example.vaku.core.common.LegalConfig
import com.example.vaku.ui.selection.SelectionBadge
import com.example.vaku.ui.theme.Mint
import com.example.vaku.ui.theme.NavyGradient
import com.example.vaku.ui.theme.OnNavySoft
import com.example.vaku.ui.theme.OnNavy
import com.example.vaku.ui.theme.Sky

/**
 * First screen of a fresh install (and again whenever LegalConfig.TERMS_VERSION goes up).
 * Nothing in the app is reachable until the box is ticked and "Agree and continue" is pressed.
 * Back and "Decline and exit" both close the app.
 *
 * Design "Promise first": the privacy promise is the headline, the three points are cards that slide in.
 */
@Composable
fun ConsentScreen(
    onAccept: () -> Unit,
    onDecline: () -> Unit,
) {
    var agreed by rememberSaveable { mutableStateOf(false) }

    BackHandler(onBack = onDecline)

    Column(
        Modifier
            .fillMaxSize()
            .background(NavyGradient)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp),
    ) {
        // The text can be long on small phones or with a big font: it scrolls, the buttons below never do.
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(24.dp))
            ShieldDrawing()
            Spacer(Modifier.height(18.dp))
            Text(
                NO_SAVE_LINE,
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                "Vaku Search works online, so it isn’t a backup. Keep your own copy of your photos.",
                style = MaterialTheme.typography.bodyMedium,
                color = OnNavySoft,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(14.dp))

            // TODO: keep these three points in line with your Privacy Policy.
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                SlideInCard(delay = 360, title = "Only the albums you turn on in Collections are used for search.")
                SlideInCard(delay = 450, title = "Vaku reads dates and, if you allow it, where a photo was taken, to build places and timelines.")
                SlideInCard(delay = 540, title = "You can change album access, stop uploads or sign out at any time.")
            }
            Spacer(Modifier.height(24.dp))
        }

        Box(Modifier.fillMaxWidth()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .toggleable(value = agreed, role = Role.Checkbox, onValueChange = { agreed = it })
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.Top,
            ) {
                SelectionBadge(
                    selected = agreed,
                    modifier = Modifier.padding(top = 2.dp, end = 12.dp),
                    rim = Color.White.copy(alpha = 0.6f),
                )
                val linkStyle = TextLinkStyles(SpanStyle(color = Sky, textDecoration = TextDecoration.Underline))
                Text(
                    buildAnnotatedString {
                        append("I have read and agree to the ")
                        withLink(LinkAnnotation.Url(LegalConfig.TERMS_URL, linkStyle)) { append("Terms of Service") }
                        append(" and the ")
                        withLink(LinkAnnotation.Url(LegalConfig.PRIVACY_URL, linkStyle)) { append("Privacy Policy") }
                        append(".")
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.85f),
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        Button(
            onClick = onAccept,
            enabled = agreed,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                // Only once agreed: until then it keeps the faded disabled fill
                .then(
                    if (agreed) Modifier.background(Brush.horizontalGradient(progressColors(dark = true)), CircleShape)
                    else Modifier
                ),
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = Color.Transparent,
                contentColor = OnNavy,
                disabledContainerColor = Color.White.copy(alpha = 0.18f),
                disabledContentColor = Color.White.copy(alpha = 0.45f),
            ),
        ) { Text("Agree and continue", style = MaterialTheme.typography.labelLarge) }

        TextButton(onClick = onDecline, modifier = Modifier.align(Alignment.CenterHorizontally), shape = CircleShape) {
            Text("Decline and exit", color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.labelLarge)
        }
        Spacer(Modifier.height(4.dp))
    }
}

/** A mint shield and tick that draw themselves. */
@Composable
private fun ShieldDrawing() {
    val progress by entrance(duration = 1500, easing = FastOutSlowInEasing)
    val paths = remember {
        listOf("M12 3l8 3v6c0 5-4 8-8 9-4-1-8-4-8-9V6z", "M8.5 12l2.5 2.5 4.5-5")
            .map { PathParser().parsePathString(it).toPath() }
    }
    Canvas(Modifier.size(88.dp)) {
        val line = Stroke(1.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        scale(size.width / 24f, pivot = Offset.Zero) {
            paths.forEach { full ->
                val measure = PathMeasure().apply { setPath(full, false) }
                val part = Path()
                measure.getSegment(0f, measure.length * progress, part, true)
                drawPath(part, Mint, style = line)
            }
        }
    }
}