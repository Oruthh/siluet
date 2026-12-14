package dev.siluet.lexer

internal fun Char.isAsciiLetter(): Boolean {
    return this in 'a'..'z' || this in 'A'..'Z'
}

/** Lowercases ASCII letters only, like the browser does for tag names: `ſ`, `ı` or the Kelvin sign stay as they are. */
internal fun Char.asciiLowercase(): Char {
    return if (this in 'A'..'Z') this + ('a' - 'A') else this
}

internal fun String.asciiLowercase(): String {
    return buildString(length) {
        for (c in this@asciiLowercase) append(c.asciiLowercase())
    }
}
