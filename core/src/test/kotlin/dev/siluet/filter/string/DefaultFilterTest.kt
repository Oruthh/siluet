package dev.siluet.filter.string

import dev.siluet.filter.DeclaredFilter
import dev.siluet.adapter.ValueAdapters
import dev.siluet.blueprint.Template
import dev.siluet.exception.internal.RenderException
import dev.siluet.filter.BuiltInFilter
import dev.siluet.lexer.SiluetLexer
import dev.siluet.parser.SiluetParser
import dev.siluet.render.RenderContext
import dev.siluet.render.SiluetRenderer
import dev.siluet.render.attribute.RenderAttributes
import dev.siluet.security.ModelSecurityPolicy
import dev.siluet.support.testTheme
import org.junit.jupiter.api.Test
import java.time.ZoneOffset
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.time.TimeSource

/**
 * Tests for the `default` filter (issue #13).
 */
class DefaultFilterTest {

    private val filter = DeclaredFilter("default", DefaultFilter(), "Siluet")
    private val renderContext = RenderContext(
        locale = Locale.ENGLISH,
        zoneId = ZoneOffset.UTC,
        attributes = RenderAttributes.EMPTY,
        adapters = ValueAdapters.EMPTY
    )

    private fun apply(value: Any?, vararg args: Any?): Any? = filter.apply(value, args.toList(), emptyMap(), renderContext)

    // --- Missing argument ----------------------------------------------------------------------

    @Test
    fun `missing argument throws IllegalArgumentException with a clear message`() {
        val exception = assertFailsWith<IllegalArgumentException> {
            apply(null)
        }
        assertEquals("missing argument 'fallback'", exception.message)
    }

    @Test
    fun `missing argument is reported even when the value is present`() {
        // Template mistake should be detected regardless of the current data.
        assertFailsWith<IllegalArgumentException> {
            apply("John")
        }
    }

    // --- Fallback rules ------------------------------------------------------------------------

    @Test
    fun `null value returns the fallback`() {
        assertEquals("Guest", apply(null, "Guest"))
    }

    @Test
    fun `empty string returns the fallback`() {
        assertEquals("Guest", apply("", "Guest"))
    }

    @Test
    fun `empty CharSequence returns the fallback`() {
        assertEquals("Guest", apply(StringBuilder(), "Guest"))
    }

    @Test
    fun `non-empty string is returned unchanged`() {
        assertEquals("John", apply("John", "Guest"))
    }

    @Test
    fun `falsy non-string values are not replaced`() {
        // Only null and empty text count as missing; 0 and false are meaningful values.
        assertEquals(0, apply(0, "Guest"))
        assertEquals(false, apply(false, "Guest"))
    }

    @Test
    fun `fallback keeps its original type`() {
        assertEquals(42, apply(null, 42))
    }

    // --- Through the renderer ------------------------------------------------------------------

    private fun render(template: String, model: Map<String, Any?>): String {
        val tokens = SiluetLexer(template).tokenize()
        val ast = SiluetParser(tokens).parseAsNodeList()

        val renderer = SiluetRenderer(
            maxLoopIterations = 100,
            maxRenderDepth = 32,
            maxOutputSize = 10_000_000,
            maxRenderedNodes = 1_000_000,
            renderTimeout = null,
            strictMode = false,
            filters = BuiltInFilter.createAll(),
            timeSource = TimeSource.Monotonic,
            securityPolicy = ModelSecurityPolicy()
        )

        val theme = testTheme(renderer, filters = BuiltInFilter.createAll())

        return renderer.render(ast, model, Template(layout = "", sections = emptyList(), sourceName = ""), theme)
    }

    @Test
    fun `template with default and no argument fails with a clear render error`() {
        val exception = assertFailsWith<RenderException> {
            render("Hello, {{ name | default }}!", mapOf("name" to null))
        }
        assertTrue(
            exception.message.orEmpty().contains("missing argument 'fallback'"),
            "Unexpected message: ${exception.message}"
        )
    }

    @Test
    fun `template renders fallback for empty string`() {
        assertEquals("Welcome, Guest!", render("Welcome, {{ userName | default(\"Guest\") }}!", mapOf("userName" to "")))
    }

    @Test
    fun `template renders fallback for null and value when present`() {
        val template = "Welcome, {{ userName | default(\"Guest\") }}!"

        assertEquals("Welcome, Guest!", render(template, mapOf("userName" to null)))
        assertEquals("Welcome, Jane!", render(template, mapOf("userName" to "Jane")))
    }
}
