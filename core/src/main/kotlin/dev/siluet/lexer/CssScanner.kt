package dev.siluet.lexer

internal class CssScanner {
    private enum class State {
        VALUE,
        SINGLE_QUOTED,
        DOUBLE_QUOTED,
        COMMENT,
        URL
    }

    private var state = State.VALUE
    private var escaped = false
    private var skipNext = false
    private var afterStar = false

    private var urlQuote: Char? = null
    private var urlQuoted = false
    private var urlStarted = false
    private val word = StringBuilder()
    private var atKeyword = false
    private var importPending = false
    private var stringIsUrl = false
    private var stringIsImport = false
    private var url = UrlScanner()
    private val functions = ArrayDeque<String>()

    val position: EmbeddedPosition
        get() = when (state) {
            State.VALUE -> EmbeddedPosition.CSS_VALUE
            State.SINGLE_QUOTED, State.DOUBLE_QUOTED -> if(stringIsImport) {
                EmbeddedPosition.CSS_IMPORT
            } else if(stringIsUrl) {
                url.position
            } else {
                EmbeddedPosition.CSS_STRING
            }
            State.COMMENT -> EmbeddedPosition.CSS_COMMENT
            State.URL -> if(urlQuote != null) {
                url.position
            } else {
                EmbeddedPosition.CSS_URL
            }
        }

    fun print() {
        word.clear()
        atKeyword = false
        if(isInUrl()) {
            url.print()
        }
        if(state == State.URL && urlQuote == null) {
            urlStarted = true
        }
    }

    fun advance(c: Char, next: Char): Boolean {
        if (skipNext) {
            skipNext = false
            return true
        }

        return when (state) {
            State.VALUE -> {
                value(c, next)
                true
            }
            State.SINGLE_QUOTED -> string(c, '\'')
            State.DOUBLE_QUOTED -> string(c, '"')
            State.COMMENT -> {
                if (afterStar && c == '/') {
                    state = State.VALUE
                }
                afterStar = c == '*'
                true
            }
            State.URL -> url(c)
        }
    }

    private fun isInUrl(): Boolean {
        return ((state == State.SINGLE_QUOTED || state == State.DOUBLE_QUOTED) && stringIsUrl && !stringIsImport) ||
                (state == State.URL && urlQuote != null)
    }

    private fun value(c: Char, next: Char) {
        if(c.isLetterOrDigit() || c == '-' || c == '_') {
            word.append(c)
            return
        }

        val name = word.toString()
        word.clear()

        if(atKeyword && name.equals("import", ignoreCase = true)) {
            importPending = true
        }
        atKeyword = false

        when {
            escaped -> escaped = false
            c == '\\' -> escaped = true
            c == '"' || c == '\'' -> openString(c)
            c == '@' -> atKeyword = true
            c == ';' -> importPending = false
            c == '/' && next == '*' -> {
                state = State.COMMENT
                afterStar = false
                skipNext = true
            }
            c == '(' && name.equals("url", ignoreCase = true) -> {
                state = State.URL
                urlQuote = null
                urlQuoted = false
                urlStarted = false
            }
            c == '(' -> functions.addLast(name.lowercase())
            c == ')' -> functions.removeLastOrNull()
        }
    }

    private fun openString(quote: Char) {
        state = if(quote == '"') {
            State.DOUBLE_QUOTED
        } else {
            State.SINGLE_QUOTED
        }
        stringIsImport = importPending
        stringIsUrl = functions.any {
            it in URL_FUNCTIONS
        }
        url = UrlScanner()
    }

    private fun string(c: Char, quote: Char): Boolean {
        when {
            escaped -> escaped = false
            c == '\\' -> escaped = true
            c == quote -> {
                state = State.VALUE
                return true
            }
        }
        return if(stringIsUrl && !stringIsImport) {
            url.advance(c)
        } else {
            true
        }
    }

    private fun url(c: Char): Boolean {
        val quote = urlQuote
        when {
            escaped -> escaped = false
            c == '\\' -> escaped = true
            quote != null -> {
                if(c == quote) {
                    urlQuote = null
                    urlQuoted = true
                    return true
                }
                return url.advance(c)
            }
            (c == '"' || c == '\'') && !urlQuoted && !urlStarted -> {
                urlQuote = c
                url = UrlScanner()
            }
            c == ')' -> state = State.VALUE
            c > ' ' -> urlStarted = true
        }
        return true
    }

    private companion object {
        val URL_FUNCTIONS = setOf("image-set", "-webkit-image-set")
    }
}
