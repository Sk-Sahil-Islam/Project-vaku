package com.example.vaku.core.util

/** Longest tag, in characters. */
const val MAX_TAG_LENGTH = 40

/**
 * Cleans a list of typed tags: trims, collapses spaces, drops empty ones, cuts to [MAX_TAG_LENGTH] and removes
 * duplicates ignoring upper / lower case (the first spelling wins). The result is sorted A to Z.
 */
fun cleanTags(input: Collection<String>): List<String> =
    input.asSequence()
        .map { it.trim().replace(Regex("\\s+"), " ").take(MAX_TAG_LENGTH).trim() }
        .filter { it.isNotEmpty() }
        .distinctBy { it.lowercase() }
        .sortedBy { it.lowercase() }
        .toList()

/** Splits typed or pasted text into tags: one per line, or separated by commas. */
fun splitTagInput(text: String): List<String> =
    text.split('\n', ',').map { it.trim() }.filter { it.isNotEmpty() }

/** Every tag in use with the number of photos that have it. Spellings that differ only in case count as one. */
fun tagCounts(tags: Map<Long, List<String>>): List<Pair<String, Int>> =
    tags.values.flatten()
        .groupBy { it.lowercase() }
        .map { (_, spellings) -> spellings.groupingBy { it }.eachCount().maxByOrNull { it.value }!!.key to spellings.size }
        .sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first.lowercase() })

fun allTagsByUse(tags: Map<Long, List<String>>): List<String> = tagCounts(tags).map { it.first }