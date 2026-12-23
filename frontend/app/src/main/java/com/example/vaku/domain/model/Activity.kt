package com.example.vaku.domain.model

data class Stamped(val id: Long, val at: Long)

/** The tags of one photo and when they were last edited (ms). An empty list means the tags were removed. */
data class TagSnapshot(
    val id: Long,
    val tags: List<String>,
    /** Changes with every edit on this phone. Only compared with itself, never with another phone or the server. */
    val stamp: Long,
    /** Send only so the account does not lose them: tags it already has must not be replaced. */
    val onlyIfMissing: Boolean = false,
)

/** Tags as the account has them. [sentStamp] is set when this answers an edit that was just sent. */
data class RemoteTags(val id: Long, val tags: List<String>, val version: Long, val sentStamp: Long? = null)
