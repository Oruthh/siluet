package dev.siluet.render

import dev.siluet.exception.internal.RenderException
import dev.siluet.filter.SiluetFilter
import dev.siluet.filter.string.TruncateFilter
import dev.siluet.filter.string.UpperCaseFilter
import dev.siluet.security.annotation.SiluetModel
import dev.siluet.support.rawFilter
import dev.siluet.support.renderInline
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** Counts and records reads of its properties, to check how often and in which order arguments are evaluated. */
@SiluetModel
class ArgumentReadRecorder {
    val reads = mutableListOf<String>()

    val first: String
        get() = "1".also { reads += "first" }

    val second: String
        get() = "2".also { reads += "second" }

    val third: String
        get() = "3".also { reads += "third" }
}

/**
 * Rendering filters with named arguments: what the filter receives, in which scope arguments are evaluated,
 * and strict mode.
 *
 * Components used here (`components/` in test resources):
 * - `named-args-tag`: prints `[{{ label | tag(prefix = prefix) }}]`
 */
class SiluetFilterNamedArgumentsTest {

    /** Prints what the filter received: `value|positional|named`. */
    private val probe = rawFilter { value, args, namedArgs, _ -> "$value|$args|$namedArgs" }

    private val tag = rawFilter { value, _, namedArgs, _ -> "${namedArgs["prefix"]}-$value" }

    private val filters: Map<String, SiluetFilter<*>> = mapOf("probe" to probe, "tag" to tag)

    private fun render(template: String, model: Any? = Unit, strictMode: Boolean = false) =
        renderInline(template, model, filters = filters, strictMode = strictMode)

    private fun renderError(
        template: String,
        model: Any? = Unit,
        filters: Map<String, SiluetFilter<*>> = this.filters,
        strictMode: Boolean = false,
    ): RenderException = assertFailsWith<RenderException> {
        renderInline(template, model, filters = filters, strictMode = strictMode)
    }

    // --- what the filter receives -----------------------------------------------------------------

    @Test
    fun `filter receives named arguments`() {
        assertEquals(
            "10|[]|{currency=EUR}",
            render("""{{ price | probe(currency = "EUR") }}""", mapOf("price" to 10))
        )
    }

    @Test
    fun `filter receives evaluated values of named arguments`() {
        val model = mapOf("price" to 10, "order" to mapOf("currency" to "PLN", "items" to 3))

        assertEquals(
            "10|[]|{currency=PLN, display=code, many=true}",
            render("""{{ price | probe(currency = order.currency, display = "code", many = order.items > 1) }}""", model)
        )
    }

    @Test
    fun `named arguments keep their source order`() {
        assertEquals(
            "x|[]|{z=1, a=2, m=3}",
            render("""{{ "x" | probe(z = 1, a = 2, m = 3) }}""")
        )
    }

    @Test
    fun `positional and named arguments are passed separately`() {
        assertEquals(
            "text|[80]|{suffix=…}",
            render("""{{ "text" | probe(80, suffix = "…") }}""")
        )
    }

    @Test
    fun `filter called without named arguments receives an empty map`() {
        assertEquals("x|[]|{}", render("""{{ "x" | probe }}"""))
        assertEquals("x|[]|{}", render("""{{ "x" | probe() }}"""))
        assertEquals("x|[1, 2]|{}", render("""{{ "x" | probe(1, 2) }}"""))
    }

    @Test
    fun `named argument with a null value is passed as null`() {
        assertEquals("x|[]|{fallback=null}", render("""{{ "x" | probe(fallback = missing) }}"""))
        assertEquals("x|[]|{fallback=null}", render("""{{ "x" | probe(fallback = null) }}"""))
    }

    @Test
    fun `comparison is passed as a positional argument`() {
        assertEquals(
            "x|[true]|{}",
            render("""{{ "x" | probe(currency == "EUR") }}""", mapOf("currency" to "EUR"))
        )
    }

    @Test
    fun `chain where only some filters use named arguments`() {
        val filters = mapOf(
            "a" to rawFilter { value, args, namedArgs, _ -> "a($value,$args,$namedArgs)" },
            "b" to rawFilter { value, args, namedArgs, _ -> "b($value,$args,$namedArgs)" },
            "c" to rawFilter { value, args, namedArgs, _ -> "c($value,$args,$namedArgs)" },
        )

        assertEquals(
            "c(b(a(v,[1],{}),[],{mode=x}),[],{})",
            renderInline("""{{ "v" | a(1) | b(mode = "x") | c }}""", filters = filters)
        )
    }

    @Test
    fun `arguments are evaluated once, left to right`() {
        val recorder = ArgumentReadRecorder()

        assertEquals(
            "x|[3]|{b=2, a=1}",
            render("""{{ "x" | probe(rec.third, b = rec.second, a = rec.first) }}""", mapOf("rec" to recorder))
        )
        assertEquals(listOf("third", "second", "first"), recorder.reads)
    }

