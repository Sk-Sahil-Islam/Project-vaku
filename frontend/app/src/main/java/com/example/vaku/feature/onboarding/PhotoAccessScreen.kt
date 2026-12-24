package com.example.vaku.feature.onboarding

import com.example.vaku.ui.theme.progressColors
import androidx.compose.ui.graphics.Brush
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import com.example.vaku.ui.theme.NavyGradient
import com.example.vaku.ui.theme.Navy600
import com.example.vaku.ui.theme.OnNavySoft
import com.example.vaku.ui.theme.Peach
import com.example.vaku.ui.theme.SunCream
import com.example.vaku.ui.theme.SunsetPurple
import com.example.vaku.ui.theme.SailPink
import com.example.vaku.ui.theme.ForestMint
import com.example.vaku.ui.theme.ForestGreen
import com.example.vaku.ui.theme.ForestSun
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.vaku.R
import com.example.vaku.core.permissions.hasMediaAccess
import com.example.vaku.core.permissions.mediaPermissions
import com.example.vaku.ui.theme.Navy900
import com.example.vaku.ui.theme.OnNavy
import com.example.vaku.ui.theme.Sky

private enum class Ask { First, CanRetry, GoToSettings }

/**
 * Second first-launch gate. Explains why photos are needed, then shows the system dialog.
 * "Select photos" (Android 14+) counts as access, so [onGranted] is called for it too.
 * If the person refuses for good, the button sends them to the app's settings page, and coming back with the
 * permission turned on continues on its own.
 */
@Composable
fun PhotoAccessScreen(onGranted: () -> Unit) {
    val context = LocalContext.current
    var ask by rememberSaveable { mutableStateOf(Ask.First) }
    var finished by remember { mutableStateOf(false) }

    fun finishOnce() {
        if (finished) return
        finished = true
        onGranted()
    }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (context.hasMediaAccess()) {
            finishOnce()
        } else {
            // After a refusal Android still allows one more dialog while it says "rationale"; after that only Settings works.
            val activity = context.findActivity()
            val canAskAgain = activity != null && mediaPermissions().any { permission ->
                ActivityCompat.shouldShowRequestPermissionRationale(activity, permission)
            }
            ask = if (canAskAgain) Ask.CanRetry else Ask.GoToSettings
        }
    }

    // The person may grant access in Settings and come back
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (context.hasMediaAccess()) finishOnce()
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(NavyGradient)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Pictures and text stay together in the middle; scrolls only if they don't fit
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(vertical = 16.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            PhotoPrints()

            Column(
                Modifier.fillMaxWidth().padding(top = 20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    "Allow access to your photos",
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                )
                Text(
                    "Vaku can only show, search and organise the photos it can see. " +
                            "Nothing is uploaded until you turn on an album in Collections.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = OnNavySoft,
                    textAlign = TextAlign.Center,
                )
                // The two choices of Android's own prompt. These cards are not buttons.
                SlideInCard("Allow all photos", delay = 360, body = "Search your whole gallery.")
                SlideInCard("Select photos", delay = 450, body = "Vaku sees only the photos you pick. You can allow more later in Settings.")

                if (ask != Ask.First) {
                    Text(
                        when (ask) {
                            Ask.CanRetry -> "Vaku can’t work without access to your photos."
                            else -> "Access is turned off for Vaku. Open Settings, choose Permissions, then allow Photos."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }

        Button(
            onClick = {
                if (ask == Ask.GoToSettings) {
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                    )
                } else {
                    launcher.launch(mediaPermissions())
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .background(Brush.horizontalGradient(progressColors(dark = true)), CircleShape),
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent, contentColor = OnNavy),
        ) {
            Text(
                when (ask) {
                    Ask.First -> "Allow access"
                    Ask.CanRetry -> "Try again"
                    Ask.GoToSettings -> "Open settings"
                },
                style = MaterialTheme.typography.labelLarge,
            )
        }
        Spacer(Modifier.height(24.dp))
    }
}

private enum class Art { Boat, Forest, Sunset }

/** Three photo prints that drop onto each other and "develop". The pictures are drawn, not the person's photos. */
@Composable
private fun PhotoPrints() {
    Box(Modifier.fillMaxWidth().height(172.dp), contentAlignment = Alignment.TopCenter) {
        // Drawn in this order, so the middle print lies on top
        PhotoPrint(Art.Boat, x = (-95).dp, y = 18.dp, tilt = -10f, delay = 0)
        PhotoPrint(Art.Forest, x = 95.dp, y = 18.dp, tilt = 10f, delay = 250)
        PhotoPrint(Art.Sunset, x = 0.dp, y = 4.dp, tilt = 0f, delay = 500)
    }
}

@Composable
private fun PhotoPrint(art: Art, x: Dp, y: Dp, tilt: Float, delay: Int) {
    val drop by entrance(duration = 720, delay = delay, easing = CubicBezierEasing(0.3f, 1.4f, 0.5f, 1f))
    val develop by entrance(duration = 1620, delay = 480 + delay)
    Box(
        Modifier
            .offset(x, y)
            .graphicsLayer {
                alpha = drop.coerceIn(0f, 1f)
                translationY = -46.dp.toPx() * (1f - drop)
                scaleX = 1f + 0.25f * (1f - drop)
                scaleY = scaleX
                rotationZ = tilt
            }
            .clip(RoundedCornerShape(10.dp))
            .background(Color.White)
            .padding(start = 6.dp, top = 6.dp, end = 6.dp, bottom = 20.dp),
    ) {
        Canvas(Modifier.size(116.dp).clip(RoundedCornerShape(6.dp))) {
            scale(size.width / 100f, pivot = Offset.Zero) { drawArt(art) }
            // The white wash that fades away as the picture develops
            drawRect(Color.White.copy(alpha = (1f - develop).coerceIn(0f, 1f)))
        }
    }
}

/** Artwork on a 100 × 100 grid. */
private fun DrawScope.drawArt(art: Art) {
    fun shape(d: String, color: Color) = drawPath(PathParser().parsePathString(d).toPath(), color)
    val square = Size(100f, 100f)
    when (art) {
        Art.Boat -> {
            drawRect(Peach, size = square)
            drawCircle(SunCream, 20f, Offset(70f, 52f))
            drawRect(Navy600, Offset(0f, 64f), Size(100f, 36f))
            shape("M40 18V62H14Z", Color.White)
            shape("M44 30L62 62H44Z", SailPink)
            shape("M10 66H68L58 77H22Z", Navy900)
            drawLine(Sky, Offset(12f, 86f), Offset(36f, 86f), 3f, StrokeCap.Round)
            drawLine(Sky, Offset(52f, 92f), Offset(88f, 92f), 3f, StrokeCap.Round)
        }
        Art.Forest -> {
            drawRect(ForestMint, size = square)
            drawCircle(ForestSun, 13f, Offset(30f, 30f))
            shape("M0 100V78Q35 45 62 72T100 65V100Z", ForestGreen)
        }
        Art.Sunset -> {
            drawRect(Peach, size = square)
            drawCircle(SunCream, 13f, Offset(30f, 30f))
            shape("M0 100L32 45L55 75L72 55L100 85V100Z", SunsetPurple)
        }
    }
}

private fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}