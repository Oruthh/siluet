package dev.siluet.money

import dev.siluet.Siluet
import dev.siluet.money.support.moneyError
import dev.siluet.money.support.renderMoney
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.util.Currency
import java.util.Locale
import kotlin.reflect.typeOf
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/**
 * `{{ value | currencySymbol }}` prints the symbol of a currency in the render locale: of a [Currency] value, or of
 * the currency of a [Money] value (also one reached through a value adapter). The amount is ignored.
 */
class CurrencySymbolFilterTest {

    private val pl = Locale.forLanguageTag("pl-PL")
    private val us = Locale.forLanguageTag("en-US")
    private val de = Locale.forLanguageTag("de-DE")

    private fun currency(code: String) = Currency.getInstance(code)

    private fun symbol(value: Any?, locale: Locale = pl): String =
        renderMoney("{{ value | currencySymbol }}", value, locale)

    // --- Currency --------------------------------------------------------------------------------

    @Test
    fun `prints the symbol of a currency in the render locale`() {
        assertEquals("zł", symbol(currency("PLN"), pl))
        assertEquals("$", symbol(currency("USD"), us))
        assertEquals("€", symbol(currency("EUR"), de))
    }

    @Test
    fun `render locale decides the symbol`() {
        assertEquals("zł", symbol(currency("PLN"), pl))
        assertEquals("PLN", symbol(currency("PLN"), us))
        assertEquals("USD", symbol(currency("USD"), pl))
        assertEquals("$", symbol(currency("USD"), us))
    }

    @Test
    fun `prints the code when the locale has no symbol for the currency`() {
        assertEquals("XAU", symbol(currency("XAU"), us))
    }

    // --- Money -----------------------------------------------------------------------------------

    @Test
    fun `prints the symbol of the currency of a Money value`() {
        assertEquals("zł", symbol(Money(BigDecimal("1299.00"), currency("PLN")), pl))
        assertEquals("€", symbol(Money(BigDecimal("-5"), currency("EUR")), pl))
    }

    @Test
    fun `prints the symbol of a value adapted to Money`() {
        val result = renderMoney("{{ value | currencySymbol }}", ApplicationPrice(100, "EUR"), us) {
            install(MoneyPlugin)
            adapter<ApplicationPrice, Money> { Money(BigDecimal.valueOf(it.cents, 2), Currency.getInstance(it.currencyCode)) }
        }

        assertEquals("€", result)
    }

    @Test
    fun `works next to the money filter`() {
        val result = renderMoney(
            """{{ value | currencySymbol }}|{{ value | money(display = "code") }}""",
            Money(BigDecimal("12"), currency("PLN")),
            pl,
        )

        assertEquals("zł|12,00\u00a0PLN", result)
    }

    // --- null and invalid values -----------------------------------------------------------------

    @Test
    fun `prints nothing for null`() {
        assertEquals("", symbol(null))
    }

    @Test
    fun `prints nothing for null in strict mode`() {
        assertEquals("[]", renderMoney("[{{ value | currencySymbol }}]", null, strict = true))
    }

    @Test
    fun `currency code string fails`() {
        assertEquals(
            "Filter 'currencySymbol' failed: expected a Currency or Money value, got String",
            moneyError("{{ value | currencySymbol }}", "PLN"),
        )
    }

    @Test
    fun `plain number fails`() {
        assertEquals(
            "Filter 'currencySymbol' failed: expected a Currency or Money value, got Int",
            moneyError("{{ value | currencySymbol }}", 12),
        )
    }

    @Test
    fun `application type without an adapter fails`() {
        assertEquals(
            "Filter 'currencySymbol' failed: expected a Currency or Money value, got ApplicationPrice",
            moneyError("{{ value | currencySymbol }}", ApplicationPrice(100, "PLN")),
        )
    }

    @Test
    fun `positional argument fails when the view is loaded`() {
        assertEquals(
            "Filter 'currencySymbol': too many arguments: expected at most 0, got 1",
            moneyError("""@if(false) {<b>{{ value | currencySymbol("code") }}</b>}""", currency("PLN")),
        )
    }

    @Test
    fun `signature accepts Currency and Money and declares no parameters`() {
        val signature = Siluet { install(MoneyPlugin) }.filters.getValue("currencySymbol")

        assertEquals(listOf(typeOf<Currency>(), typeOf<Money>()), signature.accepts)
        assertEquals(emptyList(), signature.positional)
        assertEquals(emptyList(), signature.named)
        assertEquals("MoneyPlugin", signature.owner)
    }

    // --- registration ----------------------------------------------------------------------------

    @Test
    fun `application filter named currencySymbol clashes with the plugin`() {
        val exception = assertFailsWith<IllegalArgumentException> {
            Siluet {
                defaultLocale = Locale.ENGLISH
                install(MoneyPlugin)
                filter<Any?>("currencySymbol") { apply { value, _ -> value } }
            }
        }

        assertEquals("Filter 'currencySymbol' is already registered by MoneyPlugin.", exception.message)
    }
}
