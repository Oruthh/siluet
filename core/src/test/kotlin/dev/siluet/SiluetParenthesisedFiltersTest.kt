package dev.siluet

import dev.siluet.html.asSafeHTML
import dev.siluet.support.InMemorySiluetAssetLoader
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.util.Locale
import kotlin.test.assertEquals

/**
 * A filtered expression in parentheses, `(value | filter | filter(args))`, is an expression of its own: it can be used
 * as a filter argument (positional and named, including parameters of `t`), as a directive argument, as a condition,
 * as a loop source and as an operand. Its filters run with the render context of the view, and its result is a plain
 * value: a `SafeHTML` result stays `SafeHTML`, any other result is escaped once when it is printed.
 */
class SiluetParenthesisedFiltersTest {

    private val locales = mapOf(
        "locales/en.json" to """
            {
              "total": "Total: {total}",
              "placed": "Placed on {date}",
              "terms": "Accept {link}"
            }
        """.trimIndent(),
        "locales/pl.json" to """{ "total": "Razem: {total}" }""",
    )

    private fun render(
        layout: String,
        model: Map<String, Any?> = emptyMap(),
        components: Map<String, String> = emptyMap(),
        locale: Locale = Locale.ENGLISH,
    ): String = Siluet {
        defaultLocale = Locale.ENGLISH
        filter<Iterable<*>>("count") { apply { value, _ -> value.count() } }
        filter<Iterable<*>>("reversed") { apply { value, _ -> value.reversed() } }
        filter<String>("bold") { apply { value, _ -> "<b>$value</b>".asSafeHTML() } }
        filter<String>("wrap") {
            val left = positional<String>("left")
            val right = named("right", default = "")
            apply { value, _ -> args[left] + value + args[right] }
        }
        directive("box") {
            val value = positional<Any?>("value")
            val label = named<Any?>("label", default = null)
            apply { _, _, out -> out.append("[${args[value]}|${args[label]}]") }
        }
    }.theme {
        assetLoader = InMemorySiluetAssetLoader(
            locales + mapOf(
                "templates/home.json" to """{ "layout": "main" }""",
                "layouts/main.html" to layout,
            ) + components.mapKeys { "components/${it.key}.html" }
        )
    }.render("home", model) {
        this.locale = locale
    }

    // --- t parameters ----------------------------------------------------------------------------

    @Test
    fun `formatted number as a named parameter of t`() {
        assertEquals(
            "<p>Total: 1,234.57</p>",
            render("""<p>{{ "total" | t(total = (price | number(maxFractionDigits = 2))) }}</p>""", mapOf("price" to 1234.5678))
        )
    }

    @Test
    fun `formatted date as a named parameter of t`() {
        assertEquals(
            "<p>Placed on 21.12.2026</p>",
            render("""<p>{{ "placed" | t(date = (placed | date("dd.MM.yyyy"))) }}</p>""", mapOf("placed" to LocalDate.of(2026, 12, 21)))
        )
    }

    @Test
    fun `filters inside parentheses use the render locale`() {
        assertEquals(
            "<p>Razem: 2,5</p>",
            render(
                """<p>{{ "total" | t(total = (price | number(maxFractionDigits = 2))) }}</p>""",
                mapOf("price" to 2.5),
                locale = Locale.of("pl"),
            )
        )
    }

    @Test
    fun `SafeHTML result inside parentheses is inserted into t as it is`() {
        assertEquals(
            "<p>Accept <b>terms</b></p>",
            render("""<p>{{ "terms" | t(link = (label | bold)) }}</p>""", mapOf("label" to "terms"))
        )
    }

    @Test
    fun `other results inside parentheses are escaped once`() {
        assertEquals(
            "<p>Total: &lt;B&gt;</p>",
            render("""<p>{{ "total" | t(total = (name | uppercase)) }}</p>""", mapOf("name" to "<b>"))
        )
    }

    // --- arguments of other filters --------------------------------------------------------------

    @Test
    fun `positional argument of a filter`() {
        assertEquals(
            "<h1>SHOP</h1>",
            render("<h1>{{ title | default((fallback | uppercase)) }}</h1>", mapOf("title" to "", "fallback" to "shop"))
        )
    }

    @Test
    fun `positional and named arguments of a filter`() {
        assertEquals(
            "*ann!",
            render("""{{ name | wrap((mark | lowercase), right = (end | default("!"))) }}""", mapOf("name" to "ann", "mark" to "*", "end" to null))
        )
    }

