package com.example.vaku.ui.presentation.common

import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.animation.scaleOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.vaku.ui.theme.AccentGradient
import com.example.vaku.R

/** Vaku mark: the real app logo (launcher background + foreground) clipped to a rounded tile. */
@Composable
fun VakuLogo(size: Dp = 56.dp, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.3f)),
    ) {
        Image(
            painterResource(R.drawable.ic_launcher_background),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
        )
        // The adaptive-icon foreground keeps the mark inside a safe zone, so scale it up to fill the tile.
        Image(
            painterResource(R.drawable.ic_launcher_foreground),
            contentDescription = "Vaku",
            modifier = Modifier.fillMaxSize().scale(1.35f),
            contentScale = ContentScale.Crop,
        )
    }
}

@Composable
fun VakuTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    icon: Painter,
    modifier: Modifier = Modifier,
    isPassword: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Next,
    onDone: () -> Unit = {},
    /** Paints the field in the error colour. */
    error: Boolean = false,
    /** Whenever this changes to something non-null the field gives a quick side-to-side shake (e.g. pass the error message). */
    shakeKey: Any? = null,
    /** null = no indicator. true / false shows or hides a check mark that draws itself at the end of the field. */
    valid: Boolean? = null,
) {
    var visible by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val primary = MaterialTheme.colorScheme.primary

    // A soft halo that fades in around the field while it has focus
    val glow by animateFloatAsState(if (focused && !error) 1f else 0f, tween(Motion.Medium), label = "fieldGlow")

    // Side-to-side shake for a rejected entry
    val shake = remember { Animatable(0f) }
    LaunchedEffect(shakeKey) {
        if (shakeKey != null) {
            shake.snapTo(0f)
            shake.animateTo(0f, keyframes {
                durationMillis = 380
                -12f at 50
                12f at 110
                -9f at 170
                7f at 230
                -3f at 300
            })
        }
    }

    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer { translationX = shake.value.dp.toPx() }
            .drawBehind {
                if (glow > 0f) {
                    val grow = 4.dp.toPx()
                    drawRoundRect(
                        color = primary.copy(alpha = 0.16f * glow),
                        topLeft = Offset(-grow, -grow),
                        size = Size(size.width + 2 * grow, size.height + 2 * grow),
                        cornerRadius = CornerRadius(22.dp.toPx()),
                    )
                }
            },
        label = { Text(label) },
        leadingIcon = { Icon(icon, null) },
        isError = error,
        interactionSource = interaction,
        trailingIcon = if (isPassword) {
            {
                IconButton(onClick = { visible = !visible }) {
                    // Blinks (lid closes, icon swaps, lid opens) when the password is shown / hidden
                    BlinkingEyeIcon(
                        visible = visible,
                        contentDescription = if (visible) "Hide password" else "Show password",
                    )
                }
            }
        } else if (valid != null) {
            {
                AnimatedVisibility(
                    visible = valid,
                    enter = scaleIn(Motion.bouncy(), initialScale = 0.3f) + fadeIn(tween(Motion.Short)),
                    exit = scaleOut(tween(Motion.Short)) + fadeOut(tween(Motion.Short)),
                ) {
                    DrawnCheck(primary, size = 22.dp)
                }
            }
        } else null,
        singleLine = true,
        visualTransformation = if (isPassword && !visible) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction),
        keyboardActions = KeyboardActions(
            onNext = { focus.moveFocus(FocusDirection.Down) },
            onDone = { focus.clearFocus(); onDone() },
        ),
        shape = RoundedCornerShape(18.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = MaterialTheme.colorScheme.outline,
            focusedContainerColor = MaterialTheme.colorScheme.surface,
            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
        ),
    )
}

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    loading: Boolean = false,
    enabled: Boolean = true,
) {
    val interaction = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        enabled = enabled && !loading,
        interactionSource = interaction,
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
            .pressScale(interaction),
        shape = RoundedCornerShape(18.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
        ),
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                strokeWidth = 2.5.dp,
                color = MaterialTheme.colorScheme.onPrimary,
            )
        } else {
            Text(text, style = MaterialTheme.typography.labelLarge)
        }
    }
}