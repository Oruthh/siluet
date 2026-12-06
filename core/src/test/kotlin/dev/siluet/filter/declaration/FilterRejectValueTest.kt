package dev.siluet.filter.declaration

import dev.siluet.SiluetConfig
import dev.siluet.declaration.Args
import dev.siluet.declaration.type
import dev.siluet.exception.SiluetViewException
import dev.siluet.filter.SiluetFilter
import dev.siluet.render.RenderContext
import dev.siluet.support.renderDeclared
import org.junit.jupiter.api.Test
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

private class Day(val iso: String)

/** Reads an ISO date from a [LocalDate] or a [String]; rejects strings it can't parse. */
private class IsoDayFilter : SiluetFilter<Any>(type<LocalDate>(), type<String>()) {
    var calls = 0

    override fun apply(value: Any, args: Args, renderContext: RenderContext): Any? {
        calls++
        return when (value) {
            is LocalDate -> "day:${value.dayOfMonth}"
            is String -> runCatching { LocalDate.parse(value) }.getOrNull()?.let { "day:${it.dayOfMonth}" }
                ?: rejectValue("cannot read '$value' as a date")
            else -> error("unreachable")
        }
    }
}

/**
 * A filter that accepts a type but can't read a particular value calls `rejectValue`: the engine asks the adapters
 * for the accepted types the value is not an instance of and calls the filter once more with the first result.
 */
class FilterRejectValueTest {

    private fun failure(layout: String, model: Map<String, Any?>, configure: SiluetConfig.() -> Unit): String =
        assertFailsWith<SiluetViewException> { renderDeclared(layout, model, configure = configure) }
            .message!!.substringBefore(" at memory:")

    @Test
    fun `value the filter reads is not retried`() {
        val filter = IsoDayFilter()

        assertEquals("day:10", renderDeclared("{{ x | day }}", mapOf("x" to "2026-11-10")) { filter("day", filter) })
        assertEquals(1, filter.calls)
    }

    @Test
    fun `rejected value is retried with an adapted value`() {
        val filter = IsoDayFilter()
        val html = renderDeclared("{{ x | day }}", mapOf("x" to "10/11/2026")) {
            adapter<String, LocalDate> { LocalDate.of(2026, 11, 10) }
            filter("day", filter)
        }

        assertEquals("day:10", html)
        assertEquals(2, filter.calls)
    }

    @Test
    fun `retry skips accepted types the value already is`() {
        var stringAdapterCalls = 0
        val html = renderDeclared("{{ x | day }}", mapOf("x" to "10/11/2026")) {
            adapter<String, String> { stringAdapterCalls++; "2026-11-10" }
            adapter<String, LocalDate> { LocalDate.of(2026, 11, 12) }
            filter("day", IsoDayFilter())
        }

        assertEquals("day:12", html)
        assertEquals(0, stringAdapterCalls)
    }

    @Test
    fun `adapters are asked in the order of the accepted types`() {
        val filter = object : SiluetFilter<Any>(type<String>(), type<LocalDate>(), type<Day>()) {
            override fun apply(value: Any, args: Args, renderContext: RenderContext): Any? = when (value) {
                is String -> rejectValue("cannot read '$value'")
                is LocalDate -> "date"
                is Day -> "day"
                else -> error("unreachable")
            }
        }
        val html = renderDeclared("{{ x | pick }}", mapOf("x" to "soon")) {
            adapter<String, Day> { Day(it) }
            adapter<String, LocalDate> { LocalDate.of(2026, 1, 1) }
            filter("pick", filter)
        }

        assertEquals("date", html)
    }

    @Test
    fun `rejected value without an adapter fails with the message of the filter`() {
        assertEquals(
            "Filter 'day' failed: cannot read '10/11/2026' as a date",
            failure("{{ x | day }}", mapOf("x" to "10/11/2026")) { filter("day", IsoDayFilter()) }
        )
    }

    @Test
    fun `adapter returning null leaves the rejection`() {
        assertEquals(
            "Filter 'day' failed: cannot read 'soon' as a date",
            failure("{{ x | day }}", mapOf("x" to "soon")) {
                adapter<String, LocalDate> { null }
                filter("day", IsoDayFilter())
            }
        )
    }

    @Test
    fun `filter is retried at most once`() {
        var calls = 0
        assertEquals(
            "Filter 'never' failed: second: x",
            failure("{{ x | never }}", mapOf("x" to Day("d"))) {
                adapter<Day, String> { "x" }
                filter("never", object : SiluetFilter<Any>(type<Day>(), type<String>()) {
                    override fun apply(value: Any, args: Args, renderContext: RenderContext): Any? {
                        calls++
                        rejectValue(if (calls == 1) "first" else "second: $value")
                    }
                })
            }
        )
        assertEquals(2, calls)
    }

    @Test
    fun `short form can reject a value`() {
        assertEquals(
            "Filter 'positive' failed: must be positive, got -5",
            failure("{{ x | positive }}", mapOf("x" to -5)) {
                filter<Int>("positive") {
                    apply { value, _ -> if (value > 0) value else rejectValue("must be positive, got $value") }
                }
            }
        )
    }

    @Test
    fun `other exceptions are not retried`() {
        var adapterCalls = 0
        assertEquals(
            "Filter 'broken' failed: boom",
            failure("{{ x | broken }}", mapOf("x" to "a")) {
                adapter<String, Day> { adapterCalls++; Day(it) }
                filter("broken", object : SiluetFilter<Any>(type<String>(), type<Day>()) {
                    override fun apply(value: Any, args: Args, renderContext: RenderContext): Any? =
                        throw IllegalStateException("boom")
                })
            }
        )
        assertEquals(0, adapterCalls)
    }
}
