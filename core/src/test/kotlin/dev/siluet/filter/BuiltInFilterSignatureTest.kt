package dev.siluet.filter

import dev.siluet.Siluet
import dev.siluet.SiluetConfig
import dev.siluet.support.declaredError
import org.junit.jupiter.api.Test
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZonedDateTime
import kotlin.reflect.typeOf
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Built-in filters are declared like custom ones: their signatures are listed by the engine, owned by "Siluet",
 * and their calls are checked when a view is loaded.
 */
class BuiltInFilterSignatureTest {

    private val filters = Siluet { }.filters

    private fun loadError(layout: String) =
        declaredError(layout, mapOf("text" to "abc", "price" to 10)) { }.substringBefore(" at memory:")

    @Test
    fun `engine lists every built-in filter owned by Siluet`() {
        val names = setOf("rawHTML", "default", "lowercase", "uppercase", "capitalize", "truncate", "t", "date", "number", "percent", "json", "urlComponent", "url")

        assertEquals(names, filters.keys)
        assertTrue(filters.values.all { it.owner == "Siluet" })
    }

    @Test
    fun `configuration lists only registered filters`() {
        assertEquals(emptySet(), SiluetConfig().filters.keys)
    }

    @Test
    fun `engine lists built-in and custom filters together`() {
        val siluet = Siluet { filter<String>("shout") { apply { value, _ -> value.uppercase() } } }

        assertTrue(siluet.filters.keys.containsAll(setOf("shout", "truncate")))
        assertNull(siluet.filters.getValue("shout").owner)
    }

    @Test
    fun `text filters accept strings`() {
        listOf("lowercase", "uppercase", "capitalize", "truncate", "t").forEach {
            assertEquals(listOf(typeOf<String>()), filters.getValue(it).accepts, it)
        }
    }

    @Test
    fun `default accepts null and requires a fallback`() {
        val default = filters.getValue("default")

        assertEquals(listOf(typeOf<Any?>()), default.accepts)
        assertEquals(listOf("fallback"), default.positional.map { it.name })
        assertTrue(default.positional.single().required)
        assertEquals(typeOf<Any?>(), default.positional.single().type)
    }

    @Test
    fun `rawHTML accepts any value but null`() {
        assertEquals(listOf(typeOf<Any>()), filters.getValue("rawHTML").accepts)
    }

    @Test
    fun `truncate takes a required length`() {
        val length = filters.getValue("truncate").positional.single()

        assertEquals("length", length.name)
        assertEquals(typeOf<Int>(), length.type)
        assertTrue(length.required)
    }

    @Test
    fun `t takes any named arguments`() {
        val t = filters.getValue("t")

        assertEquals(emptyList(), t.positional)
        assertEquals(emptyList(), t.named)
        assertEquals("params", t.namedRest?.name)
    }

    @Test
    fun `date accepts java time values, numbers and strings in this order`() {
        val date = filters.getValue("date")

        assertEquals(
            listOf(
                typeOf<ZonedDateTime>(), typeOf<OffsetDateTime>(), typeOf<Instant>(), typeOf<LocalDateTime>(),
                typeOf<LocalDate>(), typeOf<Number>(), typeOf<String>(),
            ),
            date.accepts
        )
        assertEquals("pattern", date.positional.single().name)
        assertEquals("\"yyyy-MM-dd HH:mm\"", date.positional.single().defaultText)
    }

    @Test
    fun `number declares its named parameters`() {
        val number = filters.getValue("number")

        assertEquals(listOf(typeOf<Number>()), number.accepts)
        assertEquals(listOf("compact", "minFractionDigits", "maxFractionDigits", "roundingMode"), number.named.map { it.name })
        assertEquals(listOf("short", "long"), number.named[0].allowedValues)
        assertEquals("null", number.named[0].defaultText)
        assertEquals(typeOf<Int?>(), number.named[1].type)
        assertEquals(typeOf<RoundingMode>(), number.named[3].type)
        assertEquals("\"halfUp\"", number.named[3].defaultText)
        assertEquals(
            listOf("up", "down", "ceiling", "floor", "halfUp", "halfDown", "halfEven", "unnecessary"),
            number.named[3].allowedValues
        )
    }

    @Test
    fun `percent declares the same options without compact`() {
        assertEquals(
            listOf("minFractionDigits", "maxFractionDigits", "roundingMode"),
            filters.getValue("percent").named.map { it.name }
        )
    }

    // --- checked when the view is loaded ---------------------------------------------------------

    @Test
    fun `missing length of truncate fails when the view is loaded`() {
        assertEquals("Filter 'truncate': missing argument 'length'", loadError("@if(false) {<b>{{ text | truncate }}</b>}"))
    }

    @Test
    fun `misspelled option of number suggests the declared name`() {
        assertEquals(
            "Filter 'number': unknown argument 'maxFractionDigit', did you mean 'maxFractionDigits'?",
            loadError("{{ price | number(maxFractionDigit = 2) }}")
        )
    }

    @Test
    fun `default without a fallback fails when the view is loaded`() {
        assertEquals("Filter 'default': missing argument 'fallback'", loadError("{{ text | default }}"))
    }

    @Test
    fun `uppercase takes no arguments`() {
        assertEquals(
            "Filter 'uppercase': too many arguments: expected at most 0, got 1",
            loadError("{{ text | uppercase(1) }}")
        )
    }
}
