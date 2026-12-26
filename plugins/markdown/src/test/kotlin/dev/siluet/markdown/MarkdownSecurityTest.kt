package dev.siluet.markdown

import dev.siluet.exception.SiluetLimitExceededException
import dev.siluet.markdown.support.markdownError
import dev.siluet.markdown.support.renderLayout
import dev.siluet.markdown.support.renderMarkdown
import org.junit.jupiter.api.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.time.Duration.Companion.milliseconds

/**
 * The text is untrusted: HTML in it is printed as text, the only tags and attributes on the page are the ones the
 * renderer writes, and every URL follows the schemes allowed on the engine.
 */
class MarkdownSecurityTest {

    private val allowedTag = Regex(
        "</?(?:p|strong|em|ul|ol|li|h[1-6]|blockquote|pre|code|hr|br|table|thead|tbody|tr|th|td|a|img)" +
                "(?: (?:href|src|alt)=\"[^\"<>]*\"| align=\"(?:left|center|right)\"| start=\"\\d+\")* ?/?>"
    )
    private val urlAttribute = Regex("(?:href|src)=\"([^\"]*)\"")

    private fun assertSafe(text: String, html: String) {
        val rest = allowedTag.replace(html, "")
        assertFalse('<' in rest || '>' in rest, "Unexpected markup for <$text>: $html")

        for (match in urlAttribute.findAll(html)) {
            val scheme = Regex("^([A-Za-z][A-Za-z0-9+.-]*):").find(match.groupValues[1])?.groupValues?.get(1)
            assertFalse(
                scheme != null && scheme.lowercase() !in setOf("http", "https", "mailto", "tel", "sms", "about"),
                "Unexpected URL for <$text>: $html",
            )
        }
    }

    private val attacks = listOf(
        // raw HTML
        "<b onclick=\"alert(1)\">click</b>",
        "text <span style=\"position:fixed;inset:0\">cover</span>",
        "<img src=x onerror=\"alert(1)\">",
        "<div onclick=\"alert(1)\" style=\"color:red\">\n\nblock\n\n</div>",
        "<style>body{display:none}</style>",
        "<script>alert(1)</script>",
        "<svg onload=\"alert(1)\">",
        "<iframe srcdoc=\"<script>alert(1)</script>\"></iframe>",
        "<a href=\"https://example.com\" onclick=\"alert(1)\">x</a>",
        "<!-- --><img src=x onerror=alert(1)>",
        "<!-- unclosed",
        "<?php echo 1 ?>",
        "<![CDATA[ <script>alert(1)</script> ]]>",
        "<form action=\"https://evil.example\"><input name=\"pin\"></form>",
        "> <img src=x onerror=alert(1)>",
        "- <img src=x onerror=alert(1)>",
        "# <img src=x onerror=alert(1)>",
        "| a |\n| --- |\n| <img src=x onerror=alert(1)> |",
        "[<img src=x onerror=alert(1)>](https://example.com)",
        "**<img src=x onerror=alert(1)>**",
        "\\<img src=x onerror=alert(1)>",
        "&lt;img src=x onerror=alert(1)&gt;",
        "&#60;img src=x onerror=alert(1)&#62;",
        "`<img src=x onerror=alert(1)>`",
        "    <script>alert(1)</script>",
        "```\n<script>alert(1)</script>\n```",
        // code language
        "```a\"onclick=\"alert(1)\ncode\n```",
        "```a&quot;onclick=&quot;alert(1)\ncode\n```",
        // URL schemes
        "[x](javascript:alert(1))",
        "[x](JaVaScRiPt:alert(1))",
        "[x](java&#115;cript:alert(1))",
        "[x](javascript&colon;alert(1))",
        "[x](<java\tscript:alert(1)>)",
        "[x](<  javascript:alert(1)>)",
        "[x](&#1;javascript:alert(1))",
        "[x](vbscript:msgbox(1))",
        "[x](data:text/html,<script>alert(1)</script>)",
        "[x](data:text/html;base64,PHNjcmlwdD4=)",
        "[x](file:///etc/passwd)",
        "[x][r]\n\n[r]: javascript:alert(1)",
        "<javascript:alert(1)>",
        "![x](javascript:alert(1))",
        "![x](data:image/svg+xml,<svg onload=alert(1)>)",
        "[![x](javascript:alert(1))](javascript:alert(1))",
        // leaving an attribute
        "[x](https://example.com/\"onclick=\"alert(1))",
        "[x](<https://example.com/\" onclick=\"alert(1)>)",
        "[x](https://example.com/&quot;onclick=&quot;alert(1))",
        "[x](https://example.com \"t&quot; onclick=&quot;alert(1)\")",
        "[x](https://example.com 't\" onclick=\"alert(1)')",
        "[x][r]\n\n[r]: https://example.com 't\" onclick=\"alert(1)'",
        "[x][r]\n\n[r]: <https://example.com/\" onclick=\"alert(1)>",
        "<https://example.com/\"onclick=\"alert(1)>",
        "![a\" onerror=\"alert(1)](x)",
        "![a&quot; onerror=&quot;alert(1)](x)",
        "![a](x\"onerror=\"alert(1))",
        "![<img src=x onerror=alert(1)>](x)",
    )

