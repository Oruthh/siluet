package dev.siluet.lexer

internal class JsScanner {
    private enum class State {
        CODE,
        SINGLE_QUOTED,
        DOUBLE_QUOTED,
        TEMPLATE,
        LINE_COMMENT,
        BLOCK_COMMENT,
        REGEX,
        REGEX_CLASS
    }

    private var state = State.CODE
    private var escaped = false
    private var skipNext = false
    private var afterStar = false

    private var regexAllowed = true
    private val word = StringBuilder()
    private var propertyName = false
    private var previous = '\u0000'

    private val substitutions = ArrayDeque<Int>()

    val position: EmbeddedPosition
        get() = when(state) {
            State.CODE -> EmbeddedPosition.JS_CODE
            State.SINGLE_QUOTED, State.DOUBLE_QUOTED, State.TEMPLATE -> EmbeddedPosition.JS_STRING
            State.REGEX -> EmbeddedPosition.JS_REGEX
            else -> EmbeddedPosition.JS_COMMENT
        }

    fun print() {
        endWord()
        if(state == State.CODE) {
            regexAllowed = false
        }
    }

    fun advance(c: Char, next: Char) {
        if(skipNext) {
            skipNext = false
            return
        }

        when(state) {
            State.CODE -> code(c, next)
            State.SINGLE_QUOTED -> string(c, '\'')
            State.DOUBLE_QUOTED -> string(c, '"')
            State.TEMPLATE -> template(c, next)
            State.LINE_COMMENT -> if (c == '\n' || c == '\r' || c == '\u2028' || c == '\u2029') {
                state = State.CODE
            }
            State.BLOCK_COMMENT -> {
                if (afterStar && c == '/') {
                    state = State.CODE
                }
                afterStar = c == '*'
            }
            State.REGEX -> regex(c)
            State.REGEX_CLASS -> when {
                escaped -> escaped = false
                c == '\\' -> escaped = true
                c == ']' -> state = State.REGEX
            }
        }
    }

    private fun code(c: Char, next: Char) {
        if (c.isLetterOrDigit() || c == '_' || c == '$') {
            if(word.isEmpty()) {
                propertyName = previous == '.'
            }
            word.append(c)
            previous = c
            return
        }
        endWord()
        if(c.isWhitespace()) {
            return
        }
        val increment = (c == '+' || c == '-') && previous == c
        when {
            c == '\'' -> state = State.SINGLE_QUOTED
            c == '"' -> state = State.DOUBLE_QUOTED
            c == '`' -> state = State.TEMPLATE
            c == '/' && next == '/' -> {
                state = State.LINE_COMMENT
                skipNext = true
                return
            }
            c == '/' && next == '*' -> {
                state = State.BLOCK_COMMENT
                afterStar = false
                skipNext = true
                return
            }
            c == '/' && regexAllowed -> state = State.REGEX
            c == '{' -> {
                substitutions.addOpenBraces(1)
                regexAllowed = true
            }
            c == '}' && substitutions.lastOrNull() == 0 -> {
                substitutions.removeLast()
                state = State.TEMPLATE
            }
            c == '}' -> {
                substitutions.addOpenBraces(-1)
                regexAllowed = true
            }
            c == ')' || c == ']' -> regexAllowed = false
            increment -> regexAllowed = false
            else -> regexAllowed = true
        }
        previous = if(increment) {
            '\u0000'
        } else {
            c
        }
    }

    private fun string(c: Char, quote: Char) {
        when {
            escaped -> escaped = false
            c == '\\' -> escaped = true
            c == quote -> {
                state = State.CODE
                regexAllowed = false
            }
        }
    }

    private fun template(c: Char, next: Char) {
        when {
            escaped -> escaped = false
            c == '\\' -> escaped = true
            c == '`' -> {
                state = State.CODE
                regexAllowed = false
            }
            c == '$' && next == '{' -> {
                substitutions.addLast(0)
                state = State.CODE
                regexAllowed = true
                skipNext = true
            }
        }
    }

    private fun regex(c: Char) {
        when {
            escaped -> escaped = false
            c == '\\' -> escaped = true
            c == '[' -> state = State.REGEX_CLASS
            c == '/' -> {
                state = State.CODE
                regexAllowed = false
            }
        }
    }

    private fun endWord() {
        if(word.isEmpty()) {
            return
        }
        regexAllowed = !propertyName && word.toString() in REGEX_KEYWORDS
        word.clear()
    }

    private fun ArrayDeque<Int>.addOpenBraces(delta: Int) {
        if (isNotEmpty()) {
            addLast(removeLast() + delta)
        }
    }

    private companion object {
        val REGEX_KEYWORDS = setOf(
            "return", "typeof", "instanceof", "in", "of", "new", "delete", "void",
            "throw", "case", "do", "else", "yield", "await",
        )
    }
}
