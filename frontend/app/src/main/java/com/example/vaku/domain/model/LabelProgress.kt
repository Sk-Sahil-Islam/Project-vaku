package com.example.vaku.domain.model

/** How far the on-device photo labeling is. [running] is true while photos are still waiting to be analysed. */
data class LabelProgress(
    val done: Int = 0,
    val total: Int = 0,
    val running: Boolean = false,
) {
    /** True once every photo of the gallery has been analysed (and nothing is being analysed right now). */
    val complete: Boolean get() = !running && total > 0 && done >= total
}