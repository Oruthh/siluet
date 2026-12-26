package dev.siluet.markdown.variables

import dev.siluet.html.HTMLEscape
import dev.siluet.markdown.renderer.MarkdownOutput
import dev.siluet.render.RenderContext
import java.net.URLEncoder

internal class MarkdownVariables(
    private val values: Map<String, Any?>,
    private val renderContext: RenderContext,
    private val output: MarkdownOutput,
) {
    private val names = mutableListOf<String>()
    private var literal = false

    fun mark(source: String): String {
        val clean = source.replace(MARK_START, '\uFFFD').replace(MARK_END, '\uFFFD')

        return VARIABLE.replace(clean) { match ->
            val (backslashes, name) = match.destructured
            if(backslashes.length % 2 == 1) {
                return@replace match.value
            }
            names += name
            "$backslashes$MARK_START${names.lastIndex}$MARK_END"
        }
    }

    fun insertIntoHtml(html: CharSequence): String {
        return replaceMarks(MARK, html) { name, _ ->
            if(literal) {
                "{$name}"
            } else {
                HTMLEscape.escape(valueOf(name))
            }
        }
    }

    fun insertIntoAttribute(attribute: CharSequence): String {
        return replaceMarks(MARK, attribute) { name, _ ->
            HTMLEscape.escape(valueOf(name).toString())
        }
    }

    fun insertIntoUrl(url: String): String {
        val queryStart = url.indexOfFirst { it == '?' || it == '#' }

        return replaceMarks(ENCODED_MARK, url) { name, start ->
            val value = valueOf(name).toString()
            when {
                start == 0 -> value
                queryStart in 0..<start -> encodeComponent(value)
                else -> encodePath(value, encodeLeadingSlash = url.hasSlashOrMarkBefore(start))
            }
        }
    }

    fun keepLiteral(block: () -> Unit) {
        literal = true
        try {
            block()
        } finally {
            literal = false
        }
    }

    private fun replaceMarks(mark: Regex, text: CharSequence, value: (String, Int) -> String): String {
        return mark.replace(text) { match ->
            val name = names.getOrNull(match.groupValues[1].toIntOrNull() ?: -1)
            if(name == null) {
                match.value
            } else {
                value(name, match.range.first).also(output::add)
            }
        }
    }

    private fun String.hasSlashOrMarkBefore(index: Int): Boolean {
        return this[index - 1] == '/' || startsWith(ENCODED_MARK_END, index - ENCODED_MARK_END.length)
    }

    private fun encodePath(value: String, encodeLeadingSlash: Boolean): String {
        if(encodeLeadingSlash && value.startsWith('/')) {
            return encodeComponent("/") + encodePath(value.substring(1), encodeLeadingSlash = false)
        }
        return value.split('/').joinToString("/", transform = ::encodeComponent)
    }

    private fun encodeComponent(value: String): String {
        return URLEncoder.encode(value, Charsets.UTF_8)
            .replace("+", "%20")
            .replace("*", "%2A")
            .replace("%7E", "~")
    }

    private fun valueOf(name: String): CharSequence {
        if(name !in values) {
            require(!renderContext.strictMode) {
                "missing variable '$name'"
            }
            return "{$name}"
        }
        return renderContext.printableText(values[name])
    }

    private companion object {
        const val MARK_START = '\uE000'
        const val MARK_END = '\uE001'
        const val ENCODED_MARK_START = "%EE%80%80"
        const val ENCODED_MARK_END = "%EE%80%81"

        val VARIABLE = Regex("""(?<!\\)(\\*+)\{([\p{L}_][\p{L}\p{N}_]*)}""")
        val MARK = Regex("$MARK_START([0-9]+)$MARK_END")
        val ENCODED_MARK = Regex("$ENCODED_MARK_START([0-9]+)$ENCODED_MARK_END")
    }
}