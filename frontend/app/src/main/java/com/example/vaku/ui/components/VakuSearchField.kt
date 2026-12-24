package com.example.vaku.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.vaku.R

/**
 * The "Describe a photo…" glass pill of Vaku search, shared by the Vaku tab and the search screen.
 * With [onClick] it cannot be typed in: it is a button that opens the search screen.
 */
@Composable
fun VakuSearchField(
    isDark: Boolean,
    modifier: Modifier = Modifier,
    value: String = "",
    onValueChange: (String) -> Unit = {},
    enabled: Boolean = true,
    onSearch: () -> Unit = {},
    onClick: (() -> Unit)? = null,
    focusRequester: FocusRequester = remember { FocusRequester() },
) {
    val colors = MaterialTheme.colorScheme

    // Same glass pill as the search bar on Home
    val pill = modifier
        .fillMaxWidth()
        .height(56.dp)
        .glass(CircleShape, isDark)

    @Composable
    fun Content(pillModifier: Modifier, field: @Composable () -> Unit) {
        Row(pillModifier.padding(start = 16.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                painterResource(R.drawable.rounded_vaku_search_24), null, Modifier.size(22.dp),
                tint = colors.onSurface.copy(alpha = if (enabled) 1f else 0.38f),
            )
            Spacer(Modifier.width(12.dp))
            Box(Modifier.weight(1f)) {
                if (value.isEmpty()) {
                    Text(
                        "Describe a photo…",
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.onSurface.copy(alpha = if (enabled) 0.72f else 0.38f),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                field()
            }
        }
    }

    if (onClick != null) {
        Content(pill.clickable(onClick = onClick)) {}
    } else {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = pill.focusRequester(focusRequester),
            enabled = enabled,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
            cursorBrush = SolidColor(colors.primary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSearch() }),
            // The whole pill is the field, so a tap anywhere on it opens the keyboard
            decorationBox = { inner -> Content(Modifier.fillMaxWidth(), inner) },
        )
    }
}