package dev.siluet.filter.declaration

import dev.siluet.SiluetConfig
import dev.siluet.exception.SiluetViewException
import dev.siluet.filter.SiluetFilter
import dev.siluet.render.RenderContext
import dev.siluet.declaration.Args
import dev.siluet.declaration.type
import dev.siluet.support.renderDeclared
import org.junit.jupiter.api.Test
import java.util.Currency
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

private class Price(val cents: Long, val currencyCode: String)

private class Label(val text: String)

/** Prints a currency code; accepts a [Currency] or a [Price], in this order. */
private class CodeFilter : SiluetFilter<Any>(type<Currency>(), type<Price>()) {
    override fun apply(value: Any, args: Args, context: RenderContext): Any? = when (value) {
        is Currency -> "currency:${value.currencyCode}"
        is Price -> "price:${value.currencyCode}"
        else -> error("unreachable")
    }
}

/**
 * The value on the left of the pipe is checked against the accepted types before the filter runs: a value that is
 * an instance of an accepted type is passed as is, otherwise value adapters are asked for the accepted types in
 * declaration order; `null` is passed only to filters that accept a nullable type.
 */
class FilterAcceptedValuesTest {

    private fun failure(layout: String, model: Map<String, Any?>, configure: SiluetConfig.() -> Unit): String =
        assertFailsWith<SiluetViewException> { renderDeclared(layout, model, configure = configure) }
            .message!!.substringBefore(" at memory:")

    // --- direct match ----------------------------------------------------------------------------

    @Test
    fun `value of the accepted type is passed as is`() {
        val html = renderDeclared("{{ x | len }}", mapOf("x" to "abcd")) {
            filter<String>("len") { apply { value, _ -> value.length } }
        }

        assertEquals("4", html)
    }

    @Test
    fun `value of a subtype is passed as is`() {
        val html = renderDeclared("{{ x | len }}", mapOf("x" to StringBuilder("abc"))) {
            filter<CharSequence>("len") { apply { value, _ -> "${value::class.simpleName}:${value.length}" } }
        }

        assertEquals("StringBuilder:3", html)
    }

    @Test
    fun `value of another type without an adapter fails`() {
        assertEquals(
            "Filter 'len' failed: expected a String value, got Int",
            failure("{{ x | len }}", mapOf("x" to 5)) {
                filter<String>("len") { apply { value, _ -> value.length } }
            }
        )
    }

    @Test
    fun `article of the error follows the type name`() {
        assertEquals(
            "Filter 'twice' failed: expected an Int value, got String",
            failure("{{ x | twice }}", mapOf("x" to "5")) {
                filter<Int>("twice") { apply { value, _ -> value * 2 } }
            }
        )
    }

    @Test
    fun `value is not widened like an argument`() {
        assertEquals(
            "Filter 'twice' failed: expected a Long value, got Int",
            failure("{{ x | twice }}", mapOf("x" to 5)) {
                filter<Long>("twice") { apply { value, _ -> value * 2 } }
            }
        )
    }

    // --- adapters --------------------------------------------------------------------------------

    @Test
    fun `value is adapted to the accepted type`() {
        val html = renderDeclared("{{ x | shout }}", mapOf("x" to Label("hi"))) {
            adapter<Label, String> { it.text }
            filter<String>("shout") { apply { value, _ -> value.uppercase() } }
        }

        assertEquals("HI", html)
    }

    @Test
    fun `adapter returning null leaves the value unmatched`() {
        assertEquals(
            "Filter 'shout' failed: expected a String value, got Label",
            failure("{{ x | shout }}", mapOf("x" to Label(""))) {
                adapter<Label, String> { it.text.ifEmpty { null } }
                filter<String>("shout") { apply { value, _ -> value.uppercase() } }
            }
        )
    }

    @Test
    fun `adapter is not asked for a value that is already of the accepted type`() {
        val html = renderDeclared("{{ x | shout }}", mapOf("x" to "hi")) {
            adapter<String, String> { "adapted" }
            filter<String>("shout") { apply { value, _ -> value.uppercase() } }
        }

        assertEquals("HI", html)
    }

    // --- several accepted types ------------------------------------------------------------------

    @Test
    fun `value matching any accepted type is passed as is`() {
        val configure: SiluetConfig.() -> Unit = { filter("code", CodeFilter()) }

        assertEquals("currency:PLN", renderDeclared("{{ x | code }}", mapOf("x" to Currency.getInstance("PLN")), configure = configure))
        assertEquals("price:EUR", renderDeclared("{{ x | code }}", mapOf("x" to Price(100, "EUR")), configure = configure))
    }

