package dev.siluet.html

/**
 * HTML escaping used by Siluet when printing values, available to custom filters and directives.
 *
 * Directives write to their output as it is, so any value that comes from arguments or from the
 * model must be written with [escapeTo], or escaped with [escape] first. Filters can use it to escape the
 * untrusted part of a value before marking the result as [SafeHTML]. Both take text: turn any
 * other value into text first with [dev.siluet.render.RenderContext.printableText], which follows
 * the same rules as `{{ }}`.
 */
object HTMLEscape {
    /**
     * Returns [input] as text that is safe to put into HTML content and quoted attribute values.
     *
     * - `null` gives an empty string.
     * - [SafeHTML] is returned as it is, without escaping, the same way it is printed in a template.
     * - In any other text, `&`, `<`, `>`, `"` and `'` are replaced with `&amp;`, `&lt;`, `&gt;`,
     *   `&quot;` and `&#39;`.
     *
     * Text that is already escaped is escaped again, so escape a value exactly once.
     *
     * ### Example:
     * ```kotlin
     * directive("badge") {
     *     val label = positional<String>("label")
     *     apply { _, _, out ->
     *         out.append("<span class=\"badge\">")
     *         out.append(HTMLEscape.escape(args[label]))
     *         out.append("</span>")
     *     }
     * }
     * ```
     *
     * @see escapeTo
     */
    fun escape(input: CharSequence?): String {
        if(input == null){
            return ""
        }

        if(input is SafeHTML) {
            return input.toString()
        }

        val text = input.toString()
        if (text.isEmpty()){
            return ""
        }

        var hasSpecialChar = false
        for (i in text.indices) {
            val c = text[i]
            if (c == '&' || c == '<' || c == '>' || c == '"' || c == '\'') {
                hasSpecialChar = true
                break
            }
        }

        if (!hasSpecialChar) {
            return text
        }

        val buffer = StringBuilder(text.length + 16)
        escapeTo(text, buffer)
        return buffer.toString()
    }

    /**
     * Appends [input] to [output] as text that is safe to put into HTML content and quoted attribute values.
     *
     * Writes the same text [escape] returns, without creating a string in between, so prefer it in directives, which
     * write to their output directly. `null` appends nothing and [SafeHTML] is appended as it is, without escaping.
     *
     * ### Example:
     * ```kotlin
     * directive("badge") {
     *     val label = positional<String>("label")
     *     apply { _, _, out ->
     *         out.append("<span class=\"badge\">")
     *         HTMLEscape.escapeTo(args[label], out)
     *         out.append("</span>")
     *     }
     * }
     * ```
     */
    fun escapeTo(input: CharSequence?, output: Appendable) {
        if(input == null) {
            return
        }
        if(input is SafeHTML) {
            output.append(input.toString())
            return
        }

        val text = input.toString()

        if(text.isEmpty()) {
            return
        }

        var start = 0
        for(index in text.indices) {
            val replacement = when(text[index]) {
                '&' -> "&amp;"
                '<' -> "&lt;"
                '>' -> "&gt;"
                '"' -> "&quot;"
                '\'' -> "&#39;"
                else -> continue
            }
            output.append(text, start, index)
            output.append(replacement)
            start = index + 1
        }
        output.append(text, start, text.length)
    }
}