    @Test
    fun `several filters inside one pair of parentheses`() {
        assertEquals(
            "Anna",
            render("{{ empty | default((name | lowercase | capitalize)) }}", mapOf("empty" to "", "name" to "ANNA"))
        )
    }

    @Test
    fun `filters with arguments inside parentheses`() {
        assertEquals(
            "Hello",
            render("""{{ empty | default((text | truncate(5))) }}""", mapOf("empty" to null, "text" to "Hello world"))
        )
    }

    // --- nesting and chaining --------------------------------------------------------------------

    @Test
    fun `nested parentheses`() {
        assertEquals("Anna", render("{{ ((name | lowercase) | capitalize) }}", mapOf("name" to "ANNA")))
    }

    @Test
    fun `top-level filters after a parenthesised expression`() {
        assertEquals("Anna", render("{{ (name | lowercase) | capitalize }}", mapOf("name" to "ANNA")))
    }

    @Test
    fun `top-level filters without parentheses are unchanged`() {
        assertEquals("Anna", render("{{ name | lowercase | capitalize }}", mapOf("name" to "ANNA")))
    }

    @Test
    fun `grouping without filters is unchanged`() {
        assertEquals("true", render("{{ (a > b) && (b > 0) }}", mapOf("a" to 2, "b" to 1)))
    }

    // --- operands --------------------------------------------------------------------------------

    @Test
    fun `parenthesised filter as an operand of a comparison`() {
        val layout = "@if((items | count) > 0) {some} @else {none}"

        assertEquals("some", render(layout, mapOf("items" to listOf(1, 2))).trim())
        assertEquals("none", render(layout, mapOf("items" to emptyList<Int>())).trim())
    }

    @Test
    fun `parenthesised filter as an operand of equality`() {
        assertEquals("match", render("""@if((name | lowercase) == "anna") {match}""", mapOf("name" to "ANNA")).trim())
    }

    @Test
    fun `parenthesised filter on both sides of an operator`() {
        assertEquals(
            "same",
            render("@if((a | lowercase) == (b | lowercase)) {same}", mapOf("a" to "X", "b" to "x")).trim()
        )
    }

    // --- directives ------------------------------------------------------------------------------

    @Test
    fun `parenthesised filter as a condition of @if`() {
        assertEquals("shown", render("@if((items | count)) {shown}", mapOf("items" to listOf(1))).trim())
    }

    @Test
    fun `parenthesised filter as the source of @for`() {
        assertEquals(
            "<i>3</i><i>2</i><i>1</i>",
            render("@for(item in (items | reversed)) {<i>{{ item }}</i>}", mapOf("items" to listOf(1, 2, 3)))
        )
    }

    @Test
    fun `parenthesised filter as the collection of @paginate`() {
        assertEquals(
            "<i>3</i><i>2</i>",
            render("@paginate((items | reversed) as page by 2, page = 1) {@for(item in page.items) {<i>{{ item }}</i>}}", mapOf("items" to listOf(1, 2, 3)))
        )
    }

    @Test
    fun `parenthesised filter as an argument of @component`() {
        assertEquals(
            "<span>5.00</span>",
            render(
                """@component("price", value = (price | number(minFractionDigits = 2)))""",
                mapOf("price" to 5),
                components = mapOf("price" to "<span>{{ value }}</span>"),
            )
        )
    }

    @Test
    fun `parenthesised filters inside a component`() {
        assertEquals(
            "<span>ANN</span>",
            render(
                """@component("name", value = name)""",
                mapOf("name" to "ann"),
                components = mapOf("name" to "<span>{{ empty | default((value | uppercase)) }}</span>"),
            )
        )
    }

    @Test
    fun `parenthesised filters as positional and named arguments of a custom directive`() {
        assertEquals("[ANN|ann]", render("@box((name | uppercase), label = (name | lowercase))", mapOf("name" to "Ann")))
    }

    // --- printing --------------------------------------------------------------------------------

    @Test
    fun `printing a SafeHTML result of parentheses in HTML content keeps it as it is`() {
        assertEquals("<p><b>x</b></p>", render("<p>{{ (html | rawHTML) }}</p>", mapOf("html" to "<b>x</b>")))
    }

    @Test
    fun `printing a plain result of parentheses escapes it once`() {
        assertEquals("<p>&lt;B&gt;</p>", render("<p>{{ (html | uppercase) }}</p>", mapOf("html" to "<b>")))
    }
}
