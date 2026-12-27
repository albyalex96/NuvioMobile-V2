package com.nuvio.app.features.usenet

import com.nuvio.app.features.profiles.ProfilePinCrypto

internal actual object UsenetText {
    actual fun decomposed(value: String): String = value

    actual fun composed(value: String): String = value

    actual fun isLatinLetter(char: Char): Boolean = char.isLetter() && char.code < 0x0250

    actual fun sha256Hex(value: String): String = ProfilePinCrypto.sha256Hex(value)

    actual fun localOffsetMs(epochMs: Long): Long = 0L
}

internal actual class UserPattern actual constructor(value: String) {
    private val regex = Regex(value, RegexOption.IGNORE_CASE)

    actual fun containsMatchIn(input: CharSequence): Boolean = regex.containsMatchIn(input)
}

internal actual fun isValidRankingPattern(value: String): Boolean = runCatching { UserPattern(value) }.isSuccess
