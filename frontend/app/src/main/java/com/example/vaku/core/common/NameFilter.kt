package com.example.vaku.core.common

import java.text.Normalizer

/** Catches common offensive words in a profile name. A basic filter, not a guarantee. */
object NameFilter {
    // Blocked even inside a longer word
    private val ANYWHERE = listOf(
        "fuck", "motherfucker", "nigger", "nigga", "faggot", "madarchod", "behenchod", "bhenchod",
    )

    // Blocked only as a whole word, so names like Yoshita, Hancock or Cassandra still pass
    private val WHOLE_WORD = listOf(
        "shit", "bitch", "cunt", "asshole", "bastard", "whore", "slut", "rape", "rapist",
        "retard", "chutiya", "bhosdike", "gandu", "harami",
    )

    // "fuuuck" still matches; a double letter in the word stays at least double
    private fun stretched(word: String): String =
        Regex("(.)\\1*").findAll(word).joinToString("") { "${it.value[0]}{${it.value.length},}" }

    private val anywhere = ANYWHERE.map { Regex(stretched(it)) }
    private val wholeWord = WHOLE_WORD.map { Regex(stretched(it) + "(s|es)?") }

    private val LOOKALIKES = mapOf(
        '0' to 'o', '1' to 'i', '3' to 'e', '4' to 'a', '5' to 's', '7' to 't', '@' to 'a', '$' to 's',
    )

    fun isOffensive(name: String): Boolean {
        val plain = Normalizer.normalize(name, Normalizer.Form.NFKD)
            .replace(Regex("\\p{Mn}+"), "")
            .lowercase()
            .map { LOOKALIKES[it] ?: it }
            .joinToString("")
        val words = plain.split(Regex("[^a-z]+")).filter { it.isNotEmpty() }

        // Joins spelled-out letters: "s h i t" or "s.h.i.t" becomes "shit"
        val joined = mutableListOf<String>()
        val letters = StringBuilder()
        for (word in words) {
            if (word.length == 1) {
                letters.append(word)
            } else {
                if (letters.isNotEmpty()) joined += letters.toString()
                letters.clear()
                joined += word
            }
        }
        if (letters.isNotEmpty()) joined += letters.toString()

        return joined.any { word ->
            anywhere.any { it.containsMatchIn(word) } || wholeWord.any { it.matches(word) }
        }
    }
}