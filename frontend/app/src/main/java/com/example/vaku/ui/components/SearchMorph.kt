package com.example.vaku.ui.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect

/** How long Search takes to open. */
const val SEARCH_OPEN_MS = 520

/** Closing is a little quicker than opening: leaving should not feel slow. */
const val SEARCH_CLOSE_MS = 360

/**
 * Hand-over between Home and Search. Home's search pill records where it is on screen; when Search opens, its field starts
 * exactly there and grows into its own place, so it looks like the pill itself became the field.
 */
object SearchMorph {
    /** Window position and size of the Home search pill, kept up to date by Home. Null until Home has drawn it. */
    var pillBounds: Rect? = null

    /**
     * True while Search is open (and opening): the Home pill is hidden then, because Search's own field has taken its
     * place. Otherwise there would be two search pills on screen while the field slides out from under the old one.
     */
    var pillHidden by mutableStateOf(false)
}