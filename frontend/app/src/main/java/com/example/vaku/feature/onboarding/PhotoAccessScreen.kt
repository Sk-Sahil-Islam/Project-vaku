package com.example.vaku.feature.onboarding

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
import androidx.annotation.DrawableRes
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.vaku.R
import com.example.vaku.core.permissions.hasMediaAccess
import com.example.vaku.core.permissions.mediaPermissions
import com.example.vaku.ui.theme.Mint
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
            .background(Navy900)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp),
    ) {
        OnboardingHeader()

        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(16.dp))
            PhoneIllustration()
            Spacer(Modifier.height(28.dp))
            Text(
                "Allow access to your photos",
                style = MaterialTheme.typography.displaySmall,
                color = Color.White,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                "Vaku can only show, search and organise the photos it can see. " +
                        "Nothing is uploaded until you turn on an album in Collections.",
                style = MaterialTheme.typography.bodyLarge,
                color = OnNavySoft,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(22.dp))

            // Explains the two choices of Android's own prompt. These cards are not buttons.
            Text(
                "In the next prompt you can choose:",
                style = MaterialTheme.typography.labelLarge,
                color = OnNavySoft,
                modifier = Modifier.align(Alignment.Start),
            )
            Spacer(Modifier.height(8.dp))
            AccessOption(R.drawable.rounded_photo_library_24, Mint, "Allow all photos", "Search your whole gallery.", highlighted = true)
            Spacer(Modifier.height(8.dp))
            AccessOption(R.drawable.rounded_grid_view_24, Sky, "Select photos", "Vaku sees only the photos you pick. You can allow more later in Settings.", highlighted = false)

            if (ask != Ask.First) {
                Spacer(Modifier.height(20.dp))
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
            Spacer(Modifier.height(16.dp))
        }

        NoSavePill(Modifier.align(Alignment.CenterHorizontally))
        Spacer(Modifier.height(12.dp))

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
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = RoundedCornerShape(18.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = OnNavy),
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
        Spacer(Modifier.height(20.dp))
    }
}

/** A small phone outline filled with photo tiles and a mint search badge. */
@Composable
private fun PhoneIllustration() {
    val tiles = listOf(
        Color(0xFF1D9E75), Color(0xFF378ADD),
        Color(0xFFD85A30), Color(0xFF7F77DD),
        Color(0xFFBA7517), Color(0xFFD4537E),
    )
    Box(Modifier.size(width = 84.dp, height = 120.dp)) {
        Column(
            Modifier
                .fillMaxSize()
                .border(2.dp, Sky, RoundedCornerShape(20.dp))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            tiles.chunked(2).forEach { row ->
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    row.forEach { color ->
                        Box(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(6.dp))
                                .background(color),
                        )
                    }
                }
            }
        }
        Box(
            Modifier
                .align(Alignment.BottomEnd)
                .offset(x = 16.dp, y = 12.dp)
                .size(40.dp)
                .clip(CircleShape)
                .background(Mint),
            contentAlignment = Alignment.Center,
        ) {
            OnboardingIcon(R.drawable.rounded_search_24, OnNavy, 22.dp)
        }
    }
}

@Composable
private fun AccessOption(
    @DrawableRes icon: Int,
    tint: Color,
    title: String,
    body: String,
    highlighted: Boolean,
) {
    OnboardingGlass(
        Modifier.fillMaxWidth(),
        rim = if (highlighted) Mint else Color.White.copy(alpha = 0.18f),
    ) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(tint.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) { OnboardingIcon(icon, tint, 20.dp) }
            Spacer(Modifier.width(12.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = FontWeight.SemiBold)
                Text(body, style = MaterialTheme.typography.bodyMedium, color = OnNavySoft)
            }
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