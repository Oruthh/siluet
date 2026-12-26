package dev.siluet

import dev.siluet.exception.SiluetException
import dev.siluet.exception.SiluetLimitExceededException
import dev.siluet.exception.SiluetViewException
import dev.siluet.render.RenderContext
import dev.siluet.support.InMemorySiluetAssetLoader
import org.junit.jupiter.api.Test
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource

/**
 * Limits of a whole render, components, sections and blocks of custom directives included:
 * - `maxRenderedNodes` (default `1_000_000`): every rendered node (text, print, directive…) and every loop iteration
 *   counts as one;
 * - `maxOutputSize` (default `10_000_000` characters): the output, and the output of every block of a custom
 *   directive, which gets what is left of the limit of the output it is rendered for;
 * - `renderTimeout` (default `null`): checked before every node with the engine's time source.
 *
 * Exceeding a limit fails the render with [SiluetLimitExceededException], a [SiluetViewException] that points at the
 * node where the limit was reached and names the limit in [SiluetLimitExceededException.limit] and in the message.
 * The per-loop `maxLoopIterations` and the `maxRenderDepth` throw it too.
 *
 * An interrupted thread stops the render before the next node with a [SiluetViewException], and stays interrupted.
 */
class SiluetRenderLimitsTest {

    private fun siluet(configure: SiluetConfig.() -> Unit = {}): Siluet =
        Siluet {
            defaultLocale = Locale.ENGLISH
            directive("twice") { apply { body, _, out -> val text = body!!(); out.append(text).append(text) } }
            directive("silent") { apply { body, _, _ -> body!!() } }
            directive("discard") { apply { body, _, _ -> repeat(2_000) { body!!() } } }
            configure()
        }

    private fun render(
        layout: String,
        model: Map<String, Any?> = emptyMap(),
        assets: Map<String, String> = emptyMap(),
        template: String = """{ "layout": "main" }""",
        configure: SiluetConfig.() -> Unit = {},
    ): String =
        siluet(configure).theme {
            assetLoader = InMemorySiluetAssetLoader(
                mapOf("templates/home.json" to template, "layouts/main.html" to layout) + assets
            )
        }.render("home", model)

    private fun limitError(
        layout: String,
        model: Map<String, Any?> = emptyMap(),
        assets: Map<String, String> = emptyMap(),
        template: String = """{ "layout": "main" }""",
        configure: SiluetConfig.() -> Unit = {},
    ): SiluetLimitExceededException =
        assertFailsWith<SiluetLimitExceededException> { render(layout, model, assets, template, configure) }

    private fun SiluetException.assertMessageContains(vararg parts: String) {
        parts.forEach { assertTrue(message.orEmpty().contains(it), "Unexpected message: $message") }
    }

    private val thousand = (1..1_000).toList()

    // ============================================================================================
    // Settings
    // ============================================================================================

    @Test
    fun `defaults`() {
        val config = SiluetConfig()

        assertEquals(1_000_000, config.maxRenderedNodes)
        assertEquals(10_000_000, config.maxOutputSize)
        assertEquals(null, config.renderTimeout)
    }

    @Test
    fun `limits must be positive`() {
        assertFailsWith<IllegalArgumentException> { Siluet { maxRenderedNodes = 0 } }
            .let { assertTrue(it.message.orEmpty().contains("maxRenderedNodes must be greater than 0"), "Unexpected message: ${it.message}") }
        assertFailsWith<IllegalArgumentException> { Siluet { maxOutputSize = -1 } }
            .let { assertTrue(it.message.orEmpty().contains("maxOutputSize must be greater than 0"), "Unexpected message: ${it.message}") }
        assertFailsWith<IllegalArgumentException> { Siluet { renderTimeout = Duration.ZERO } }
            .let { assertTrue(it.message.orEmpty().contains("renderTimeout must be positive"), "Unexpected message: ${it.message}") }
    }

    @Test
    fun `limit error is a view error`() {
        val exception = limitError("{{ a }}{{ b }}", configure = { maxRenderedNodes = 1 })

        assertIs<SiluetViewException>(exception)
    }

    // ============================================================================================
    // maxRenderedNodes
    // ============================================================================================

    @Test
    fun `every node counts`() {
        val view = "a{{ x }}b"

        assertEquals("a1b", render(view, mapOf("x" to 1)) { maxRenderedNodes = 3 })
        val exception = limitError(view, mapOf("x" to 1)) { maxRenderedNodes = 2 }

        assertEquals(SiluetLimitExceededException.LimitType.MAX_RENDERED_NODES, exception.limitType)
        exception.assertMessageContains("Render limit exceeded: more than 2 rendered nodes (maxRenderedNodes)")
        assertEquals(1, exception.sourceLocation.line)
        assertEquals(9, exception.sourceLocation.column)
    }

