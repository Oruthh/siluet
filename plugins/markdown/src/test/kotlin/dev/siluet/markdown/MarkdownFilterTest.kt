package dev.siluet.markdown

import dev.siluet.markdown.support.renderLayout
import dev.siluet.markdown.support.renderMarkdown
import org.junit.jupiter.api.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/** `{{ text | markdown }}` renders CommonMark and tables to HTML that is printed without another escaping. */
class MarkdownFilterTest {

    @Test
    fun `renders a paragraph with emphasis`() {
        assertEquals(
            "<p>The deposit is <strong>refundable</strong> and <em>required</em>.</p>",
            renderMarkdown("The deposit is **refundable** and *required*."),
        )
    }

    @Test
    fun `renders several paragraphs`() {
        assertEquals("<p>One</p><p>Two</p>", renderMarkdown("One\n\nTwo"))
    }

    @Test
    fun `line endings may be CRLF or CR`() {
        for (lineEnding in listOf("\r\n", "\r")) {
            assertEquals("<h1>Terms</h1><p>Text</p>", renderMarkdown("# Terms\n\nText".replace("\n", lineEnding)))
        }
    }

    @Test
    fun `renders headings`() {
        assertEquals("<h1>Terms</h1><h2>Deposit</h2><h6>Note</h6>", renderMarkdown("# Terms\n\n## Deposit\n\n###### Note"))
        assertEquals("<h1>Terms</h1><h2>Deposit</h2>", renderMarkdown("Terms\n=====\n\nDeposit\n-------"))
    }

    @Test
    fun `renders bullet and ordered lists`() {
        assertEquals("<ul><li>Helmet</li><li>Gloves</li></ul>", renderMarkdown("- Helmet\n- Gloves"))
        assertEquals("<ol><li>Sign</li><li>Pay</li></ol>", renderMarkdown("1. Sign\n2. Pay"))
    }

    @Test
    fun `renders nested lists`() {
        val html = renderMarkdown("- Gear\n  - Helmet\n  - Gloves\n- Papers")

        assertContains(html, "<ul><li>Helmet</li><li>Gloves</li></ul>")
        assertContains(html, "<li>Papers</li>")
    }

    @Test
    fun `renders a block quote`() {
        assertEquals("<blockquote><p>Note</p></blockquote>", renderMarkdown("> Note"))
    }

    @Test
    fun `renders code as text`() {
        assertEquals("<p><code>a &lt; b</code></p>", renderMarkdown("`a < b`"))

        val block = renderMarkdown("```kotlin\nval a = \"<b>\"\n```")
        assertContains(block, "val a = &quot;&lt;b&gt;&quot;")
        assertFalse("class=" in block, block)
    }

    @Test
    fun `code spans follow the length of the backticks`() {
        assertEquals("<p><code>a`b</code></p>", renderMarkdown("``a`b``"))
        assertEquals("<p>`a <code>b</code></p>", renderMarkdown("\\`a `b`"))
        assertEquals("<p>``a <code>b</code></p>", renderMarkdown("``a `b`"))
    }

    @Test
    fun `renders inline, reference and automatic links`() {
        assertEquals("""<p><a href="/terms">Terms</a></p>""", renderMarkdown("[Terms](/terms)"))
        assertEquals("""<p><a href="/terms">Terms</a></p>""", renderMarkdown("[Terms][t]\n\n[t]: /terms"))
        assertEquals(
            """<p><a href="https://example.com/a?b=1&amp;c=2">https://example.com/a?b=1&amp;c=2</a></p>""",
            renderMarkdown("<https://example.com/a?b=1&c=2>"),
        )
    }

    @Test
    fun `renders a table with column alignment`() {
        assertEquals(
            "<table><thead><tr><th>Days</th><th align=\"right\">Price</th></tr></thead>" +
                    "<tbody><tr><td>1</td><td align=\"right\"><strong>200</strong></td></tr></tbody></table>",
            renderMarkdown("| Days | Price |\n| --- | ---: |\n| 1 | **200** |"),
        )
    }

    @Test
    fun `table rows have no classes`() {
        val html = renderMarkdown("| A |\n| --- |\n| 1 |\n| 2 |\n| 3 |")

        assertContains(html, "<tr><td>2</td></tr>")
        assertFalse("class=" in html, html)
    }

    @Test
    fun `table cells keep comparison signs and escaped pipes`() {
        val html = renderMarkdown("| Age | Code |\n| --- | --- |\n| > 18 | `a\\|b` |")

        assertContains(html, "<td>&gt; 18</td>")
        assertContains(html, "<code>a|b</code>")
    }

    @Test
    fun `dollar amounts are not math`() {
        assertEquals("<p>From $100 to $200, or \$x\$</p>", renderMarkdown("From $100 to $200, or \$x\$"))
    }

    @Test
    fun `escaped characters stay text`() {
        assertEquals("<p>5 * 3 * 2 and *star*</p>", renderMarkdown("5 * 3 * 2 and \\*star\\*"))
    }

    @Test
    fun `keeps Polish characters`() {
        assertEquals("<p>Zażółć <strong>gęślą</strong> jaźń</p>", renderMarkdown("Zażółć **gęślą** jaźń"))
    }

    @Test
    fun `prints nothing for null and an empty text`() {
        assertEquals("", renderMarkdown(null))
        assertEquals("", renderMarkdown(""))
    }

    @Test
    fun `wraps the result in no element of its own`() {
        assertEquals(
            "<div class=\"terms\"><p>Text</p></div>",
            renderLayout("<div class=\"terms\">{{ text | markdown }}</div>", mapOf("text" to "Text"))
                .replace(Regex(">\\s+<"), "><"),
        )
    }

    @Test
    fun `never evaluates template syntax in the text`() {
        assertEquals("<p>{{ secret }} @if(true) { x }</p>", renderMarkdown("{{ secret }} @if(true) { x }"))
    }
}
