package dev.siluet

import dev.siluet.exception.SiluetViewException
import dev.siluet.support.InMemorySiluetAssetLoader
import org.junit.jupiter.api.Test
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/**
 * Filters with named arguments registered through `Siluet { filter(...) }` and rendered through a theme.
 */
class SiluetFilterNamedArgumentsReportingTest {

    private fun siluetTheme(layout: String, configure: SiluetConfig.() -> Unit = {}) = Siluet {
        defaultLocale = Locale.ENGLISH
        filter<Any?>("money") {
            val currency = named("currency", default = "USD")
            val display = named("display", default = "symbol")
            apply { value, _ -> "$value ${args[currency]} (${args[display]})" }
        }
        configure()
    }.theme {
        assetLoader = InMemorySiluetAssetLoader(
            mapOf(
                "templates/home.json" to """{ "layout": "main" }""",
                "layouts/main.html" to layout,
            )
        )
    }

    @Test
    fun `builder filter receives named arguments`() {
        val html = siluetTheme("""<p>{{ price | money(currency = order.currency, display = "code") }}</p>""")
            .render("home", mapOf("price" to 10, "order" to mapOf("currency" to "EUR")))

        assertEquals("<p>10 EUR (code)</p>", html)
    }

    @Test
    fun `builder filter without named arguments`() {
        assertEquals("<p>10 USD (symbol)</p>", siluetTheme("<p>{{ price | money }}</p>").render("home", mapOf("price" to 10)))
    }

    @Test
    fun `named arguments in an attribute value of a layout`() {
        val html = siluetTheme("""<data value="{{ price | money(currency = 'PLN') }}">x</data>""")
            .render("home", mapOf("price" to 5))

        assertEquals("""<data value="5 PLN (symbol)">x</data>""", html)
    }

    @Test
    fun `undefined variable in a named argument fails in strict mode`() {
        val theme = siluetTheme("""<p>{{ price | money(currency = curency) }}</p>""") { strictMode = true }

        val exception = assertFailsWith<SiluetViewException> { theme.render("home", mapOf("price" to 10)) }

        assertEquals("Undefined variable 'curency' at memory:layouts/main.html:1:32", exception.message)
    }

    @Test
    fun `duplicate named argument is reported at the second name in the view`() {
        val exception = assertFailsWith<SiluetViewException> {
            siluetTheme("""<p>{{ price | money(currency = "EUR", currency = "USD") }}</p>""").render("home", mapOf("price" to 10))
        }

        assertEquals(
            "Parse error: Duplicate named argument 'currency' in filter 'money'. at memory:layouts/main.html:1:39",
            exception.message
        )
    }
}
