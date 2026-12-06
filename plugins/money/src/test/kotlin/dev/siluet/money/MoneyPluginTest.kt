package dev.siluet.money

import dev.siluet.Siluet
import dev.siluet.exception.SiluetViewException
import dev.siluet.money.support.moneyError
import dev.siluet.money.support.renderMoney
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Currency
import java.util.Locale
import kotlin.reflect.typeOf
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ApplicationPrice(val cents: Long, val currencyCode: String)

/**
 * [MoneyPlugin] registers the `money` filter. Its configuration sets the rounding mode; values of application types
 * reach the filter through value adapters to [Money]; anything else, and invalid arguments, fail the render with a
 * message for the template author.
 */
class MoneyPluginTest {

    private fun money(amount: String, currency: String) = Money(BigDecimal(amount), Currency.getInstance(currency))

    // --- configuration ---------------------------------------------------------------------------

    @Test
    fun `rounds half up by default`() {
        assertEquals("2,01\u00a0zł", renderMoney("{{ value | money }}", money("2.005", "PLN")))
    }

    @Test
    fun `rounding mode can be configured`() {
        val halfEven = renderMoney("{{ value | money }}", money("2.005", "PLN")) {
            install(MoneyPlugin) { roundingMode = RoundingMode.HALF_EVEN }
        }
        val down = renderMoney("{{ value | money }}", money("2.999", "PLN")) {
            install(MoneyPlugin) { roundingMode = RoundingMode.DOWN }
        }

        assertEquals("2,00\u00a0zł", halfEven)
        assertEquals("2,99\u00a0zł", down)
    }

    @Test
    fun `configured rounding mode applies before hideZeroDecimals`() {
        val result = renderMoney("{{ value | money(hideZeroDecimals = true) }}", money("2.999", "PLN")) {
            install(MoneyPlugin) { roundingMode = RoundingMode.CEILING }
        }

        assertEquals("3\u00a0zł", result)
    }

    @Test
    fun `rounding mode UNNECESSARY fails when rounding is needed`() {
        val message = moneyError("{{ value | money }}", money("2.005", "PLN")) {
            install(MoneyPlugin) { roundingMode = RoundingMode.UNNECESSARY }
        }

        assertTrue(message.startsWith("Filter 'money' failed: "), "message was: $message")
    }

    // --- application types through value adapters -----------------------------------------------

    @Test
    fun `formats an application type with an adapter to Money`() {
        val result = renderMoney("{{ value | money }}", ApplicationPrice(129_900, "PLN")) {
            install(MoneyPlugin)
            adapter<ApplicationPrice, Money> {
                Money(BigDecimal.valueOf(it.cents, 2), Currency.getInstance(it.currencyCode))
            }
        }

        assertEquals("1\u00a0299,00\u00a0zł", result)
    }

    // --- invalid values --------------------------------------------------------------------------

    @Test
    fun `plain number fails`() {
        assertEquals(
            "Filter 'money' failed: expected a Money value, got Int",
            moneyError("{{ value | money }}", 123),
        )
    }

    @Test
    fun `string fails`() {
        assertEquals(
            "Filter 'money' failed: expected a Money value, got String",
            moneyError("{{ value | money }}", "123 PLN"),
        )
    }

    @Test
    fun `big decimal without a currency fails`() {
        assertEquals(
            "Filter 'money' failed: expected a Money value, got BigDecimal",
            moneyError("{{ value | money }}", BigDecimal("1.50")),
        )
    }

    @Test
    fun `application type without an adapter fails`() {
        assertEquals(
            "Filter 'money' failed: expected a Money value, got ApplicationPrice",
            moneyError("{{ value | money }}", ApplicationPrice(100, "PLN")),
        )
    }

    @Test
    fun `error points to the filter in the template`() {
        val exception = assertFailsWith<SiluetViewException> {
            renderMoney("<p>{{ value | money }}</p>", 123)
        }

        assertEquals("Filter 'money' failed: expected a Money value, got Int at memory:layouts/main.html:1:15", exception.message)
    }

