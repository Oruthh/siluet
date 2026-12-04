package dev.siluet.money

import dev.siluet.money.support.renderMoney
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.util.Currency
import java.util.Locale
import kotlin.test.assertEquals

/**
 * `{{ value | money }}` formats a [Money] value with the currency conventions of the render locale: symbol and
 * its position, grouping, decimal separator and the number of decimals of the currency, rounded half up.
 * `display = "code"` shows the ISO code instead of the symbol, and `hideZeroDecimals = true` drops the decimals of
 * amounts that are whole after rounding.
 *
 * Expected values come from the JDK's CLDR data; `\u00a0` is the no-break space the JDK uses in these locales.
 */
class MoneyFilterTest {

    private val pl = Locale.forLanguageTag("pl-PL")
    private val us = Locale.forLanguageTag("en-US")
    private val de = Locale.forLanguageTag("de-DE")
    private val ja = Locale.forLanguageTag("ja-JP")

    private fun money(amount: String, currency: String) = Money(BigDecimal(amount), Currency.getInstance(currency))

    private fun format(value: Any?, locale: Locale = pl, args: String = ""): String =
        renderMoney("{{ value | money${if (args.isEmpty()) "" else "($args)"} }}", value, locale)

    // --- default formatting ----------------------------------------------------------------------

    @Test
    fun `formats an amount with the currency symbol of the render locale`() {
        assertEquals("123,00\u00a0zł", format(money("123", "PLN")))
    }

    @Test
    fun `groups thousands and rounds half up to the decimals of the currency`() {
        assertEquals("1\u00a0299,01\u00a0zł", format(money("1299.005", "PLN")))
    }

    @Test
    fun `formats a negative amount`() {
        assertEquals("-1\u00a0299,50\u00a0zł", format(money("-1299.5", "PLN")))
    }

    @Test
    fun `pads an amount with fewer decimals than the currency`() {
        assertEquals("5,50\u00a0zł", format(money("5.5", "PLN")))
    }

    @Test
    fun `render locale decides the format, not the currency`() {
        val value = money("1299.005", "PLN")

        assertEquals("1\u00a0299,01\u00a0zł", format(value, pl))
        assertEquals("PLN1,299.01", format(value, us))
    }

    @Test
    fun `formats euro in German`() {
        assertEquals("1.299,01\u00a0€", format(money("1299.005", "EUR"), de))
    }

    @Test
    fun `formats dollars in American English`() {
        assertEquals("$1,299.01", format(money("1299.005", "USD"), us))
        assertEquals("-$1,299.50", format(money("-1299.5", "USD"), us))
    }

    @Test
    fun `formats a currency without decimals`() {
        assertEquals("￥1,299", format(money("1299", "JPY"), ja))
        assertEquals("￥1,300", format(money("1299.5", "JPY"), ja))
        assertEquals("-￥1,300", format(money("-1299.5", "JPY"), ja))
    }

    @Test
    fun `keeps the scale of the amount for a currency without default decimals`() {
        assertEquals("XAU1.234", format(money("1.234", "XAU"), us))
    }

    @Test
    fun `prints nothing for null`() {
        assertEquals("", format(null))
    }

    // --- display ---------------------------------------------------------------------------------

    @Test
    fun `display symbol is the default`() {
        assertEquals(format(money("123", "PLN")), format(money("123", "PLN"), args = """display = "symbol""""))
    }

    @Test
    fun `display code shows the ISO code instead of the symbol`() {
        assertEquals("123,00\u00a0PLN", format(money("123", "PLN"), args = """display = "code""""))
        assertEquals("1.299,01\u00a0EUR", format(money("1299.005", "EUR"), de, """display = "code""""))
        assertEquals("USD1,299.01", format(money("1299.005", "USD"), us, """display = "code""""))
    }

    // --- hideZeroDecimals ------------------------------------------------------------------------

    @Test
    fun `hideZeroDecimals drops the decimals of a whole amount`() {
        assertEquals("123\u00a0zł", format(money("123", "PLN"), args = "hideZeroDecimals = true"))
        assertEquals("123\u00a0zł", format(money("123.0000", "PLN"), args = "hideZeroDecimals = true"))
    }

    @Test
    fun `hideZeroDecimals keeps the decimals of an amount with a fraction`() {
        assertEquals("123,50\u00a0zł", format(money("123.5", "PLN"), args = "hideZeroDecimals = true"))
        assertEquals("123,05\u00a0zł", format(money("123.05", "PLN"), args = "hideZeroDecimals = true"))
    }

    @Test
    fun `hideZeroDecimals looks at the amount after rounding`() {
        assertEquals("123\u00a0zł", format(money("123.004", "PLN"), args = "hideZeroDecimals = true"))
        assertEquals("124\u00a0zł", format(money("123.995", "PLN"), args = "hideZeroDecimals = true"))
        assertEquals("123,01\u00a0zł", format(money("123.005", "PLN"), args = "hideZeroDecimals = true"))
    }

    @Test
    fun `hideZeroDecimals works with grouping, negative amounts and other locales`() {
        assertEquals("1\u00a0299\u00a0zł", format(money("1299", "PLN"), args = "hideZeroDecimals = true"))
        assertEquals("-$1,299", format(money("-1299", "USD"), us, "hideZeroDecimals = true"))
        assertEquals("1.299\u00a0€", format(money("1299", "EUR"), de, "hideZeroDecimals = true"))
    }

    @Test
    fun `hideZeroDecimals false keeps the decimals`() {
        assertEquals("123,00\u00a0zł", format(money("123", "PLN"), args = "hideZeroDecimals = false"))
    }

    @Test
    fun `hideZeroDecimals does not change a currency without decimals`() {
        assertEquals("￥1,299", format(money("1299", "JPY"), ja, "hideZeroDecimals = true"))
    }

    @Test
    fun `display and hideZeroDecimals combine`() {
        assertEquals("123\u00a0PLN", format(money("123", "PLN"), args = """display = "code", hideZeroDecimals = true"""))
    }
}
