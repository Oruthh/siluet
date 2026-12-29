package dev.siluet.html

internal object UrlEncoder {
    const val INVALID_URL = "about:invalid#siluet"

    private const val HEX = "0123456789ABCDEF"
    private const val NOT_VALID_IN_URL = " \"'<>\\`{}|^"
    private val SCHEME = Regex("^([A-Za-z][A-Za-z0-9+.-]*):")

    sealed interface Start {
        data class Allowed(val url: String): Start
        data class Rejected(val scheme: String): Start
    }

    fun start(text: CharSequence, allowedSchemes: Set<String>): Start {
        val scheme = schemeOf(text)
        if (scheme != null && scheme !in allowedSchemes) {
            return Start.Rejected(scheme)
        }
        val cleaned = text.toString()
            .trim { it <= ' ' }
            .filter { it != '\t' && it != '\n' && it != '\r' }
        return Start.Allowed(normalize(cleaned))
    }

    fun path(text: CharSequence, encodeLeadingSlash: Boolean): String {
        val value = text.toString()
        if(encodeLeadingSlash && value.startsWith("/")) {
            return "%2F" + path(value.substring(1), false)
        }
        return value.split('/').joinToString("/") {
            component(it)
        }
    }

    fun component(text: CharSequence): String {
        val out = StringBuilder(text.length + 16)
        appendUnreservedOrEncoded(text, out)
        return out.toString()
    }

    fun schemeOf(text: CharSequence): String? {
        val cleaned = text.toString().trim {
            it <= ' '
        }.filter {
            it != '\t' && it != '\n' && it != '\r'
        }

        return SCHEME.find(cleaned)?.groupValues?.get(1)?.lowercase()
    }

    private fun normalize(text: String): String {
        val out = StringBuilder(text.length + 16)
        var i = 0
        while(i < text.length) {
            val c = text[i]
            when {
                c == '%' && i + 2 < text.length && text[i + 1].isHex() && text[i + 2].isHex() -> out.append(c)
                c == '%' -> out.append("%25")
                c.code < 0x20 || c.code == 0x7F || c in NOT_VALID_IN_URL -> appendEncoded(c.toString(), out)
                c.code >= 0x80 -> {
                    val end = if(c.isHighSurrogate() && i + 1 < text.length && text[i + 1].isLowSurrogate()) {
                        i + 2
                    } else {
                        i + 1
                    }
                    appendEncoded(text.substring(i, end), out)
                    i = end
                    continue
                }
                else -> out.append(c)
            }
            i++
        }
        return out.toString()
    }

    private fun appendUnreservedOrEncoded(text: CharSequence, out: StringBuilder) {
        for(byte in text.toString().toByteArray(Charsets.UTF_8)) {
            val b = byte.toInt() and 0xFF
            val c = b.toChar()
            if(c in 'A'..'Z' || c in 'a'..'z' || c in '0'..'9' || c == '-' || c == '.' || c == '_' || c == '~') {
                out.append(c)
            } else {
                out.append('%').append(HEX[b shr 4]).append(HEX[b and 0xF])
            }
        }
    }

    private fun appendEncoded(text: String, out: StringBuilder) {
        for(byte in text.toByteArray(Charsets.UTF_8)) {
            val b = byte.toInt() and 0xFF
            out.append('%').append(HEX[b shr 4]).append(HEX[b and 0xF])
        }
    }

    private fun Char.isHex(): Boolean {
        return this in '0'..'9' || this in 'a'..'f' || this in 'A'..'F'
    }
}