    // --- invalid arguments -----------------------------------------------------------------------

    @Test
    fun `positional argument fails when the view is loaded`() {
        assertEquals(
            "Filter 'money': too many arguments: expected at most 0, got 1",
            moneyError("""@if(false) {<b>{{ value | money("code") }}</b>}""", money("1", "PLN")),
        )
    }

    @Test
    fun `misspelled argument suggests the declared name`() {
        assertEquals(
            "Filter 'money': unknown argument 'dispaly', did you mean 'display'?",
            moneyError("""{{ value | money(dispaly = "code") }}""", money("1", "PLN")),
        )
    }

    @Test
    fun `boolean argument does not accept a string`() {
        assertEquals(
            "Filter 'money' failed: accounting must be true or false, got 'true'",
            moneyError("""{{ value | money(accounting = "true") }}""", money("1", "PLN")),
        )
    }

    @Test
    fun `unknown display fails`() {
        assertEquals(
            """Filter 'money' failed: display must be "symbol" or "code", got 'name'""",
            moneyError("""{{ value | money(display = "name") }}""", money("1", "PLN")),
        )
    }

    @Test
    fun `display that is not a string fails`() {
        assertEquals(
            """Filter 'money' failed: display must be "symbol" or "code", got '1'""",
            moneyError("{{ value | money(display = 1) }}", money("1", "PLN")),
        )
    }

    @Test
    fun `display is case-sensitive`() {
        assertEquals(
            """Filter 'money' failed: display must be "symbol" or "code", got 'CODE'""",
            moneyError("""{{ value | money(display = "CODE") }}""", money("1", "PLN")),
        )
    }

    @Test
    fun `hideZeroDecimals that is not a boolean fails`() {
        assertEquals(
            "Filter 'money' failed: hideZeroDecimals must be true or false, got 'yes'",
            moneyError("""{{ value | money(hideZeroDecimals = "yes") }}""", money("1", "PLN")),
        )
    }

    @Test
    fun `invalid arguments fail even for null`() {
        assertEquals(
            """Filter 'money' failed: display must be "symbol" or "code", got 'name'""",
            moneyError("""{{ value | money(display = "name") }}""", null),
        )
    }

    // --- engine integration ----------------------------------------------------------------------

    @Test
    fun `null prints nothing in strict mode`() {
        assertEquals("[]", renderMoney("[{{ value | money }}]", null, strict = true))
    }

    @Test
    fun `output is escaped like any other print`() {
        assertEquals(
            "<b>123,00\u00a0zł</b>",
            renderMoney("<b>{{ value | money }}</b>", money("123", "PLN")),
        )
    }

    @Test
    fun `signature of the money filter`() {
        val signature = Siluet { install(MoneyPlugin) }.filters.getValue("money")

        assertEquals(listOf(typeOf<Money>()), signature.accepts)
        assertEquals(emptyList(), signature.positional)
        assertEquals(listOf("display", "hideZeroDecimals", "accounting"), signature.named.map { it.name })
        assertEquals(listOf("symbol", "code"), signature.named[0].allowedValues)
        assertEquals(listOf("\"symbol\"", "false", "false"), signature.named.map { it.defaultText })
        assertEquals(listOf(typeOf<Boolean>(), typeOf<Boolean>()), signature.named.drop(1).map { it.type })
        assertEquals("MoneyPlugin", signature.owner)
    }

    @Test
    fun `installing the plugin twice fails`() {
        assertFailsWith<IllegalArgumentException> {
            Siluet {
                defaultLocale = Locale.ENGLISH
                install(MoneyPlugin)
                install(MoneyPlugin)
            }
        }
    }

    @Test
    fun `application filter named money clashes with the plugin`() {
        val exception = assertFailsWith<IllegalArgumentException> {
            Siluet {
                defaultLocale = Locale.ENGLISH
                install(MoneyPlugin)
                filter<Any?>("money") { apply { value, _ -> value } }
            }
        }

        assertEquals("Filter 'money' is already registered by MoneyPlugin.", exception.message)
    }
}
