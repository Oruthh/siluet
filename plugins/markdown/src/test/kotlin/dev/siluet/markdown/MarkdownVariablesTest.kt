package dev.siluet.markdown

import dev.siluet.exception.SiluetSecurityException
import dev.siluet.html.asSafeHTML
import dev.siluet.markdown.support.markdownError
import dev.siluet.markdown.support.renderLayout
import dev.siluet.markdown.support.renderMarkdown
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

/**
 * `{name}` in the text is replaced with the named argument `name` of the filter after the text is parsed, so a value
 * is always text: it never becomes Markdown or HTML.
 */
class MarkdownVariablesTest {

    private class Customer

    @Test
    fun `replaces a variable in text`() {
        assertEquals(
            "<p>The deposit is <strong>500 zł</strong>.</p>",
            renderMarkdown("The deposit is **{deposit}**.", mapOf("deposit" to "500 zł")),
        )
    }

    @Test
    fun `replaces a variable in headings, lists and tables`() {
        val variables = mapOf("name" to "Honda")

        assertEquals("<h2>Honda</h2>", renderMarkdown("## {name}", variables))
        assertEquals("<ul><li>Honda</li></ul>", renderMarkdown("- {name}", variables))
        assertContains(renderMarkdown("| {name} |\n| --- |\n| {name} |", variables), "<td>Honda</td>")
    }

    @Test
    fun `replaces several variables and repeated ones`() {
        assertEquals(
            "<p>1-2-1</p>",
            renderMarkdown("{first}-{second}-{first}", mapOf("first" to 1, "second" to 2)),
        )
    }

    @Test
    fun `variable names may contain underscores and digits`() {
        val variables = mapOf("first_name" to "Jan", "last_name" to "Nowak", "line2" to "Wrocław")

        assertEquals("<p>Jan Nowak, Wrocław</p>", renderMarkdown("{first_name} {last_name}, {line2}", variables))
        assertEquals("<p><em>Jan</em></p>", renderMarkdown("_{first_name}_", variables))
    }

    @Test
    fun `prints values like a template does`() {
        assertEquals(
            "<p>1500.50 true</p>",
            renderMarkdown("{amount} {paid}", mapOf("amount" to BigDecimal("1500.50"), "paid" to true)),
        )
    }

    @Test
    fun `argument can be a filtered expression`() {
        assertEquals(
            "<p>JAN</p>",
            renderLayout("{{ text | markdown(name = (user | uppercase)) }}", mapOf("text" to "{name}", "user" to "Jan"))
                .trim(),
        )
    }

    // --- values are text -------------------------------------------------------------------------

    @Test
    fun `Markdown in a value stays text`() {
        assertEquals(
            "<p>Hi **Jan** [win](https://evil.example) `x`</p>",
            renderMarkdown("Hi {name}", mapOf("name" to "**Jan** [win](https://evil.example) `x`")),
        )
    }

    @Test
    fun `a value can't start a new block`() {
        val html = renderMarkdown("Name: {name}", mapOf("name" to "Jan\n\n# Heading\n\n- item"))

        assertFalse("<h1" in html || "<li" in html, html)
    }

    @Test
    fun `a value at the start of a line can't become a block`() {
        assertEquals("<p># Heading</p>", renderMarkdown("{name}", mapOf("name" to "# Heading")))
    }

    @Test
    fun `HTML in a value is escaped`() {
        assertEquals(
            "<p>&lt;img src=x onerror=&quot;alert(1)&quot;&gt;</p>",
            renderMarkdown("{name}", mapOf("name" to "<img src=x onerror=\"alert(1)\">")),
        )
    }

    @Test
    fun `an entity in a value is not decoded`() {
        assertEquals("<p>&amp;lt;b&amp;gt;</p>", renderMarkdown("{name}", mapOf("name" to "&lt;b&gt;")))
    }

    @Test
    fun `a variable in a value is not replaced`() {
        assertEquals("<p>{second}</p>", renderMarkdown("{first}", mapOf("first" to "{second}", "second" to "leak")))
    }

    @Test
    fun `SafeHTML is inserted as it is`() {
        assertEquals("<p><b>new</b></p>", renderMarkdown("{badge}", mapOf("badge" to "<b>new</b>".asSafeHTML())))
    }

    @Test
    fun `a value that is not meant to be printed fails`() {
        assertFailsWith<SiluetSecurityException> { renderMarkdown("{customer}", mapOf("customer" to Customer())) }
    }

    // --- links -----------------------------------------------------------------------------------

    @Test
    fun `replaces a variable in a link destination`() {
        val variables = mapOf("url" to "https://example.com/terms?a=1&b=2", "slug" to "deposit")

        assertEquals(
            """<p><a href="https://example.com/terms?a=1&amp;b=2">Terms</a></p>""",
            renderMarkdown("[Terms]({url})", variables),
        )
        assertEquals("""<p><a href="/help/deposit">Help</a></p>""", renderMarkdown("[Help](/help/{slug})", variables))
        assertEquals(
            """<p><a href="/help/deposit">Help</a></p>""",
            renderMarkdown("[Help][h]\n\n[h]: /help/{slug}", variables),
        )
    }