    @Test
    fun `attacks give only the renderer's own tags and attributes`() {
        for (attack in attacks) {
            assertSafe(attack, renderMarkdown(attack))
        }
    }

    @Test
    fun `attacks give only the renderer's own tags and attributes with images enabled`() {
        for (attack in attacks) {
            assertSafe(attack, renderMarkdown(attack) { images = true })
        }
    }

    @Test
    fun `attacks in a variable are text everywhere`() {
        val places = listOf("{v}", "**{v}**", "# {v}", "- {v}", "[{v}](/a)", "[x]({v})", "[x](/a/{v})", "![{v}](/a.jpg)", "![x]({v})")

        for (attack in attacks) {
            for (place in places) {
                assertSafe("$place <- $attack", renderMarkdown(place, mapOf("v" to attack)) { images = true })
            }
        }
    }

    @Test
    fun `raw HTML is visible as text`() {
        assertEquals(
            "<p>a &lt;b onclick=&quot;alert(1)&quot;&gt;c&lt;/b&gt;</p>",
            renderMarkdown("a <b onclick=\"alert(1)\">c</b>"),
        )
        assertContains(renderMarkdown("<script>alert(1)</script>"), "&lt;script&gt;alert(1)&lt;/script&gt;")
    }

    @Test
    fun `processing instructions and CDATA are visible as text`() {
        assertEquals(
            "<p>a &lt;?php echo 1 ?&gt; &lt;![CDATA[ b ]]&gt;</p>",
            renderMarkdown("a <?php echo 1 ?> <![CDATA[ b ]]>"),
        )
        assertEquals("<p><code>&lt;?php</code></p>", renderMarkdown("`<?php`"))
    }

    // --- URL schemes -----------------------------------------------------------------------------

    @Test
    fun `a scheme that is not allowed gives an invalid URL`() {
        assertEquals("""<p><a href="about:invalid#siluet">x</a></p>""", renderMarkdown("[x](javascript:alert(1))"))
    }

    @Test
    fun `a scheme that is not allowed fails in strict mode`() {
        assertEquals(
            "Filter 'markdown' failed: URL scheme 'javascript' is not allowed.",
            markdownError("[x](javascript:alert(1))", strict = true),
        )
    }

    @Test
    fun `follows the schemes allowed on the engine`() {
        val text = "[x](whatsapp://send?text=hi)"

        assertContains(renderMarkdown(text), "about:invalid#siluet")
        assertContains(
            renderMarkdown(text, engine = { allowedUrlSchemes = setOf("https", "whatsapp") }),
            """<a href="whatsapp://send?text=hi">""",
        )
    }

    // --- limits ----------------------------------------------------------------------------------

    @Test
    fun `too long text fails`() {
        assertEquals("<p>${"a".repeat(20)}</p>", renderMarkdown("a".repeat(20)) { maxInputLength = 20 })
        assertEquals(
            "Filter 'markdown' failed: text is longer than 20 characters (maxInputLength)",
            markdownError("a".repeat(21)) { maxInputLength = 20 },
        )
    }

    @Test
    fun `text has a length limit by default`() {
        assertContains(markdownError("a".repeat(1_000_000)), "maxInputLength")
    }

