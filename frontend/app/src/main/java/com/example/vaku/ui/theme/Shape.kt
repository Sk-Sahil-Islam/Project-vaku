package com.example.vaku.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

/**
 * Corner radii of the app. Use these instead of writing `RoundedCornerShape(16.dp)`, so a shape can be changed in one
 * place. Plain values (not composable), so they work in `remember`, top-level vals and modifiers alike.
 */
object VakuShape {
    /** Chips, small tiles, menu items. */
    val Small = RoundedCornerShape(12.dp)

    /** Buttons and text fields. */
    val Control = RoundedCornerShape(16.dp)

    /** Tiles and prompts a little bigger than a control. */
    val Medium = RoundedCornerShape(18.dp)

    /** Cards: info cards, smart-list tiles, grouped rows (see VakuCard). */
    val Card = RoundedCornerShape(22.dp)

    /** Dialogs and sheets. */
    val Dialog = RoundedCornerShape(28.dp)
}
