package com.example.vaku.feature.vakusearch

/** An example search tapped on the Vaku tab, handed to the search screen once. */
object PendingVakuQuery {
    var value: String? = null

    fun take(): String? = value.also { value = null }
}