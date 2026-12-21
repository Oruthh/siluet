package dev.siluet

import dev.siluet.exception.SiluetViewException
import dev.siluet.support.InMemorySiluetAssetLoader
import org.junit.jupiter.api.Test
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * Errors of filters in parenthesised expressions.
 *
 * A `|` inside an argument, a condition or an operand without parentheses fails when the view is parsed, with a hint to
 * add them. Names and numbers of arguments of filters inside parentheses are checked when the view is loaded, also in
 * parts of the view that are never rendered. Filters inside parentheses fail at render with the usual
 * `Filter '<name>' failed:` message at the filter. `rawHTML` can't follow `t` with parameters through parentheses either.
 */
class SiluetParenthesisedFiltersErrorsTest {

    private val hint = "Parse error: A filter inside an expression needs parentheses, e.g. '(price | money)'."

    private fun theme(layout: String, components: Map<String, String>, strict: Boolean) = Siluet {
        defaultLocale = Locale.ENGLISH
        strictMode = strict
        filter<Iterable<*>>("count") { apply { value, _ -> value.count() } }
        directive("box") {
            val value = positional<Any?>("value")
            apply { _, _, out -> out.append("[${args[value]}]") }
        }
    }.theme {
        assetLoader = InMemorySiluetAssetLoader(
            mapOf(
                "locales/en.json" to """{ "greeting": "Hello {name}!" }""",
                "templates/home.json" to """{ "layout": "main" }""",
                "layouts/main.html" to layout,
            ) + components.mapKeys { "components/${it.key}.html" }
        )
    }

    private fun error(
        layout: String,
        model: Map<String, Any?> = emptyMap(),
        components: Map<String, String> = emptyMap(),
        strict: Boolean = false,
    ): String = assertFailsWith<SiluetViewException>("No error for:\n$layout") {
        theme(layout, components, strict).render("home", model)
    }.message!!

    /** Location of the first occurrence of [fragment] in a one-line [layout], in the format of error messages. */
    private fun at(layout: String, fragment: String): String {
        val index = layout.indexOf(fragment)
        require(index >= 0) { "'$fragment' is not in the layout" }
        return "at memory:layouts/main.html:1:${index + 1}"
    }

    // --- a pipe without parentheses --------------------------------------------------------------

    @Test
    fun `pipe in a positional filter argument without parentheses`() {
        val layout = "{{ title | default(fallback | uppercase) }}"
        assertEquals("$hint ${at(layout, "| uppercase")}", error(layout))
    }

    @Test
    fun `pipe in a named filter argument without parentheses`() {
        val layout = """{{ "greeting" | t(name = user | uppercase) }}"""
        assertEquals("$hint ${at(layout, "| uppercase")}", error(layout))
    }

    @Test
    fun `pipe in a condition of @if without parentheses`() {
        val layout = "@if(items | count > 0) {yes}"
        assertEquals("$hint ${at(layout, "| count")}", error(layout))
    }

    @Test
    fun `pipe in the source of @for without parentheses`() {
        val layout = "@for(item in items | count) {x}"
        assertEquals("$hint ${at(layout, "| count")}", error(layout))
    }

    @Test
    fun `pipe in the collection of @paginate without parentheses`() {
        val layout = "@paginate(items | count as page by 2) {x}"
        assertEquals("$hint ${at(layout, "| count")}", error(layout))
    }

    @Test
    fun `pipe in an argument of @component without parentheses`() {
        val layout = """@component("card", title = name | uppercase)"""
        assertEquals("$hint ${at(layout, "| uppercase")}", error(layout, components = mapOf("card" to "{{ title }}")))
    }

    @Test
    fun `pipe in an argument of a custom directive without parentheses`() {
        val layout = "@box(name | uppercase)"
        assertEquals("$hint ${at(layout, "| uppercase")}", error(layout))
    }

    @Test
    fun `pipe after an operator without its own parentheses`() {
        val layout = "@if((items | count) > 0 && name | uppercase) {yes}"
        assertEquals("$hint ${at(layout, "| uppercase")}", error(layout))
    }

    @Test
    fun `pipe in a view that is never rendered still fails`() {
        val layout = "@if(false) {@box(name | uppercase)}"
        assertEquals("$hint ${at(layout, "| uppercase")}", error(layout))
    }

    // --- nesting limit ----------------------------------------------------------------------------

    @Test
    fun `parenthesised filters count towards the expression depth limit`() {
        val inner = "a" + ".b".repeat(40)
        val layout = "{{ ($inner | lowercase)" + ".c".repeat(40) + " }}"
        val message = error(layout)
        assertTrue(message.startsWith("Parse error: Expression is nested too deeply (more than 64 levels)."), "Unexpected message: $message")
    }

    @Test
    fun `filter arguments inside parentheses count towards the expression depth limit`() {
        val argument = "a" + ".b".repeat(40)
        val layout = "{{ (x | default($argument))" + ".c".repeat(40) + " }}"
        val message = error(layout)
        assertTrue(message.startsWith("Parse error: Expression is nested too deeply (more than 64 levels)."), "Unexpected message: $message")
    }

    @Test
    fun `parenthesised filters within the depth limit parse`() {
        val layout = "{{ (a" + ".b".repeat(30) + " | lowercase)" + ".c".repeat(30) + " }}"
        assertEquals("", theme(layout, emptyMap(), strict = false).render("home", emptyMap<String, Any?>()))
    }

    // --- checks when the view is loaded ----------------------------------------------------------