    @Test
    fun `every loop iteration counts, also with an empty body`() {
        val view = "@for(i in items) {}"

        assertEquals("", render(view, mapOf("items" to listOf(1, 2, 3, 4, 5))) { maxRenderedNodes = 6 })
        assertEquals(
            SiluetLimitExceededException.LimitType.MAX_RENDERED_NODES,
            limitError(view, mapOf("items" to listOf(1, 2, 3, 4, 5))) { maxRenderedNodes = 5 }.limitType,
        )
    }

    @Test
    fun `nested loops are limited as a whole`() {
        val exception = limitError(
            "@for(a in items) {@for(b in items) {@for(c in items) {}}}",
            mapOf("items" to thousand),
        )

        assertEquals(SiluetLimitExceededException.LimitType.MAX_RENDERED_NODES, exception.limitType)
        exception.assertMessageContains("more than 1000000 rendered nodes")
    }

    @Test
    fun `exponential fan-out of components is limited`() {
        val components = (0 until 25).associate { i -> "components/c$i.html" to "@component(\"c${i + 1}\")@component(\"c${i + 1}\")" } +
            ("components/c25.html" to "x")

        val exception = limitError("@component(\"c0\")", assets = components)

        assertEquals(SiluetLimitExceededException.LimitType.MAX_RENDERED_NODES, exception.limitType)
        assertTrue(exception.sourceLocation.filePath.contains("components/c"), "Unexpected location: ${exception.sourceLocation}")
    }

    @Test
    fun `sections share the limit of the render`() {
        val exception = limitError(
            "@sections()",
            model = mapOf("items" to thousand),
            assets = mapOf("sections/heavy.html" to "@for(i in items) {<p>{{ i }}</p>}"),
            template = """{ "layout": "main", "sections": { "a": { "name": "heavy" }, "b": { "name": "heavy" }, "c": { "name": "heavy" } } }""",
        ) { maxRenderedNodes = 8_000 }

        assertEquals(SiluetLimitExceededException.LimitType.MAX_RENDERED_NODES, exception.limitType)
        assertTrue(exception.sourceLocation.filePath.contains("sections/heavy.html"), "Unexpected location: ${exception.sourceLocation}")
    }

    @Test
    fun `blocks of custom directives share the limit of the render`() {
        assertEquals(
            SiluetLimitExceededException.LimitType.MAX_RENDERED_NODES,
            limitError("@discard() {<p>{{ x }}</p>}", mapOf("x" to 1)) { maxRenderedNodes = 1_000 }.limitType,
        )
    }

    @Test
    fun `normal page renders within the default limits`() {
        val products = (1..1_000).map { mapOf("name" to "Product $it", "price" to it) }
        val output = render(
            "<ul>@for(p in products) {<li><h2>{{ p.name }}</h2><p>{{ p.price }}</p>@if(p.price > 500) {<b>new</b>}</li>}</ul>",
            mapOf("products" to products),
        )

        assertTrue(output.startsWith("<ul><li><h2>Product 1</h2><p>1</p></li>"))
    }

    // ============================================================================================
    // maxOutputSize
    // ============================================================================================

    @Test
    fun `output is limited`() {
        assertEquals("abc", render("abc") { maxOutputSize = 3 })

        val exception = limitError("abc") { maxOutputSize = 2 }

        assertEquals(SiluetLimitExceededException.LimitType.MAX_OUTPUT_SIZE, exception.limitType)
        exception.assertMessageContains("Render limit exceeded: more than 2 characters of output (maxOutputSize)")
    }

    @Test
    fun `large output is limited`() {
        val exception = limitError(
            "@for(a in items) {@for(b in items) {<i>{{ text }}</i>}}",
            mapOf("items" to thousand, "text" to "x".repeat(1_000)),
        ) { maxRenderedNodes = Int.MAX_VALUE }

        assertEquals(SiluetLimitExceededException.LimitType.MAX_OUTPUT_SIZE, exception.limitType)
        exception.assertMessageContains("more than 10000000 characters of output")
    }

    @Test
    fun `block of a custom directive gets what is left of the output limit`() {
        assertEquals("12345abab", render("12345@twice() {ab}") { maxOutputSize = 9 })
        assertEquals(SiluetLimitExceededException.LimitType.MAX_OUTPUT_SIZE, limitError("12345@twice() {ab}") { maxOutputSize = 8 }.limitType)
        assertEquals("12345", render("12345@silent() {abcde}") { maxOutputSize = 10 })
        assertEquals(SiluetLimitExceededException.LimitType.MAX_OUTPUT_SIZE, limitError("12345@silent() {abcdef}") { maxOutputSize = 10 }.limitType)
    }

    @Test
    fun `nested blocks get what is left of the block around them`() {
        assertEquals("12abab12abab", render("@twice() {12@twice() {ab}}") { maxOutputSize = 12 })
        assertEquals(SiluetLimitExceededException.LimitType.MAX_OUTPUT_SIZE, limitError("@twice() {12@twice() {ab}}") { maxOutputSize = 11 }.limitType)
        assertEquals("", render("@silent() {1234567@silent() {abc}}") { maxOutputSize = 10 })
        assertEquals(SiluetLimitExceededException.LimitType.MAX_OUTPUT_SIZE, limitError("@silent() {1234567@silent() {abcd}}") { maxOutputSize = 10 }.limitType)
    }

