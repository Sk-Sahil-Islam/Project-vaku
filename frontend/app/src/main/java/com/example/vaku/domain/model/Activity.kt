package com.example.vaku.domain.model

data class Stamped(val id: Long, val at: Long)

/** The tags of one photo and when they were last edited (ms). An empty list means the tags were removed. */
data class TagSnapshot(val id: Long, val tags: List<String>, val stamp: Long)
