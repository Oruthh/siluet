package dev.siluet.html

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

class HTMLEscapeTest {

    @Test
    fun `escapes all html special characters`() {
        assertEquals("&lt;a href=&quot;x&quot;&gt;Tom &amp; Jerry&#39;s&lt;/a&gt;", HTMLEscape.escape("""<a href="x">Tom & Jerry's</a>"""))
    }

    @Test
    fun `null gives an empty string`() {
        assertEquals("", HTMLEscape.escape(null))
    }

    @Test
    fun `safe html is not escaped`() {
        assertEquals("<b>bold</b>", HTMLEscape.escape("<b>bold</b>".asSafeHTML()))
    }

    @Test
    fun `escapeTo appends the same text escape returns`() {
        val inputs = listOf(
            null, "", "plain", "&", "<>", "&start", "end&", "a & b < c", "\"'\"'", "Żółw & <spółka>", "&amp;",
            "<b>bold</b>".asSafeHTML(),
        )

        for(input in inputs) {
            val output = StringBuilder("before:")
            HTMLEscape.escapeTo(input, output)
            assertEquals("before:" + HTMLEscape.escape(input), output.toString(), "input: $input")
        }
    }

    @Test
    fun `escapeTo escapes the text given by toString`() {
        val input = object : CharSequence by "short" {
            override fun toString() = "<longer than the characters>"
        }

        val output = StringBuilder()
        HTMLEscape.escapeTo(input, output)

        assertEquals("&lt;longer than the characters&gt;", output.toString())
    }
}
