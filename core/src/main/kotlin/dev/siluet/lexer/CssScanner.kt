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
    private val word = StringBuilder()
    private var atKeyword = false
    private var importPending = false
    private var stringIsUrl = false
    private val functions = ArrayDeque<String>()

    val position: EmbeddedPosition
        get() = when (state) {
            State.VALUE -> EmbeddedPosition.CSS_VALUE
            State.SINGLE_QUOTED, State.DOUBLE_QUOTED -> if(stringIsUrl) {
                EmbeddedPosition.CSS_URL
            } else {
                EmbeddedPosition.CSS_STRING
            }
            State.COMMENT -> EmbeddedPosition.CSS_COMMENT
            State.URL -> EmbeddedPosition.CSS_URL
        }

    fun print() {
        word.clear()
        atKeyword = false
    }

    fun advance(c: Char, next: Char) {
        if (skipNext) {
            skipNext = false
            return
        }

        when (state) {
            State.VALUE -> value(c, next)
            State.SINGLE_QUOTED -> string(c, '\'')
            State.DOUBLE_QUOTED -> string(c, '"')
            State.COMMENT -> { if (afterStar && c == '/') state = State.VALUE; afterStar = c == '*' }
            State.URL -> url(c)
        }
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
            c == '"' -> {
                state = State.DOUBLE_QUOTED
                stringIsUrl = isUrlString()
            }
            c == '\'' -> {
                state = State.SINGLE_QUOTED
                stringIsUrl = isUrlString()
            }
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
            }
            c == '(' -> functions.addLast(name.lowercase())
            c == ')' -> functions.removeLastOrNull()
        }
    }

    private fun isUrlString(): Boolean {
        return importPending || functions.any {
            it in URL_FUNCTIONS
        }
    }

    private fun string(c: Char, quote: Char) {
        when {
            escaped -> escaped = false
            c == '\\' -> escaped = true
            c == quote -> state = State.VALUE
        }
    }

    private fun url(c: Char) {
        val quote = urlQuote
        when {
            escaped -> escaped = false
            c == '\\' -> escaped = true
            quote != null -> {
                if(c == quote) {
                    urlQuote = null
                }
            }
            c == '"' || c == '\'' -> urlQuote = c
            c == ')' -> state = State.VALUE
        }
    }

    private companion object {
        val URL_FUNCTIONS = setOf("image-set", "-webkit-image-set")
    }
}