    // ============================================================================================
    // renderTimeout
    // ============================================================================================

    @Test
    fun `render stops after the timeout`() {
        val time = TestTimeSource()
        val view = "@for(i in items) {<i>{{ i | tick }}</i>}"
        val configure: SiluetConfig.() -> Unit = {
            timeSource = time
            renderTimeout = 1.seconds
            filter<Any>("tick") { apply { value, _ -> time += 300.milliseconds; value } }
        }

        assertEquals("<i>1</i><i>2</i><i>3</i>", render(view, mapOf("items" to listOf(1, 2, 3)), configure = configure))

        val exception = limitError(view, mapOf("items" to listOf(1, 2, 3, 4, 5)), configure = configure)

        assertEquals(SiluetLimitExceededException.LimitType.RENDER_TIMEOUT, exception.limitType)
        exception.assertMessageContains("Render limit exceeded: rendering took longer than 1s (renderTimeout)")
    }

    @Test
    fun `render without a timeout is not stopped by time`() {
        val time = TestTimeSource()

        assertEquals(
            "<i>1</i><i>2</i><i>3</i><i>4</i><i>5</i>",
            render("@for(i in items) {<i>{{ i | tick }}</i>}", mapOf("items" to listOf(1, 2, 3, 4, 5))) {
                timeSource = time
                filter<Any>("tick") { apply { value, _ -> time += 1.seconds; value } }
            },
        )
    }

    // ============================================================================================
    // checkCancelled
    // ============================================================================================

    @Test
    fun `filters, directives, translation tags and lazy globals can stop at the timeout`() {
        val views = listOf(
            "{{ \"a\" | work }}",
            "@if((\"a\" | work)) { x }",
            "@work()",
            "@silent() { {{ \"a\" | work }} }",
            "{{ \"key\" | t }}",
            "{{ \$work }}",
        )

        for (view in views) {
            val time = TestTimeSource()
            val start = time.markNow()
            val work: (RenderContext) -> String = { ctx ->
                repeat(10) {
                    time += 300.milliseconds
                    ctx.checkCancelled()
                }
                "done"
            }
            val exception = limitError(
                view,
                assets = mapOf("locales/en.json" to """{ "key": "{#work}x{/work}" }"""),
                configure = {
                    timeSource = time
                    renderTimeout = 1.seconds
                    filter<Any>("work") { apply { _, ctx -> work(ctx) } }
                    directive("work") { apply { _, ctx, out -> out.append(work(ctx)) } }
                    translationTag("work") { apply { _, _, ctx -> work(ctx) } }
                    global("work") { ctx -> work(ctx) }
                },
            )

            assertEquals(SiluetLimitExceededException.LimitType.RENDER_TIMEOUT, exception.limitType, view)
            exception.assertMessageContains("Render limit exceeded: rendering took longer than 1s (renderTimeout)")
            assertEquals(1200.milliseconds, start.elapsedNow(), view)
        }
    }

    @Test
    fun `checkCancelled does nothing without a timeout`() {
        assertEquals("a", render("{{ \"a\" | check }}") {
            filter<Any>("check") { apply { value, ctx -> ctx.checkCancelled(); value } }
        })
    }

    @Test
    fun `checkCancelled stops an interrupted render`() {
        try {
            val exception = assertFailsWith<SiluetViewException> {
                render("{{ \"a\" | check }}") {
                    filter<Any>("check") {
                        apply { value, ctx ->
                            Thread.currentThread().interrupt()
                            ctx.checkCancelled()
                            value
                        }
                    }
                }
            }

            exception.assertMessageContains("Render interrupted")
            assertFalse(exception is SiluetLimitExceededException)
        } finally {
            Thread.interrupted()
        }
    }

    // ============================================================================================
    // Interruption
    // ============================================================================================

    @Test
    fun `interrupted thread stops the render and stays interrupted`() {
        Thread.currentThread().interrupt()
        try {
            val exception = assertFailsWith<SiluetViewException> { render("abc") }

            exception.assertMessageContains("Render interrupted")
            assertTrue(Thread.currentThread().isInterrupted)
        } finally {
            Thread.interrupted()
        }
    }

    // ============================================================================================
    // Existing limits
    // ============================================================================================

    @Test
    fun `loop limit names its limit`() {
        val exception = limitError("@for(i in items) {<i>{{ i }}</i>}", mapOf("items" to (1..1_001).toList()))

        assertEquals(SiluetLimitExceededException.LimitType.MAX_LOOP_ITERATIONS, exception.limitType)
        exception.assertMessageContains("Loop iteration limit of 1000 exceeded")
    }

    @Test
    fun `render depth limit names its limit`() {
        val exception = limitError("@component(\"self\")", assets = mapOf("components/self.html" to "@component(\"self\")"))

        assertEquals(SiluetLimitExceededException.LimitType.MAX_RENDER_DEPTH, exception.limitType)
        exception.assertMessageContains("Maximum render depth (32) exceeded")
    }
}
