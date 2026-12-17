package dev.siluet

import dev.siluet.exception.SiluetException
import dev.siluet.html.asSafeHTML
import dev.siluet.support.InMemorySiluetAssetLoader
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.math.BigInteger
import java.time.LocalDate
import java.util.Locale
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

private class JsonOpaque

private enum class JsonSize { SMALL }

/**
 * The built-in `json` filter prints a value as a JavaScript/JSON literal: strings in double quotes, numbers, booleans,
 * `null`, lists and maps. Inside strings every character that could end a `<script>`, an attribute, a string or a
 * template literal is written as `\uXXXX`, so the result is safe in HTML content, quoted attributes and scripts.
 */
class SiluetJsonFilterTest {

    private fun render(layout: String, model: Map<String, Any?> = emptyMap()): String =
        Siluet { defaultLocale = Locale.ENGLISH }.theme {
            assetLoader = InMemorySiluetAssetLoader(
                mapOf("templates/home.json" to """{ "layout": "main" }""", "layouts/main.html" to layout)
            )
        }.render("home", model)

    private fun json(value: Any?): String = render("{{ v | json }}", mapOf("v" to value))

    private fun jsonError(value: Any?): SiluetException =
        assertFailsWith<SiluetException> { json(value) }

    private fun SiluetException.assertMessageContains(vararg parts: String) {
        parts.forEach { assertTrue(message.orEmpty().contains(it), "Unexpected message: $message") }
    }

    // --- strings ---------------------------------------------------------------------------------

    @Test
    fun `string is quoted and characters that can end a script, an attribute or a string are escaped`() {
        val value = "a\"b'c\\d<e>f&g" + Char(0x2028) + Char(0x2029) + "`" + "\$" + "\n\t" + Char(1)

        assertEquals(
            "\"a\\u0022b\\u0027c\\u005Cd\\u003Ce\\u003Ef\\u0026g\\u2028\\u2029\\u0060\\u0024\\u000A\\u0009\\u0001\"",
            json(value),
        )
    }

    @Test
    fun `other characters are printed as they are`() {
        assertEquals("\"Zażółć 123 /:;=+-_.,!?()[]{}#%@~^|\"", json("Zażółć 123 /:;=+-_.,!?()[]{}#%@~^|"))
    }

    @Test
    fun `surrogate pairs are kept and lone surrogates are escaped`() {
        assertEquals("\"😀\"", json("😀"))
        assertEquals("\"a\\uD800b\"", json("a" + Char(0xD800) + "b"))
    }

    @Test
    fun `SafeHTML is encoded as text`() {
        assertEquals("\"\\u003Cb\\u003Ex\\u003C/b\\u003E\"", json("<b>x</b>".asSafeHTML()))
    }

    @Test
    fun `printable values are printed as strings`() {
        assertEquals("\"SMALL\"", json(JsonSize.SMALL))
        assertEquals("\"2026-12-15\"", json(LocalDate.of(2026, 12, 15)))
        assertEquals("\"x\"", json('x'))
        assertEquals("\"00000000-0000-0000-0000-000000000001\"", json(UUID(0, 1)))
    }

    // --- numbers, booleans, null -----------------------------------------------------------------

    @Test
    fun `numbers are printed as number literals`() {
        assertEquals("5", json(5))
        assertEquals("-3", json(-3L))
        assertEquals("1.5", json(1.5))
        assertEquals("2.5", json(2.5f))
        assertEquals("10.50", json(BigDecimal("10.50")))
        assertEquals("12345678901234567890", json(BigInteger("12345678901234567890")))
    }

    @Test
    fun `NaN and infinity fail the render`() {
        jsonError(Double.NaN).assertMessageContains("NaN")
        jsonError(Float.NaN).assertMessageContains("NaN")
        jsonError(Double.POSITIVE_INFINITY).assertMessageContains("Infinity")
        jsonError(Double.NEGATIVE_INFINITY).assertMessageContains("Infinity")
    }

    @Test
    fun `booleans and null are printed as literals`() {
        assertEquals("true", json(true))
        assertEquals("false", json(false))
        assertEquals("null", json(null))
    }

    // --- lists and maps --------------------------------------------------------------------------

    @Test
    fun `lists and maps are printed as arrays and objects`() {
        val value = mapOf(
            "a" to listOf(1, "x", null, mapOf("b" to true)),
            "c" to emptyList<Any>(),
            "d" to emptyMap<String, Any>(),
        )

        assertEquals("""{"a":[1,"x",null,{"b":true}],"c":[],"d":{}}""", json(value))
    }

    @Test
    fun `sets and arrays are printed as arrays`() {
        assertEquals("[1,2]", json(linkedSetOf(1, 2)))
        assertEquals("""["a",1]""", json(arrayOf<Any>("a", 1)))
    }

    @Test
    fun `map keys are printed as escaped strings`() {
        assertEquals("{\"1\":\"a\",\"true\":\"b\",\"\\u003C\":\"c\"}", json(mapOf(1 to "a", true to "b", "<" to "c")))
    }

    @Test
    fun `null map key fails the render`() {
        jsonError(mapOf(null to 1))
    }

    @Test
    fun `objects that are not printable are rejected, also inside lists and maps`() {
        jsonError(JsonOpaque()).assertMessageContains("cannot be printed")
        jsonError(listOf(JsonOpaque())).assertMessageContains("cannot be printed")
        jsonError(mapOf("a" to JsonOpaque())).assertMessageContains("cannot be printed")
    }

    // --- the result is SafeHTML ------------------------------------------------------------------

    @Test
    fun `result is not escaped again in content`() {
        assertEquals("""<p>{"a":"x"}</p>""", render("<p>{{ v | json }}</p>", mapOf("v" to mapOf("a" to "x"))))
    }

    @Test
    fun `result in a quoted attribute escapes only the quote of the attribute`() {
        val model = mapOf("v" to mapOf("a" to "x"))

        assertEquals(
            """<div data-x="{&quot;a&quot;:&quot;x&quot;}"></div>""",
            render("""<div data-x="{{ v | json }}"></div>""", model),
        )
        assertEquals("""<div data-x='{"a":"x"}'></div>""", render("""<div data-x='{{ v | json }}'></div>""", model))
    }
}