    @Test
    fun `adapters are asked in the order of the accepted types`() {
        val html = renderDeclared("{{ x | code }}", mapOf("x" to Label("USD"))) {
            adapter<Label, Price> { Price(0, "EUR") }
            adapter<Label, Currency> { Currency.getInstance(it.text) }
            filter("code", CodeFilter())
        }

        assertEquals("currency:USD", html)
    }

    @Test
    fun `adapter of a later accepted type is used when the earlier one gives nothing`() {
        val html = renderDeclared("{{ x | code }}", mapOf("x" to Label("USD"))) {
            adapter<Label, Price> { Price(0, "EUR") }
            filter("code", CodeFilter())
        }

        assertEquals("price:EUR", html)
    }

    @Test
    fun `direct match of a later accepted type wins over an adapter of an earlier one`() {
        val html = renderDeclared("{{ x | code }}", mapOf("x" to Price(100, "EUR"))) {
            adapter<Price, Currency> { Currency.getInstance("USD") }
            filter("code", CodeFilter())
        }

        assertEquals("price:EUR", html)
    }

    @Test
    fun `error lists the accepted types`() {
        assertEquals(
            "Filter 'code' failed: expected a Currency or Price value, got String",
            failure("{{ x | code }}", mapOf("x" to "PLN")) { filter("code", CodeFilter()) }
        )
    }

    @Test
    fun `error lists three accepted types`() {
        val filter = object : SiluetFilter<Any>(type<Int>(), type<Currency>(), type<Price>()) {
            override fun apply(value: Any, args: Args, context: RenderContext): Any? = value
        }

        assertEquals(
            "Filter 'any3' failed: expected an Int, Currency or Price value, got String",
            failure("{{ x | any3 }}", mapOf("x" to "PLN")) { filter("any3", filter) }
        )
    }

    // --- null ------------------------------------------------------------------------------------

    @Test
    fun `null prints nothing and does not call a filter that does not accept null`() {
        var calls = 0
        val html = renderDeclared("[{{ x | shout }}]", mapOf("x" to null)) {
            filter<String>("shout") {
                apply { value, _ -> calls++; value.uppercase() }
            }
        }

        assertEquals("[]", html)
        assertEquals(0, calls)
    }

    @Test
    fun `null is skipped in strict mode`() {
        val html = renderDeclared("[{{ x | shout }}]", mapOf("x" to null), strict = true) {
            filter<String>("shout") { apply { value, _ -> value.uppercase() } }
        }

        assertEquals("[]", html)
    }

    @Test
    fun `filter with a nullable accepted type receives null`() {
        val configure: SiluetConfig.() -> Unit = {
            filter<String?>("orEmpty") { apply { value, _ -> value ?: "empty" } }
        }

        assertEquals("empty", renderDeclared("{{ x | orEmpty }}", mapOf("x" to null), configure = configure))
        assertEquals("a", renderDeclared("{{ x | orEmpty }}", mapOf("x" to "a"), configure = configure))
    }

    @Test
    fun `filter accepting Any receives every value but not null`() {
        val configure: SiluetConfig.() -> Unit = {
            filter<Any>("kind") { apply { value, _ -> value::class.simpleName } }
        }

        assertEquals("Int", renderDeclared("{{ x | kind }}", mapOf("x" to 1), configure = configure))
        assertEquals("[]", renderDeclared("[{{ x | kind }}]", mapOf("x" to null), configure = configure))
    }

    @Test
    fun `filter accepting Any? receives null`() {
        val html = renderDeclared("{{ x | kind }}", mapOf("x" to null)) {
            filter<Any?>("kind") { apply { value, _ -> value?.let { it::class.simpleName } ?: "null" } }
        }

        assertEquals("null", html)
    }

    @Test
    fun `null result of a filter is skipped by the next filter in the chain`() {
        var calls = 0
        val html = renderDeclared("[{{ x | nothing | shout }}]", mapOf("x" to "a")) {
            filter<String>("nothing") { apply { _, _ -> null } }
            filter<String>("shout") { apply { value, _ -> calls++; value.uppercase() } }
        }

        assertEquals("[]", html)
        assertEquals(0, calls)
    }

    @Test
    fun `nullable accepted type among several passes null`() {
        val filter = object : SiluetFilter<Any?>(type<Currency>(), type<String?>()) {
            override fun apply(value: Any?, args: Args, context: RenderContext): Any? = "got:$value"
        }

        assertEquals("got:null", renderDeclared("{{ x | either }}", mapOf("x" to null)) { filter("either", filter) })
    }
}
