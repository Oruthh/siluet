package dev.siluet.html

internal object CssValue {
    private val FUNCTIONS = setOf("rgb", "rgba", "hsl", "hsla", "var")
    private const val SAFE_IN_STRING = " _-.,"

    fun isAllowed(text: CharSequence): Boolean {
        if(text.isBlank()) {
            return text.isEmpty()
        }
        val end = Parser(text).list(0) ?: return false
        return end == text.length
    }

    fun escapeString(text: CharSequence): String {
        return buildString(text.length + 16) {
            for (c in text) {
                if (c.code >= 0x80 || c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c in SAFE_IN_STRING) {
                    append(c)
                } else {
                    append('\\').append(c.code.toString(16).uppercase()).append(' ')
                }
            }
        }
    }

    private class Parser(private val s: CharSequence) {
        private fun at(i: Int): Char {
            return if(i < s.length){
                s[i]
            } else {
                '\u0000'
            }
        }

        private fun spaces(start: Int): Int {
            var i = start
            while (at(i) == ' ') {
                i++
            }
            return i
        }

        fun list(start: Int): Int? {
            var i = item(spaces(start))
                ?: return null

            while (true) {
                val afterSpaces = spaces(i)
                val separator = at(afterSpaces)
                val next = if (separator == ',' || separator == '/') {
                    spaces(afterSpaces + 1)
                } else {
                    afterSpaces
                }
                if(next == i) {
                    return i
                }
                val end = item(next) ?: return if (separator == ',' || separator == '/') {
                    null
                } else {
                    afterSpaces
                }
                i = end
            }
        }

        private fun item(i: Int): Int? {
            return hex(i) ?: number(i) ?: function(i) ?: identifier(i)
        }

        private fun hex(start: Int): Int? {
            if(at(start) != '#') {
                return null
            }
            var i = start + 1
            while(at(i).isHexDigit()) {
                i++
            }
            val digits = i - start - 1
            return if(digits in setOf(3, 4, 6, 8) && !at(i).isNameChar()) {
                i
            } else {
                null
            }
        }

        private fun number(start: Int): Int? {
            var i = start
            if (at(i) == '+' || at(i) == '-') {
                i++
            }
            val digitsStart = i
            while (at(i).isAsciiDigit()) {
                i++
            }
            if(at(i) == '.' && at(i + 1).isAsciiDigit()) {
                i++
                while (at(i).isAsciiDigit()) {
                    i++
                }
            }
            if(i == digitsStart) {
                return null
            }
            if(at(i) == '%') {
                return i + 1
            }
            while (at(i).isAsciiLetter()){
                i++
            }
            return if(at(i).isNameChar()) {
                null
            } else {
                i
            }
        }

        private fun identifier(start: Int): Int? {
            var i = start
            if(at(i) == '-') i++
            if(at(i) == '-') i++
            if(!at(i).isLetter() && at(i) != '_') {
                return null
            }
            while (at(i).isNameChar()) {
                i++
            }
            return i
        }

        private fun function(start: Int): Int? {
            val nameEnd = identifier(start)
                ?: return null

            if(at(nameEnd) != '(' || s.substring(start, nameEnd).lowercase() !in FUNCTIONS) {
                return null
            }

            val listEnd = list(nameEnd + 1)
                ?: return null

            val close = spaces(listEnd)
            return if(at(close) == ')') {
                close + 1
            } else {
                null
            }
        }

        private fun Char.isHexDigit(): Boolean {
            return this in '0'..'9' || this in 'a'..'f' || this in 'A'..'F'
        }
        private fun Char.isAsciiDigit(): Boolean {
            return this in '0'..'9'
        }
        private fun Char.isAsciiLetter(): Boolean {
            return this in 'a'..'z' || this in 'A'..'Z'
        }
        private fun Char.isNameChar(): Boolean {
            return isLetterOrDigit() || this == '-' || this == '_'
        }
    }
}
