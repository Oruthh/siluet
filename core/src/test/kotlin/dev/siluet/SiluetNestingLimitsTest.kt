package dev.siluet

import dev.siluet.exception.SiluetBlueprintException
import dev.siluet.exception.SiluetException
import dev.siluet.exception.SiluetLocaleException
import dev.siluet.exception.SiluetViewException
import dev.siluet.support.InMemorySiluetAssetLoader
import org.junit.jupiter.api.Test
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * Fixed nesting limits, so that no input ends with a `StackOverflowError`:
 * - an expression can be nested at most 64 levels deep: every operator, `!`, `.property` and pair of parentheses
 *   adds a level; arguments of filters and directives are expressions of their own;
 * - blocks of directives can be nested at most 128 levels deep, counting the blocks of every view of the render;
 *   a single view that goes deeper fails when it loads, views that go deeper together fail the render;
 * - `maxRenderDepth` must be between 1 and 128;
 * - JSON nested too deeply in templates, section groups and locale files fails with the exception of that file.
 */
class SiluetNestingLimitsTest {

    private fun render(
        layout: String,
        model: Map<String, Any?> = mapOf("x" to true),
        assets: Map<String, String> = emptyMap(),
        template: String = """{ "layout": "main" }""",
        configure: SiluetConfig.() -> Unit = {},
    ): String =
        Siluet {
            defaultLocale = Locale.ENGLISH
            directive("box") { apply { body, _, out -> out.append("[").append(body!!()).append("]") } }
            configure()
        }.theme {
            assetLoader = InMemorySiluetAssetLoader(
                mapOf("templates/home.json" to template, "layouts/main.html" to layout, "locales/en.json" to "{}") + assets
            )
        }.render("home", model)

    private fun SiluetException.assertMessageContains(vararg parts: String) {
        parts.forEach { assertTrue(message.orEmpty().contains(it), "Unexpected message: $message") }
    }

    private fun viewError(layout: String, model: Map<String, Any?> = mapOf("x" to true), assets: Map<String, String> = emptyMap()): SiluetViewException =
        assertFailsWith<SiluetViewException> { render(layout, model, assets) }

    private fun parens(depth: Int, inner: String = "x"): String = "(".repeat(depth) + inner + ")".repeat(depth)

    private fun ifs(depth: Int, inner: String = "x"): String = "@if(true) {".repeat(depth) + inner + "}".repeat(depth)

    private val selfMap: Map<String, Any?> = mutableMapOf<String, Any?>("n" to "ok").also { it["a"] = it }

    // ============================================================================================
    // Expressions
    // ============================================================================================

    @Test
    fun `parentheses can be nested 64 levels`() {
        assertEquals("true", render("{{ ${parens(64)} }}"))
        viewError("{{ ${parens(65)} }}").assertMessageContains("Expression is nested too deeply (more than 64 levels)")
    }

    @Test
    fun `negations can be nested 64 levels`() {
        assertEquals("true", render("{{ ${"!".repeat(64)}x }}"))
        viewError("{{ ${"!".repeat(65)}x }}").assertMessageContains("Expression is nested too deeply (more than 64 levels)")
    }

    @Test
    fun `a chain of 64 operators is allowed`() {
        assertEquals("true", render("{{ ${List(65) { "x" }.joinToString(" && ")} }}"))
        viewError("{{ ${List(66) { "x" }.joinToString(" && ")} }}").assertMessageContains("Expression is nested too deeply")
        assertEquals("true", render("{{ ${List(65) { "x" }.joinToString(" == ")} }}"))
        viewError("{{ ${List(66) { "x" }.joinToString(" == ")} }}").assertMessageContains("Expression is nested too deeply")
    }

    @Test
    fun `a chain of 64 property reads is allowed`() {
        assertEquals("ok", render("{{ x${".a".repeat(63)}.n }}", mapOf("x" to selfMap)))
        viewError("{{ x${".a".repeat(64)}.n }}", mapOf("x" to selfMap)).assertMessageContains("Expression is nested too deeply")
    }

    @Test
    fun `parentheses and operators add up`() {
        assertEquals("true", render("{{ ${"(!".repeat(32)}x${")".repeat(32)} }}"))
        viewError("{{ ${"(!".repeat(33)}x${")".repeat(33)} }}").assertMessageContains("Expression is nested too deeply")
    }

    @Test
    fun `arguments of filters and directives are expressions of their own`() {
        assertEquals("1", render("{{ ${parens(64, "y")} | default(${parens(64, "1")}) }}", mapOf("y" to null)))
        viewError("{{ y | default(${parens(65, "1")}) }}", mapOf("y" to null)).assertMessageContains("Expression is nested too deeply")
        assertEquals("x", render("@if(${parens(64)}) {x}"))
        viewError("@if(${parens(65)}) {x}").assertMessageContains("Expression is nested too deeply")
    }

    @Test
    fun `expression error points at the view`() {
        val exception = viewError("<p>\n{{ ${parens(65)} }}</p>")

        assertEquals(2, exception.sourceLocation.line)
        assertTrue(exception.sourceLocation.filePath.contains("layouts/main.html"), "Unexpected location: ${exception.sourceLocation}")
    }

