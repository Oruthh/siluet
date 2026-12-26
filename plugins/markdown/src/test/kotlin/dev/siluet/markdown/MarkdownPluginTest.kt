package dev.siluet.markdown

import dev.siluet.Siluet
import dev.siluet.markdown.support.renderMarkdown
import org.junit.jupiter.api.Test
import java.util.Locale
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Options of [MarkdownPlugin], set in its `install` block. */
class MarkdownPluginTest {

    @Test
    fun `registers the markdown filter`() {
        val siluet = Siluet {
            defaultLocale = Locale.ENGLISH
            install(MarkdownPlugin)
        }

        assertTrue("markdown" in siluet.filters)
    }

    // --- images ----------------------------------------------------------------------------------

    @Test
    fun `images are off by default and stay visible as text`() {
        assertEquals("<p>![Bike](/bike.jpg)</p>", renderMarkdown("![Bike](/bike.jpg)"))
    }

    @Test
    fun `renders images when they are enabled`() {
        val html = renderMarkdown("![Red \"bike\"](/bike.jpg)") { images = true }

        assertContains(html, "src=\"/bike.jpg\"")
        assertContains(html, "alt=\"Red &quot;bike&quot;\"")
    }

    @Test
    fun `replaces variables in images`() {
        val html = renderMarkdown("![{name}]({photo})", mapOf("name" to "Honda", "photo" to "/honda.jpg")) { images = true }

        assertContains(html, "src=\"/honda.jpg\"")
        assertContains(html, "alt=\"Honda\"")
    }

    @Test
    fun `image URLs follow the allowed schemes`() {
        val html = renderMarkdown("![x](data:image/png;base64,AAAA)") { images = true }

        assertContains(html, "src=\"about:invalid#siluet\"")
    }

    // --- headingOffset ---------------------------------------------------------------------------

    @Test
    fun `headingOffset moves headings down and stops at h6`() {
        assertEquals(
            "<h3>A</h3><h4>B</h4><h6>C</h6><h6>D</h6>",
            renderMarkdown("# A\n\n## B\n\n##### C\n\n###### D") { headingOffset = 2 },
        )
        assertEquals("<h2>A</h2>", renderMarkdown("A\n=") { headingOffset = 1 })
    }

    // --- invalid options -------------------------------------------------------------------------

    private fun configError(configure: MarkdownConfig.() -> Unit): String =
        assertFailsWith<IllegalArgumentException> {
            Siluet {
                defaultLocale = Locale.ENGLISH
                install(MarkdownPlugin, configure)
            }
        }.message!!

    @Test
    fun `invalid options fail when the plugin is installed`() {
        assertContains(configError { headingOffset = -1 }, "headingOffset")
        assertContains(configError { headingOffset = 6 }, "headingOffset")
        assertContains(configError { maxInputLength = 0 }, "maxInputLength")
        assertContains(configError { maxOutputLength = 0 }, "maxOutputLength")
        assertContains(configError { maxNesting = 0 }, "maxNesting")
        assertContains(configError { maxNesting = 129 }, "maxNesting")
    }

    @Test
    fun `the largest allowed nesting renders`() {
        val html = renderMarkdown(">".repeat(128) + " a") { maxNesting = 128 }

        assertEquals(128, Regex("<blockquote>").findAll(html).count())
        assertFalse("&gt;" in html, html)
    }
}