    @Test
    fun `counts nested quotes, lists and emphasis`() {
        val error = "Filter 'markdown' failed: text is nested deeper than 3 levels (maxNesting)"

        assertContains(renderMarkdown(">>> a") { maxNesting = 3 }, "a")
        assertEquals(error, markdownError(">>>> a") { maxNesting = 3 })
        assertContains(renderMarkdown("- - - a") { maxNesting = 3 }, "a")
        assertEquals(error, markdownError("- - - - a") { maxNesting = 3 })
        assertContains(renderMarkdown("> - **a**") { maxNesting = 3 }, "<strong>a</strong>")
        assertEquals(error, markdownError("> - **a *b***") { maxNesting = 3 })
    }

    @Test
    fun `very deep nesting fails with a message instead of a stack overflow`() {
        val texts = listOf(
            ">".repeat(5_000) + " a",
            "- ".repeat(5_000) + "a",
            "1. ".repeat(5_000) + "a",
            "*a ".repeat(5_000) + "b*".repeat(5_000),
            "**a ".repeat(5_000) + "b**".repeat(5_000),
        )

        for (text in texts) {
            assertContains(markdownError(text), "maxNesting", message = text.take(20))
        }
    }

    @Test
    fun `nesting is limited before the parser runs out of memory`() {
        for (marker in listOf(">", "> ", "- ", "1. ")) {
            val text = marker.repeat(99_000 / marker.length) + "a"

            assertContains(markdownError(text), "maxNesting", message = marker)
        }
    }

    /** Runs [block] on a thread with a small stack, which must finish in time. */
    private fun onSmallStack(name: String, block: () -> Unit) {
        var failure: Throwable? = null
        val thread = Thread(null, { try { block() } catch (e: Throwable) { failure = e } }, "small-stack", 512L * 1024)
        thread.isDaemon = true
        thread.start()
        thread.join(2_000)

        assertFalse(thread.isAlive, "Too slow: $name")
        failure?.let { throw AssertionError("Failed: $name", it) }
    }

    @Test
    fun `repeated syntax is neither slow nor deep`() {
        val fragments = listOf(
            "\\", "<a a=\"", "a=a ", "<", "&", "`a", "*a_b", "[a](b \"", "[a](<b", "a <!--", "\t", "|", "{a", "\\{a", "a\n", "\r", "<?", "<![CDATA[", "`\\",
        )

        for (fragment in fragments) {
            onSmallStack(fragment) {
                val repeated = fragment.repeat(50_000 / fragment.length)
                assertSafe(fragment, renderMarkdown(repeated))
                assertSafe(fragment, renderMarkdown("<a $repeated"))
            }
        }
    }

    @Test
    fun `output is limited while it is written`() {
        val table = "|" + "a|".repeat(5_000) + "\n|" + "-|".repeat(5_000) + "\n" + "a|\n".repeat(20_000)
        val value = mapOf("v" to "x".repeat(100_000))
        val limit = "output is longer than 1000000 characters (maxOutputLength)"

        assertContains(markdownError(table), limit)
        assertContains(markdownError("{v}".repeat(20_000), value), limit)
        assertContains(markdownError("[x](/" + "{v}".repeat(20_000) + ")", value), limit)
    }

    @Test
    fun `stops after the render timeout`() {
        val exception = assertFailsWith<SiluetLimitExceededException> {
            renderLayout(
                "{{ text | slow | markdown }}",
                mapOf("text" to "Text"),
                engine = {
                    renderTimeout = 100.milliseconds
                    filter<String>("slow") { apply { value, _ -> Thread.sleep(200); value } }
                },
            )
        }

        assertEquals(SiluetLimitExceededException.LimitType.RENDER_TIMEOUT, exception.limitType)
    }

    @Test
    fun `many siblings are not nesting`() {
        val html = renderMarkdown("- *a* **b**\n".repeat(500))

        assertEquals(500, Regex("<li>").findAll(html).count())
    }

    @Test
    fun `unclosed syntax is only text`() {
        for (text in listOf("[".repeat(5_000), "![".repeat(5_000), "`a".repeat(5_000), "<a ".repeat(5_000), "{a".repeat(5_000))) {
            assertSafe(text.take(20), renderMarkdown(text))
        }
    }
}