    @Test
    fun `replaces a variable in a link text`() {
        assertEquals(
            """<p><a href="/bikes">Honda</a></p>""",
            renderMarkdown("[{name}](/bikes)", mapOf("name" to "Honda")),
        )
    }

    @Test
    fun `checks the scheme of a link after replacing variables`() {
        assertEquals(
            """<p><a href="about:invalid#siluet">x</a></p>""",
            renderMarkdown("[x]({url})", mapOf("url" to "javascript:alert(1)")),
        )
        assertEquals(
            """<p><a href="about:invalid#siluet">x</a></p>""",
            renderMarkdown("[x]({a}{b})", mapOf("a" to "javascript:", "b" to "alert(1)")),
        )
    }

    @Test
    fun `a value can't complete a scheme`() {
        val href = """href="javascript%3Aalert%281%29""""

        assertContains(renderMarkdown("[x]({a}{b})", mapOf("a" to "java", "b" to "script:alert(1)")), href)
        assertContains(renderMarkdown("[x](java{b})", mapOf("b" to "script:alert(1)")), href)
    }

    @Test
    fun `a value inside a link destination stays in its part of the URL`() {
        fun href(destination: String, vararg variables: Pair<String, String>): String =
            Regex("href=\"([^\"]*)\"").find(renderMarkdown("[x]($destination)", mapOf(*variables)))!!.groupValues[1]

        assertEquals("/%2Fevil.example", href("/{v}", "v" to "/evil.example"))
        assertEquals("%2F/evil.example", href("{a}{b}", "a" to "", "b" to "//evil.example"))
        assertEquals("https://example.com%40evil.example", href("https://example.com{v}", "v" to "@evil.example"))
        assertEquals("/a/b/c%3Fd%23e/edit", href("/a/{v}/edit", "v" to "b/c?d#e"))
        assertEquals("/s?q=a%26admin%3D1%2F", href("/s?q={v}", "v" to "a&admin=1/"))
        assertEquals("/s#a%2Fb", href("/s#{v}", "v" to "a/b"))
        assertEquals("/a/100%25%20%C5%BC%2A~", href("/a/{v}", "v" to "100% ż*~"))
    }

    @Test
    fun `a value can't leave the href attribute`() {
        val html = renderMarkdown("[x](/a/{slug})", mapOf("slug" to "\" onclick=\"alert(1)"))

        assertEquals("""<p><a href="/a/%22%20onclick%3D%22alert%281%29">x</a></p>""", html)
    }

    @Test
    fun `private use characters in a value don't insert another variable`() {
        val text = "[x]({a}) {b}"
        val script = "javascript:alert(1)"

        for (index in 0..1) {
            for (value in listOf("\uE000$index\uE001", "%EE%80%80$index%EE%80%81")) {
                val html = renderMarkdown(text, mapOf("a" to value, "b" to script))

                assertFalse("href=\"javascript:" in html, html)
            }
        }
    }

    // --- code and literal braces -----------------------------------------------------------------

    @Test
    fun `does not replace variables in code`() {
        val variables = mapOf("name" to "Jan")

        assertEquals("<p><code>{name}</code></p>", renderMarkdown("`{name}`", variables))
        assertContains(renderMarkdown("```\n{name}\n```", variables), "{name}")
        assertContains(renderMarkdown("    {name}", variables), "{name}")
    }

    @Test
    fun `a backslash keeps the braces`() {
        assertEquals("<p>{name}</p>", renderMarkdown("\\{name}", mapOf("name" to "Jan"), strict = true))
    }

    @Test
    fun `braces that are not a variable stay text`() {
        val text = "{} { name } {a-b} {1} {open"

        assertEquals("<p>$text</p>", renderMarkdown(text, mapOf("name" to "Jan"), strict = true))
    }

    // --- missing and null ------------------------------------------------------------------------

    @Test
    fun `a missing variable stays visible without strict mode`() {
        assertEquals("<p>Deposit: {deposit}</p>", renderMarkdown("Deposit: {deposit}"))
    }

    @Test
    fun `a missing variable fails in strict mode`() {
        assertEquals(
            "Filter 'markdown' failed: missing variable 'deposit'",
            markdownError("Deposit: {deposit}", mapOf("name" to "Jan"), strict = true),
        )
        assertEquals(
            "Filter 'markdown' failed: missing variable 'url'",
            markdownError("[Terms]({url})", strict = true),
        )
    }

    @Test
    fun `null prints nothing, also in strict mode`() {
        assertEquals("<p>Note: .</p>", renderMarkdown("Note: {note}.", mapOf("note" to null)))
        assertEquals("<p>Note: .</p>", renderMarkdown("Note: {note}.", mapOf("note" to null), strict = true))
    }

    @Test
    fun `an unused variable is ignored`() {
        assertEquals("<p>Text</p>", renderMarkdown("Text", mapOf("name" to "Jan"), strict = true))
    }

    @Test
    fun `one engine renders different values`() {
        val layout = "{{ text | markdown(name = a) }}{{ text | markdown(name = b) }}"
        val html = renderLayout(layout, mapOf("text" to "{name}", "a" to "Jan", "b" to "Anna"))

        assertContains(html, "<p>Jan</p>")
        assertContains(html, "<p>Anna</p>")
    }
}
