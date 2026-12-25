package dev.siluet.render

import dev.siluet.blueprint.Template
import dev.siluet.exception.internal.RenderException
import dev.siluet.lexer.SiluetLexer
import dev.siluet.parser.SiluetParser
import dev.siluet.security.ModelSecurityPolicy
import dev.siluet.support.testTheme
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.time.TimeSource

class TemplateBufferCapacityTest {

    private val renderer = SiluetRenderer(
        maxLoopIterations = 100,
        maxRenderDepth = 32,
        maxOutputSize = 1_000_000,
        maxRenderedNodes = 1_000_000,
        renderTimeout = null,
        strictMode = true,
        timeSource = TimeSource.Monotonic,
        securityPolicy = ModelSecurityPolicy()
    )
    private val theme = testTheme(renderer)

    private fun template() = Template(layout = "main", sections = emptyList(), sourceName = "templates/home.json")

    private fun render(view: String, model: Any, template: Template): String {
        val ast = SiluetParser(SiluetLexer(view, "views/inline.html").tokenize()).parseAsNodeList()
        return renderer.render(ast, model, template, theme)
    }

    @Test
    fun `a template remembers the capacity for its last output`() {
        val template = template()

        val long = render("{{ text }}", mapOf("text" to "x".repeat(20_000)), template)
        assertEquals(RenderBuffer.capacityFor(20_000), template.nextBufferCapacity)

        val short = render("{{ text }}", mapOf("text" to "short"), template)
        assertEquals(RenderBuffer.capacityFor(5), template.nextBufferCapacity)

        val longAgain = render("{{ text }}", mapOf("text" to "x".repeat(20_000)), template)
        assertEquals("short", short)
        assertEquals(long, longAgain)
    }

    @Test
    fun `a failed render does not change the remembered capacity`() {
        val template = template()
        render("{{ text }}", mapOf("text" to "x".repeat(20_000)), template)

        assertFailsWith<RenderException> { render("text {{ missing }}", emptyMap<String, Any>(), template) }

        assertEquals(RenderBuffer.capacityFor(20_000), template.nextBufferCapacity)
    }

    @Test
    fun `the remembered capacity is not a part of the template's identity`() {
        val rendered = template()
        render("{{ text }}", mapOf("text" to "x".repeat(20_000)), rendered)

        assertEquals(template(), rendered)
        assertEquals(template().hashCode(), rendered.hashCode())
    }
}
