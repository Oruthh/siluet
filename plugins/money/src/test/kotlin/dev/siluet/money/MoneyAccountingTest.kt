package dev.siluet.money

import dev.siluet.money.support.moneyError
import dev.siluet.money.support.renderMoney
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.util.Currency
import java.util.Locale
import kotlin.test.assertEquals

/**
 * `accounting = true` shows negative amounts in the accounting format of the render locale (in most locales, in
 * parentheses), using the CLDR `cf-account` locale extension; locales without an accounting format keep the minus
 * sign.
 *
 * Expected values come from the JDK's CLDR data; `\u00a0` is the no-break space the JDK uses in these locales.
 */
class MoneyAccountingTest {

    private val pl = Locale.forLanguageTag("pl-PL")
    private val us = Locale.forLanguageTag("en-US")
    private val de = Locale.forLanguageTag("de-DE")
    private val ja = Locale.forLanguageTag("ja-JP")

    private fun money(amount: String, currency: String) = Money(BigDecimal(amount), Currency.getInstance(currency))

    private fun format(value: Any?, locale: Locale = pl, args: String): String =
        renderMoney("{{ value | money($args) }}", value, locale)

    // --- accounting ------------------------------------------------------------------------------

    @Test
    fun `accounting shows a negative amount in parentheses`() {
        assertEquals("($1,299.50)", format(money("-1299.5", "USD"), us, "accounting = true"))
        assertEquals("(1\u00a0299,50\u00a0zł)", format(money("-1299.5", "PLN"), pl, "accounting = true"))
    }

    @Test
    fun `accounting does not change positive amounts and zero`() {
        assertEquals("$1,299.50", format(money("1299.5", "USD"), us, "accounting = true"))
        assertEquals("$0.00", format(money("0", "USD"), us, "accounting = true"))
        assertEquals("1\u00a0299,50\u00a0zł", format(money("1299.5", "PLN"), pl, "accounting = true"))
    }

    @Test
    fun `accounting keeps the minus sign in a locale without an accounting format`() {
        assertEquals("-1.299,50\u00a0€", format(money("-1299.5", "EUR"), de, "accounting = true"))
    }

    @Test
    fun `accounting works for a currency without decimals`() {
        assertEquals("(￥1,300)", format(money("-1299.5", "JPY"), ja, "accounting = true"))
    }

    @Test
    fun `accounting false keeps the minus sign`() {
        assertEquals("-$1,299.50", format(money("-1299.5", "USD"), us, "accounting = false"))
    }

    @Test
    fun `accounting combines with display code`() {
        assertEquals("(USD1,299.50)", format(money("-1299.5", "USD"), us, """accounting = true, display = "code""""))
        assertEquals(
            "(1\u00a0299,50\u00a0PLN)",
            format(money("-1299.5", "PLN"), pl, """accounting = true, display = "code""""),
        )
    }

    @Test
    fun `accounting combines with hideZeroDecimals`() {
        assertEquals("($1,299)", format(money("-1299", "USD"), us, "accounting = true, hideZeroDecimals = true"))
    }

    @Test
    fun `accounting that is not a boolean fails`() {
        assertEquals(
            "Filter 'money' failed: accounting must be true or false, got 'yes'",
            moneyError("""{{ value | money(accounting = "yes") }}""", money("-1", "PLN")),
        )
    }

    @Test
    fun `invalid accounting fails even for null`() {
        assertEquals(
            "Filter 'money' failed: accounting must be true or false, got '1'",
            moneyError("{{ value | money(accounting = 1) }}", null),
        )
    }

    @Test
    fun `null prints nothing with accounting`() {
        assertEquals("", format(null, pl, "accounting = true"))
    }
}