    @Test
    fun `result of a filter with named arguments is escaped`() {
        assertEquals(
            "&lt;b&gt;-x",
            render("""{{ "x" | tag(prefix = "<b>") }}""")
        )
    }

    // --- scope -----------------------------------------------------------------------------------

    @Test
    fun `named arguments see loop variables`() {
        val model = mapOf("items" to listOf(mapOf("name" to "Mug", "code" to "M1"), mapOf("name" to "Tee", "code" to "T2")))

        assertEquals(
            "[M1-Mug][T2-Tee]",
            render("""@for(item in items) {[{{ item.name | tag(prefix = item.code) }}]}""", model)
        )
    }

    @Test
    fun `named arguments see the root model and loop variables together`() {
        val model = mapOf("shop" to "S", "items" to listOf("a", "b"))

        assertEquals(
            "[S-a][S-b]",
            render("""@for(item in items) {[{{ item | tag(prefix = shop) }}]}""", model)
        )
    }

    @Test
    fun `named arguments inside a component see the component parameters`() {
        val model = mapOf("product" to mapOf("name" to "Mug"), "shop" to mapOf("code" to "S1"))

        assertEquals(
            "[S1-Mug]",
            render("""@component("named-args-tag", label = product.name, prefix = shop.code)""", model)
        )
    }

    @Test
    fun `named arguments inside a component do not see the root model`() {
        val model = mapOf("label" to "Root", "prefix" to "R")

        assertEquals(
            "[null-Mug]",
            render("""@component("named-args-tag", label = "Mug")""", model)
        )
    }

    // --- html contexts ---------------------------------------------------------------------------

    @Test
    fun `named arguments in an attribute value`() {
        assertEquals(
            """<a title="P-x">x</a>""",
            render("""<a title="{{ "x" | tag(prefix = 'P') }}">x</a>""")
        )
    }

    @Test
    fun `named arguments in a script`() {
        assertEquals(
            """<script>const p = "P-x";</script>""",
            render("""<script>const p = "{{ "x" | tag(prefix = "P") }}";</script>""")
        )
    }

    @Test
    fun `named arguments in a style`() {
        assertEquals(
            """<style>.a::after { content: "P-x"; }</style>""",
            render("""<style>.a::after { content: "{{ "x" | tag(prefix = "P") }}"; }</style>""")
        )
    }

    // --- strict mode -----------------------------------------------------------------------------

    @Test
    fun `undefined variable in a named argument fails in strict mode at the variable`() {
        val exception = renderError("""{{ "x" | probe(currency = curency) }}""", strictMode = true)

        assertEquals("Undefined variable 'curency'", exception.message)
        assertEquals(1 to 27, exception.sourceLocation.line to exception.sourceLocation.column)
    }

    @Test
    fun `undefined property in a named argument fails in strict mode`() {
        val exception = renderError(
            """{{ "x" | probe(currency = order.curency) }}""",
            model = mapOf("order" to mapOf("currency" to "EUR")),
            strictMode = true,
        )

        assertEquals("Undefined property 'curency' of 'order'", exception.message)
    }

    @Test
    fun `strict mode reports the first undefined argument from the left`() {
        assertEquals(
            "Undefined variable 'one'",
            renderError("""{{ "x" | probe(one, a = two) }}""", strictMode = true).message
        )
        assertEquals(
            "Undefined variable 'two'",
            renderError("""{{ "x" | probe(b = two, a = one) }}""", strictMode = true).message
        )
    }

    @Test
    fun `undefined variable in a named argument is null outside strict mode`() {
        assertEquals("x|[]|{currency=null}", render("""{{ "x" | probe(currency = curency) }}"""))
    }

    // --- built-in filters ------------------------------------------------------------------------

    @Test
    fun `built-in filters still work without named arguments`() {
        assertEquals(
            "HEL",
            renderInline("""{{ "hello" | truncate(3) | uppercase }}""", filters = mapOf("truncate" to TruncateFilter(), "uppercase" to UpperCaseFilter()))
        )
    }

    // --- errors from custom filters --------------------------------------------------------------

    @Test
    fun `exception from a custom filter with named arguments is reported as a filter failure`() {
        val money = rawFilter { _, _, namedArgs, _ ->
            throw IllegalArgumentException("unknown display '${namedArgs["display"]}'")
        }

        val exception = renderError(
            """{{ price | money(currency = "EUR", display = "fancy") }}""",
            model = mapOf("price" to 10),
            filters = mapOf("money" to money),
        )

        assertEquals("Filter 'money' failed: unknown display 'fancy'", exception.message)
        assertEquals(1 to 12, exception.sourceLocation.line to exception.sourceLocation.column)
    }

    @Test
    fun `unregistered filter with named arguments is reported as not registered`() {
        val exception = renderError("""{{ price | money(currency = "EUR") }}""", mapOf("price" to 10))

        assertEquals("Filter 'money' is not registered", exception.message)
    }
}
