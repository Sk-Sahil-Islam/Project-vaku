package com.example.vaku.feature.profile

import com.example.vaku.ui.components.InitialLetter
import androidx.compose.material3.Button
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.vaku.R
import com.example.vaku.feature.auth.ErrorBanner
import com.example.vaku.ui.components.BackHeaderScreen
import com.example.vaku.ui.components.ConfirmDialog
import com.example.vaku.ui.components.VakuAvatars
import com.example.vaku.ui.components.VakuTextField
import com.example.vaku.ui.components.avatarFor
import com.example.vaku.ui.theme.LetterAvatarGradient

private const val COLUMNS = 4

@Composable
fun EditProfileScreen(
    onBack: () -> Unit,
    /** Shows a message on the app's snackbar, which stays up after this screen has closed. */
    onMessage: (String) -> Unit,
    viewModel: EditProfileViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var confirmDiscard by remember { mutableStateOf(false) }
    val leave = { if (state.changed && !state.done) confirmDiscard = true else onBack() }

    BackHandler(enabled = state.changed || state.saving) { if (!state.saving) leave() }

    LaunchedEffect(state.done) {
        if (state.done) {
            onMessage("Profile updated")
            onBack()
        }
    }

    if (confirmDiscard) {
        ConfirmDialog(
            iconRes = R.drawable.rounded_person_24,
            title = "Discard changes?",
            message = "Your new name or avatar hasn't been saved.",
            confirmLabel = "Discard",
            destructive = true,
            onConfirm = { confirmDiscard = false; onBack() },
            onDismiss = { confirmDiscard = false },
        )
    }

    BackHeaderScreen(
        title = "Edit profile",
        onBack = { if (!state.saving) leave() },
        action = {
            Button(
                onClick = viewModel::save,
                enabled = state.changed && !state.saving,
                modifier = Modifier.height(40.dp),
                shape = CircleShape,
            ) {
                Text("Save", style = MaterialTheme.typography.labelLarge)
            }
        },
    ) {
        if (!state.loaded) return@BackHeaderScreen

        val colors = MaterialTheme.colorScheme
        val initial = state.name.trim().ifEmpty { state.email.trim() }.firstOrNull()?.uppercase() ?: "?"

        Text(
            "Your name and avatar are saved on this phone.",
            style = MaterialTheme.typography.bodyLarge,
            color = colors.onSurfaceVariant,
        )

        // At the top, so it is seen after tapping Save in the header
        ErrorBanner(state.error)

        // Live preview of the choice
        AvatarTile(
            avatarId = state.avatarId,
            initial = initial,
            label = "Your avatar",
            modifier = Modifier.align(Alignment.CenterHorizontally).size(176.dp),
        )
        Spacer(Modifier.height(20.dp))

        VakuTextField(
            value = state.name,
            onValueChange = viewModel::setName,
            label = "Name",
            icon = painterResource(R.drawable.rounded_person_24),
            imeAction = ImeAction.Done,
            onDone = viewModel::save,
        )
        if (state.email.isNotBlank()) {
            Text(state.email, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }

        Spacer(Modifier.height(20.dp))
        Text("Choose an avatar", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(12.dp))

        // The first choice (null) is the initial letter. Plain rows: the whole page already scrolls
        val choices: List<String?> = listOf<String?>(null) + VakuAvatars.map { it.id }
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            choices.chunked(COLUMNS).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { id ->
                        val selected = id == state.avatarId
                        AvatarTile(
                            avatarId = id,
                            initial = initial,
                            label = avatarFor(id)?.label ?: "Your initial",
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .border(3.dp, if (selected) colors.primary else Color.Transparent, CircleShape)
                                .padding(5.dp)
                                .clip(CircleShape)
                                .selectable(selected, role = Role.RadioButton) { viewModel.setAvatar(id) },
                        )
                    }
                    repeat(COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }

    }
}

@Composable
private fun AvatarTile(
    avatarId: String?,
    initial: String,
    label: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier.clip(CircleShape).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        val avatar = avatarFor(avatarId)
        if (avatar != null) {
            Image(painterResource(avatar.res), null, Modifier.fillMaxSize())
        } else {
            Box(Modifier.fillMaxSize().background(LetterAvatarGradient)) {
                InitialLetter(initial)
            }
        }
    }
}