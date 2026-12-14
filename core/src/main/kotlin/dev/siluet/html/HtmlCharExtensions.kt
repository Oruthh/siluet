package dev.siluet.html

internal fun Char.isHtmlWhitespace(): Boolean {
    return this == ' ' || this == '\t' || this == '\n' || this == '\u000C' || this == '\r'
}
