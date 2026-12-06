package dev.siluet.filter.declaration

import dev.siluet.SiluetConfig
import dev.siluet.support.declaredError
import dev.siluet.support.renderDeclared
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

/**
 * Names and numbers of arguments are checked when a view is loaded, against the declared signature: unknown filters,
 * unknown named arguments (with a hint for a close name), missing required arguments and too many positional
 * arguments fail even in parts of the view that are never rendered.
 */
class FilterLoadValidationTest {

    private val filters: SiluetConfig.() -> Unit = {
        filter<Number>("format") {
            val decimals = named("decimals", default = 0)
            val grouping = named("grouping", default = true)
            apply { value, _ -> "$value/${args[decimals]}/${args[grouping]}" }
        }
        filter<String>("cut") {
            val length = positional<Int>("length")
            val suffix = positional("suffix", default = "…")
            apply { value, _ -> value.take(args[length]) + args[suffix] }
        }
        filter<String>("tag") {
            val name = named<String>("name")
            apply { value, _ -> "<${args[name]}>$value" }
        }
        filter<Any>("plain") {
            apply { value, _ -> value }
        }
    }

    private fun error(layout: String, components: Map<String, String> = emptyMap()) =
        declaredError(layout, mapOf("price" to 10, "text" to "abc", "items" to emptyList<Int>()), components, filters)

    // --- unknown names ---------------------------------------------------------------------------

    @Test
    fun `unknown named argument suggests a close declared name`() {
        assertEquals(
            "Filter 'format': unknown argument 'decimls', did you mean 'decimals'? at memory:layouts/main.html:1:15",
            error("<p>{{ price | format(decimls = 2) }}</p>")
        )
    }

    @Test
    fun `unknown named argument without a close name`() {
        assertEquals(
            "Filter 'format': unknown argument 'currency' at memory:layouts/main.html:1:12",
            error("{{ price | format(currency = 'PLN') }}")
        )
    }

    @Test
    fun `positional parameter cannot be passed by name`() {
        assertEquals(
            "Filter 'cut': unknown argument 'length' at memory:layouts/main.html:1:11",
            error("{{ text | cut(length = 2) }}")
        )
    }

    @Test
    fun `unknown filter fails when the view is loaded`() {
        assertEquals(
            "Filter 'frobnicate' is not registered at memory:layouts/main.html:1:26",
            error("@if(false) {<b>{{ text | frobnicate }}</b>}")
        )
    }

    // --- counts ----------------------------------------------------------------------------------

    @Test
    fun `missing required positional argument`() {
        assertEquals("Filter 'cut': missing argument 'length' at memory:layouts/main.html:1:11", error("{{ text | cut }}"))
    }

    @Test
    fun `missing required named argument`() {
        assertEquals("Filter 'tag': missing argument 'name' at memory:layouts/main.html:1:11", error("{{ text | tag }}"))
    }

    @Test
    fun `too many positional arguments`() {
        assertEquals(
            "Filter 'cut': too many arguments: expected at most 2, got 3 at memory:layouts/main.html:1:11",
            error("{{ text | cut(1, '-', 3) }}")
        )
    }

    @Test
    fun `positional argument for a filter without positional parameters`() {
        assertEquals(
            "Filter 'format': too many arguments: expected at most 0, got 1 at memory:layouts/main.html:1:12",
            error("{{ price | format(2) }}")
        )
    }

    @Test
    fun `valid calls render`() {
        val html = renderDeclared(
            "{{ price | format(grouping = false, decimals = 2) }} {{ text | cut(1) }} {{ text | cut(2, '.') }} {{ text | tag(name = 'b') }}",
            mapOf("price" to 10, "text" to "abc"),
            configure = filters,
        )

        assertEquals("10/2/false a… ab. &lt;b&gt;abc", html)
    }

    // --- where calls are checked -----------------------------------------------------------------

    @Test
    fun `call in a branch that is not rendered fails`() {
        assertEquals(
            "Filter 'cut': missing argument 'length' at memory:layouts/main.html:1:26",
            error("@if(false) {<p>{{ text | cut }}</p>}")
        )
    }

    @Test
    fun `call in the else branch fails`() {
        assertEquals(
            "Filter 'tag': missing argument 'name' at memory:layouts/main.html:1:35",
            error("@if(true) {a} @else {<b>{{ text | tag }}</b>}")
        )
    }

    @Test
    fun `call in the body of a loop over an empty list fails`() {
        assertEquals(
            "Filter 'format': unknown argument 'decimls', did you mean 'decimals'? at memory:layouts/main.html:1:35",
            error("@for(item in items) {<b>{{ item | format(decimls = 1) }}</b>}")
        )
    }

    @Test
    fun `call in an attribute value fails`() {
        assertEquals(
            "Filter 'tag': missing argument 'name' at memory:layouts/main.html:1:23",
            error("""<div title="{{ text | tag }}">x</div>""")
        )
    }

    @Test
    fun `every filter of a chain is checked`() {
        assertEquals(
            "Filter 'cut': missing argument 'length' at memory:layouts/main.html:1:19",
            error("{{ text | plain | cut }}")
        )
    }

    @Test
    fun `call in a component fails with the location in the component`() {
        assertEquals(
            "Filter 'cut': missing argument 'length' at memory:components/card.html:1:16",
            error(
                """@component("card", title = text)""",
                components = mapOf("card" to "<h2>{{ title | cut }}</h2>"),
            )
        )
    }

    @Test
    fun `built-in filters are known when the view is loaded`() {
        val html = renderDeclared("{{ text | uppercase | cut(2) }}", mapOf("text" to "abc"), configure = filters)

        assertEquals("AB…", html)
    }
}
