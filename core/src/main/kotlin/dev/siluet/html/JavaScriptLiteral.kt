package dev.siluet.html

import dev.siluet.render.PrintableText.NUMBER_PACKAGES

internal object JavaScriptLiteral {
    private const val ESCAPED = "\"'\\<>&`\$\u2028\u2029"

    fun of(value: Any?, text: (Any) -> CharSequence): String {
        return StringBuilder().also {
            write(value, it ,text)
        }.toString()
    }

    private fun write(value: Any?, out: StringBuilder, text: (Any) -> CharSequence) {
        when(value) {
            null -> out.append("null")
            is Boolean -> out.append(text(value))
            is Double, is Float -> {
                val number = (value as Number).toDouble()
                require(!number.isNaN()) { "NaN can't be printed in JavaScript" }
                require(!number.isInfinite()) { "Infinity can't be printed in JavaScript" }
                out.append(value.toString())
            }
            is Number -> {
                if(value.javaClass.packageName in NUMBER_PACKAGES) {
                    out.append(value.toString())
                } else {
                    writeString(text(value), out)
                }
            }
            is CharSequence -> writeString(value, out)
            is Map<*, *> -> value.entries.joinTo(out, ",", "{", "}") { (key, item) ->
                requireNotNull(key) { "A map with a null key can't be printed in JavaScript" }
                StringBuilder().also {
                    writeString(text(key), it)
                    it.append(':')
                    write(item, it, text)
                }
            }
            is Iterable<*> -> value.joinTo(out, ",", "[", "]") { item ->
                of(item, text)
            }
            is Array<*> -> value.joinTo(out, ",", "[", "]") { item ->
                of(item, text)
            }
            else -> writeString(text(value), out)
        }
    }

    private fun writeString(text: CharSequence, out: StringBuilder) {
        out.append("\"").append(escapeString(text)).append("\"")
    }

    fun escapeString(text: CharSequence): String {
        val out = StringBuilder(text.length + 16)
        var i = 0
        while (i < text.length) {
            val c = text[i]

            if(c.isHighSurrogate() && i + 1 < text.length && text[i + 1].isLowSurrogate()) {
                out.append(c).append(text[i + 1])
                i += 2
                continue
            }
            if (c < ' ' || c.isSurrogate() || c in ESCAPED) {
                out.append("\\u").append(c.code.toString(16).uppercase().padStart(4, '0'))
            } else {
                out.append(c)
            }
            i++
        }
        return out.toString()
    }
}
