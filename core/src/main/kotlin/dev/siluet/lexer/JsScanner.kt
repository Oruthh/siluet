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

    private enum class Slash { REGEX, DIVISION, UNKNOWN }

    private var slash = Slash.REGEX

    private var ambiguous = false

    private val word = StringBuilder()
    private var propertyName = false
    private var separatedFromDot = false
    private var previous = '\u0000'
    private var dots = 0

    private var gap = false

    private var lineStart = true
    private var decrementAtLineStart = false

    private val substitutions = ArrayDeque<Int>()
    private val parens = ArrayDeque<Slash>()

    private var slashAfterParens = Slash.DIVISION

    val position: EmbeddedPosition
        get() = if(ambiguous) EmbeddedPosition.JS_AMBIGUOUS else when(state) {
            State.CODE -> EmbeddedPosition.JS_CODE
            State.SINGLE_QUOTED, State.DOUBLE_QUOTED, State.TEMPLATE -> EmbeddedPosition.JS_STRING
            State.REGEX -> EmbeddedPosition.JS_REGEX
            else -> EmbeddedPosition.JS_COMMENT
        }

    fun print() {
        endWord()
        if(state == State.CODE) {
            token(PRINT, Slash.DIVISION)
        }
    }

    fun advance(c: Char, next: Char) {
        if(ambiguous) {
            return
        }
        if(skipNext) {
            skipNext = false
            return
        }

        when(state) {
            State.CODE -> code(c, next)
            State.SINGLE_QUOTED -> string(c, '\'')
            State.DOUBLE_QUOTED -> string(c, '"')
            State.TEMPLATE -> template(c, next)
            State.LINE_COMMENT -> if (isLineTerminator(c)) {
                state = State.CODE
                lineStart = true
            }
            State.BLOCK_COMMENT -> {
                if (afterStar && c == '/') {
                    state = State.CODE
                }
                afterStar = c == '*'
                if (isLineTerminator(c)) {
                    lineStart = true
                }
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
        if (isIdentifierPart(c)) {
            if(word.isEmpty()) {
                propertyName = previous == '.' || previous == '#'
                separatedFromDot = previous == '.' && gap
            }
            word.append(c)
            previous = c
            gap = false
            lineStart = false
            decrementAtLineStart = false
            dots = 0
            return
        }
        endWord()
        if(c.isWhitespace() || c == '\uFEFF') {
            gap = true
            if(isLineTerminator(c)) {
                lineStart = true
            }
            return
        }
        if(c == '/' && (next == '/' || next == '*')) {
            state = if(next == '/') State.LINE_COMMENT else State.BLOCK_COMMENT
            afterStar = false
            skipNext = true
            gap = true
            return
        }
        when {
            c == '\\' || (c == '#' && next == '!') || (c == '>' && decrementAtLineStart && !gap) -> ambiguous = true
            c == '\'' -> openString(State.SINGLE_QUOTED, c)
            c == '"' -> openString(State.DOUBLE_QUOTED, c)
            c == '`' -> openString(State.TEMPLATE, c)
            c == '/' -> {
                when {
                    slash == Slash.REGEX -> state = State.REGEX
                    // `let a` ends at the line break, `x = a` does not; after `)`, `]` and a print it is always a division.
                    slash == Slash.UNKNOWN || (lineStart && previous !in ")]$PRINT") -> ambiguous = true
                }
                token(c, Slash.REGEX)
            }
            (c == '+' || c == '-') && next == c -> {
                val atLineStart = lineStart
                val after = if(lineStart && slash == Slash.DIVISION) Slash.REGEX else slash
                token(c, after)
                decrementAtLineStart = c == '-' && atLineStart
                skipNext = true
            }
            c == '.' -> {
                val count = dots + 1
                if(count == 3) {
                    token('\u0000', Slash.REGEX)
                } else {
                    token(c, Slash.DIVISION)
                    dots = count
                }
            }
            c == '(' -> {
                parens.addLast(slashAfterParens)
                token(c, Slash.REGEX)
            }
            c == ')' -> token(c, parens.removeLastOrNull() ?: Slash.DIVISION)
            c == ']' -> token(c, Slash.DIVISION)
            c == '{' -> {
                substitutions.addOpenBraces(1)
                token(c, Slash.REGEX)
            }
            c == '}' && substitutions.lastOrNull() == 0 -> {
                substitutions.removeLast()
                state = State.TEMPLATE
            }
            c == '}' -> {
                substitutions.addOpenBraces(-1)
                token(c, Slash.UNKNOWN)
            }
            else -> token(c, Slash.REGEX)
        }
    }

    private fun token(c: Char, slashAfter: Slash) {
        previous = c
        slash = slashAfter
        slashAfterParens = Slash.DIVISION
        gap = false
        lineStart = false
        decrementAtLineStart = false
        dots = 0
    }

    private fun openString(quoted: State, c: Char) {
        token(c, Slash.DIVISION)
        state = quoted
    }

    private fun string(c: Char, quote: Char) {
        when {
            escaped -> escaped = false
            c == '\\' -> escaped = true
            c == quote -> {
                state = State.CODE
                slash = Slash.DIVISION
            }
        }
    }

    private fun template(c: Char, next: Char) {
        when {
            escaped -> escaped = false
            c == '\\' -> escaped = true
            c == '`' -> {
                state = State.CODE
                slash = Slash.DIVISION
            }
            c == '$' && next == '{' -> {
                substitutions.addLast(0)
                state = State.CODE
                slash = Slash.REGEX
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
                slash = Slash.DIVISION
            }
        }
    }

    private fun endWord() {
        if(word.isEmpty()) {
            return
        }
        val text = word.toString()
        slash = when {
            text !in REGEX_KEYWORDS && text !in CONTEXTUAL_KEYWORDS -> Slash.DIVISION
            propertyName && !separatedFromDot -> Slash.DIVISION
            propertyName || text in CONTEXTUAL_KEYWORDS -> Slash.UNKNOWN
            else -> Slash.REGEX
        }
        slashAfterParens = when {
            text == "await" && !propertyName -> slashAfterParens
            text !in CONTROL_FLOW_KEYWORDS || (propertyName && !separatedFromDot) -> Slash.DIVISION
            propertyName -> Slash.UNKNOWN
            else -> Slash.REGEX
        }
        word.clear()
    }

    private fun isIdentifierPart(c: Char): Boolean {
        return c.isLetterOrDigit() || c == '_' || c == '$' || (c.code >= 0x80 && !c.isWhitespace() && c != '\uFEFF')
    }

    private fun isLineTerminator(c: Char): Boolean {
        return c == '\n' || c == '\r' || c == '\u2028' || c == '\u2029'
    }

    private fun ArrayDeque<Int>.addOpenBraces(delta: Int) {
        if (isNotEmpty()) {
            addLast(removeLast() + delta)
        }
    }

    private companion object {
        const val PRINT = '\u0000'
        val REGEX_KEYWORDS = setOf(
            "return", "typeof", "instanceof", "in", "new", "delete", "void", "throw", "case", "do", "else",
            "default", "extends", "break", "continue", "debugger",
        )
        val CONTEXTUAL_KEYWORDS = setOf("of", "yield", "await")
        val CONTROL_FLOW_KEYWORDS = setOf("if", "for", "while", "with")
    }
}