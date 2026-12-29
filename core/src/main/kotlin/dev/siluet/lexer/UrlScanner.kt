package dev.siluet.lexer

import dev.siluet.html.UrlEncoder

internal class UrlScanner {
    private val literal = StringBuilder()
    private var printed = false
    private var printPending = false
    private var afterStartPrint = false

    val position: EmbeddedPosition
        get() = when {
            !printed && literal.all { it <= ' ' } -> EmbeddedPosition.URL_START
            literal.contains('?') || literal.contains('#') -> EmbeddedPosition.URL_QUERY
            literal.trim().toString() == "/" -> EmbeddedPosition.URL_PATH_AFTER_SLASH
            else -> EmbeddedPosition.URL_PATH
        }

    val scheme: String?
        get() = UrlEncoder.schemeOf(literal)

    fun print() {
        applyPendingPrint()
        printPending = true
    }

    fun advance(c: Char, ampersandAllowed: Boolean = true): Boolean {
        applyPendingPrint()
        literal.append(c)
        if(!afterStartPrint) {
            return true
        }
        if(c == '\t' || c == '\n' || c == '\r') {
            return true
        }
        afterStartPrint = false
        return c != ':' && (c != '&' || ampersandAllowed)
    }

    private fun applyPendingPrint() {
        if(!printPending) {
            return
        }

        afterStartPrint = position == EmbeddedPosition.URL_START
        printed = true
        printPending = false
    }
}
