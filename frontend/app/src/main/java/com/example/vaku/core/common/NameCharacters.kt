package com.example.vaku.core.common

/** Which characters a profile name may contain. */
object NameCharacters {
    // Space and the punctuation real names use (O'Brien, Mary-Jane, R. K.), plus the
    // invisible joiners that some Indian scripts need
    private const val EXTRA = " .-'’\u200C\u200D"

    // Vowel signs in Hindi, Bengali and similar scripts are "marks", not letters
    private val MARKS = setOf(
        Character.NON_SPACING_MARK.toInt(), Character.COMBINING_SPACING_MARK.toInt(),
    )

    fun clean(name: String): String =
        name.filter { it.isLetterOrDigit() || Character.getType(it) in MARKS || it in EXTRA }
}