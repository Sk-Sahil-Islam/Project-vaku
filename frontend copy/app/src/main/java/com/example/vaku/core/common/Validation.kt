package com.example.vaku.core.common

/** Input rules that mirror the server's, so a typo is caught on the phone instead of coming back as a 422. */
object Validation {
    const val MIN_PASSWORD = 8
    const val MAX_PASSWORD = 128

    // Not a full RFC check (the server does that): something@domain.tld, no spaces, one @.
    private val EMAIL = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s.]{2,}$")

    fun isEmail(value: String): Boolean = value.trim().let { it.length <= 254 && EMAIL.matches(it) }

    fun isNewPassword(value: String): Boolean = value.length in MIN_PASSWORD..MAX_PASSWORD
}