    @Test
    fun `huge expressions fail with a view error`() {
        viewError("{{ ${parens(20_000)} }}").assertMessageContains("Expression is nested too deeply")
        viewError("{{ ${"!".repeat(20_000)}x }}").assertMessageContains("Expression is nested too deeply")
        viewError("{{ ${List(20_000) { "x" }.joinToString(" && ")} }}").assertMessageContains("Expression is nested too deeply")
        viewError("{{ x${".a".repeat(20_000)} }}", mapOf("x" to selfMap)).assertMessageContains("Expression is nested too deeply")
    }

    // ============================================================================================
    // Blocks
    // ============================================================================================

    @Test
    fun `blocks can be nested 128 levels in a view`() {
        assertEquals("x", render(ifs(128)))

        val exception = viewError(ifs(129))

        exception.assertMessageContains("Blocks are nested too deeply (more than 128 levels)")
        assertEquals(1, exception.sourceLocation.line)
        assertEquals(2 + 11 * 128, exception.sourceLocation.column)
    }

    @Test
    fun `every kind of block counts`() {
        val mixed = "@for(i in items) {@if(false) {}@else {@box() {".repeat(43) + "x" + "}}}".repeat(43)

        assertFailsWith<SiluetViewException> { render(mixed, mapOf("items" to listOf(1))) }
            .assertMessageContains("Blocks are nested too deeply")
        assertEquals(
            "[".repeat(42) + "x" + "]".repeat(42),
            render("@for(i in items) {@if(false) {}@else {@box() {".repeat(42) + "x" + "}}}".repeat(42), mapOf("items" to listOf(1))),
        )
    }

    @Test
    fun `blocks of every view of the render count together`() {
        val layout = ifs(100, "@component(\"inner\")")

        assertEquals("x", render(layout, assets = mapOf("components/inner.html" to ifs(28))))

        val exception = viewError(layout, assets = mapOf("components/inner.html" to ifs(29)))

        exception.assertMessageContains("Blocks are nested too deeply (more than 128 levels)")
        assertTrue(exception.sourceLocation.filePath.contains("components/inner.html"), "Unexpected location: ${exception.sourceLocation}")
    }

    @Test
    fun `huge block nesting fails with a view error`() {
        viewError(ifs(20_000)).assertMessageContains("Blocks are nested too deeply")
    }

    // ============================================================================================
    // maxRenderDepth
    // ============================================================================================

    @Test
    fun `maxRenderDepth must be between 1 and 128`() {
        Siluet { defaultLocale = Locale.ENGLISH; maxRenderDepth = 128 }

        listOf(0, 129).forEach { depth ->
            assertFailsWith<IllegalArgumentException> { Siluet { maxRenderDepth = depth } }
                .let { assertEquals("maxRenderDepth must be between 1 and 128", it.message) }
        }
    }

    // ============================================================================================
    // JSON
    // ============================================================================================

    private fun nestedArrays(depth: Int): String = "[".repeat(depth) + "]".repeat(depth)

    @Test
    fun `deeply nested JSON in a template fails with a blueprint error`() {
        assertEquals(
            "x",
            render("x", template = """{ "layout": "main", "sections": { "s": { "name": "s", "properties": { "p": ${nestedArrays(30)} } } } }"""),
        )

        assertFailsWith<SiluetBlueprintException> {
            render("x", template = """{ "layout": "main", "sections": { "s": { "name": "s", "properties": { "p": ${nestedArrays(20_000)} } } } }""")
        }.assertMessageContains("JSON")
    }

    @Test
    fun `deeply nested JSON in a section group fails with a blueprint error`() {
        assertFailsWith<SiluetBlueprintException> {
            render(
                "@sections(\"deep\")",
                assets = mapOf("sections/groups/deep.json" to """{ "sections": { "s": { "name": "s", "properties": { "p": ${nestedArrays(20_000)} } } } }"""),
            )
        }.assertMessageContains("JSON")
    }

    @Test
    fun `deeply nested JSON in a locale file fails with a locale error`() {
        val deep = "{\"a\":".repeat(20_000) + "\"x\"" + "}".repeat(20_000)

        assertFailsWith<SiluetLocaleException> {
            render("{{ \"k\" | t }}", assets = mapOf("locales/en.json" to """{ "k": "v", "deep": $deep }"""))
        }.assertMessageContains("JSON")
    }

    @Test
    fun `deeply nested plural translations fail with a locale error`() {
        val D = '$'
        val deep = "{\"${D}plural\":\"n\",\"${D}other\":".repeat(20_000) + "\"x\"" + "}".repeat(20_000)

        assertFailsWith<SiluetLocaleException> {
            render("{{ \"k\" | t(n = 1) }}", assets = mapOf("locales/en.json" to """{ "k": $deep }"""))
        }.assertMessageContains("JSON")
    }

    // ============================================================================================
    // Stack
    // ============================================================================================

    @Test
    fun `the deepest page within all limits renders on a 512 KB stack`() {
        val components = (1..31).associate { i -> "components/c$i.html" to "@if(true) {@component(\"c${i + 1}\")}" } +
            ("components/c32.html" to "@if(true) {<b>{{ ${parens(64, "true")} }}</b>}")
        var result: Any? = null

        val thread = Thread(null, {
            result = try {
                render(ifs(96, "@component(\"c1\")"), assets = components)
            } catch (e: Throwable) {
                e
            }
        }, "small-stack", 512L * 1024)
        thread.start()
        thread.join()

        assertEquals("<b>true</b>", result, "Unexpected result: $result")
    }
}
