package dev.siluet.markdown.renderer

internal class MarkdownOutput(private val maxOutputLength: Int) {
    private var length = 0L

    fun add(text: CharSequence) {
        length += text.length
        require(length <= maxOutputLength) {
            "output is longer than $maxOutputLength characters (maxOutputLength)"
        }
    }
}
