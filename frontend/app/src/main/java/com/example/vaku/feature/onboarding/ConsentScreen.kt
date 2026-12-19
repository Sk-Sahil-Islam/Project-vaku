package com.example.vaku.feature.onboarding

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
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
import androidx.compose.ui.draw.clip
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
import com.example.vaku.ui.theme.Mint
import com.example.vaku.ui.theme.Navy900
import com.example.vaku.ui.theme.OnNavy
import com.example.vaku.ui.theme.Sky

/**
 * First screen of a fresh install (and again whenever LegalConfig.TERMS_VERSION goes up).
 * Nothing in the app is reachable until the box is ticked and "Agree and continue" is pressed.
 * Back and "Decline and exit" both close the app.
 *
 * Design "Promise first": the privacy promise is the headline, the three points are short tick lines.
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
            .background(Navy900)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp),
    ) {
        OnboardingHeader()

        // The text can be long on small phones or with a big font: it scrolls, the buttons below never do.
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(28.dp))
            ShieldBadge()
            Spacer(Modifier.height(18.dp))
            Text(
                NO_SAVE_LINE,
                style = MaterialTheme.typography.displaySmall,
                color = Color.White,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                "Vaku Search works online, so it isn’t a backup. Keep your own copy of your photos.",
                style = MaterialTheme.typography.bodyLarge,
                color = OnNavySoft,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(28.dp))

            // TODO: keep these three points in line with your Privacy Policy.
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Promise("Only the albums you turn on in Collections are used for search.")
                Promise("Vaku reads dates and, if you allow it, where a photo was taken, to build places and timelines.")
                Promise("You can change album access, stop uploads or sign out at any time.")
            }
            Spacer(Modifier.height(24.dp))
        }

        OnboardingGlass(Modifier.fillMaxWidth()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .toggleable(value = agreed, role = Role.Checkbox, onValueChange = { agreed = it })
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Checkbox(
                    checked = agreed,
                    onCheckedChange = null,
                    modifier = Modifier.padding(top = 2.dp, end = 12.dp),
                    colors = CheckboxDefaults.colors(
                        checkedColor = Mint,
                        checkmarkColor = OnNavy,
                        uncheckedColor = Color.White.copy(alpha = 0.6f),
                    ),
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
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = RoundedCornerShape(18.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color.White,
                contentColor = OnNavy,
                disabledContainerColor = Color.White.copy(alpha = 0.18f),
                disabledContentColor = Color.White.copy(alpha = 0.45f),
            ),
        ) { Text("Agree and continue", style = MaterialTheme.typography.labelLarge) }

        TextButton(onClick = onDecline, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text("Decline and exit", color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.labelLarge)
        }
        Spacer(Modifier.height(4.dp))
    }
}

/** One promise: a mint tick in a soft circle, then the sentence. */
@Composable
private fun Promise(text: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Box(
            Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(Mint.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            OnboardingIcon(R.drawable.rounded_check_24, Mint, 16.dp)
        }
        Spacer(Modifier.width(12.dp))
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.88f),
            fontWeight = FontWeight.Normal,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}