    @Test
    fun `unknown filter inside parentheses fails when the view is loaded`() {
        val layout = "@if(false) {<b>{{ (text | frobnicate) }}</b>}"
        assertEquals("Filter 'frobnicate' is not registered ${at(layout, "frobnicate")}", error(layout))
    }

    @Test
    fun `unknown filter inside parentheses in a filter argument fails when the view is loaded`() {
        val layout = "@if(false) {<b>{{ text | default((text | frobnicate)) }}</b>}"
        assertEquals("Filter 'frobnicate' is not registered ${at(layout, "frobnicate")}", error(layout))
    }

    @Test
    fun `unknown filter in a condition that is never evaluated fails when the view is loaded`() {
        val layout = "@if(false && (text | frobnicate)) {yes}"
        assertEquals("Filter 'frobnicate' is not registered ${at(layout, "frobnicate")}", error(layout))
    }

    @Test
    fun `unknown filter in the source of @for fails when the view is loaded`() {
        val layout = "@if(false) {@for(item in (items | frobnicate)) {x}}"
        assertEquals("Filter 'frobnicate' is not registered ${at(layout, "frobnicate")}", error(layout))
    }

    @Test
    fun `unknown filter in an argument of a custom directive fails when the view is loaded`() {
        val layout = "@if(false) {@box((name | frobnicate))}"
        assertEquals("Filter 'frobnicate' is not registered ${at(layout, "frobnicate")}", error(layout))
    }

    @Test
    fun `unknown filter in an argument of @component fails when the view is loaded`() {
        val layout = """@if(false) {@component("card", title = (name | frobnicate))}"""
        assertEquals(
            "Filter 'frobnicate' is not registered ${at(layout, "frobnicate")}",
            error(layout, components = mapOf("card" to "{{ title }}"))
        )
    }

    @Test
    fun `unknown filter in nested parentheses fails when the view is loaded`() {
        val layout = "@if(false) {@box(((name | lowercase) | frobnicate))}"
        assertEquals("Filter 'frobnicate' is not registered ${at(layout, "frobnicate")}", error(layout))
    }

    @Test
    fun `missing argument of a filter inside parentheses fails when the view is loaded`() {
        val layout = "@if(false) {@box((text | truncate))}"
        assertEquals("Filter 'truncate': missing argument 'length' ${at(layout, "truncate")}", error(layout))
    }

    @Test
    fun `unknown named argument of a filter inside parentheses suggests a close name`() {
        val layout = """@if(false) {@box((price | number(maxFractionDigit = 2)))}"""
        assertEquals(
            "Filter 'number': unknown argument 'maxFractionDigit', did you mean 'maxFractionDigits'? ${at(layout, "number")}",
            error(layout)
        )
    }

    // --- errors at render ------------------------------------------------------------------------

    @Test
    fun `failing filter inside parentheses names the filter and its location`() {
        val layout = "<p>{{ empty | default((count | uppercase)) }}</p>"
        assertEquals(
            "Filter 'uppercase' failed: expected a String value, got Int ${at(layout, "uppercase")}",
            error(layout, mapOf("empty" to null, "count" to 3))
        )
    }

    @Test
    fun `failing filter inside parentheses in a directive argument names the filter and its location`() {
        val layout = "@box((count | uppercase))"
        assertEquals(
            "Filter 'uppercase' failed: expected a String value, got Int ${at(layout, "uppercase")}",
            error(layout, mapOf("count" to 3))
        )
    }

    @Test
    fun `undefined variable inside parentheses fails in strict mode`() {
        val layout = "<p>{{ (missing | uppercase) }}</p>"
        assertEquals("Undefined variable 'missing' ${at(layout, "missing")}", error(layout, strict = true))
    }

    // --- rawHTML after t with parameters ---------------------------------------------------------

    @Test
    fun `rawHTML inside parentheses after t with parameters fails when the view is loaded`() {
        val message = error("""@if(false) {<p>{{ ("greeting" | t(name = name) | rawHTML) }}</p>}""")
        assertRawHtmlAfterT(message)
    }

    @Test
    fun `rawHTML after parentheses ending with t with parameters fails when the view is loaded`() {
        val message = error("""@if(false) {<p>{{ ("greeting" | t(name = name)) | rawHTML }}</p>}""")
        assertRawHtmlAfterT(message)
    }

    @Test
    fun `rawHTML after other filters following t with parameters through parentheses fails when the view is loaded`() {
        val message = error("""@if(false) {<p>{{ (("greeting" | t(name = name)) | uppercase) | rawHTML }}</p>}""")
        assertRawHtmlAfterT(message)
    }

    @Test
    fun `rawHTML after t with parameters in a directive argument fails when the view is loaded`() {
        val message = error("""@if(false) {@box(("greeting" | t(name = name) | rawHTML))}""")
        assertRawHtmlAfterT(message)
    }

    @Test
    fun `rawHTML after t with parameters in a filter argument fails when the view is loaded`() {
        val message = error("""@if(false) {<p>{{ empty | default(("greeting" | t(name = name) | rawHTML)) }}</p>}""")
        assertRawHtmlAfterT(message)
    }

    private fun assertRawHtmlAfterT(message: String) {
        assertTrue(
            message.startsWith("rawHTML can't follow 't' with parameters"),
            "Unexpected message: $message"
        )
    }

    // --- printing contexts -----------------------------------------------------------------------

    @Test
    fun `srcdoc needs rawHTML at the top level, not inside parentheses`() {
        val message = error("""<iframe srcdoc="{{ (html | rawHTML) }}"></iframe>""", mapOf("html" to "<b>x</b>"))
        assertTrue(message.startsWith("Values can't be printed in 'srcdoc'."), "Unexpected message: $message")
    }
}
