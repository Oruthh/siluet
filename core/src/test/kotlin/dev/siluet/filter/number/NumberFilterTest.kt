package dev.siluet.filter.number

import dev.siluet.Siluet
import dev.siluet.exception.SiluetViewException
import dev.siluet.support.InMemorySiluetAssetLoader
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.math.BigInteger
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * The `number` and `percent` filters format numbers for the render locale with `NumberFormat`.
 *
 * Expected values come from the CLDR data shipped with JDK 21 (the project toolchain). Polish groups digits
 * with a no-break space (U+00A0), Swiss German with a right single quotation mark (U+2019), and Egyptian Arabic
 * uses Eastern Arabic digits. Rounding is half-up unless `roundingMode` says otherwise. `minFractionDigits` and
 * `maxFractionDigits` must be between 0 and 20.
 */
class NumberFilterTest {

    private companion object {
        const val NBSP = ' '
        val POLISH: Locale = Locale.forLanguageTag("pl")
    }

    private fun render(
        expression: String,
        value: Any?,
        locale: Locale? = Locale.ENGLISH,
        extra: Map<String, Any?> = emptyMap(),
    ): String {
        val theme = Siluet { defaultLocale = POLISH }.theme {
            assetLoader = InMemorySiluetAssetLoader(
                mapOf(
                    "templates/home.json" to """{ "layout": "main" }""",
                    "layouts/main.html" to "{{ $expression }}",
                )
            )
        }
        val model = mapOf("value" to value) + extra
        return theme.render("home", model) { if (locale != null) this.locale = locale }
    }

    private fun number(value: Any?, locale: Locale? = Locale.ENGLISH, options: String = ""): String =
        render("value | number$options", value, locale)

    private fun percent(value: Any?, locale: Locale? = Locale.ENGLISH, options: String = ""): String =
        render("value | percent$options", value, locale)

    private fun failure(expression: String, value: Any?, extra: Map<String, Any?> = emptyMap()): String =
        assertFailsWith<SiluetViewException> { render(expression, value, extra = extra) }.message!!

    // --- number: locales ------------------------------------------------------------------------

    @Test
    fun `number follows the render locale`() {
        assertEquals("1,234.5", number(1234.5, Locale.ENGLISH))
        assertEquals("1${NBSP}234,5", number(1234.5, POLISH))
        assertEquals("1’234.5", number(1234.5, Locale.forLanguageTag("de-CH")))
        assertEquals("١٬٢٣٤٫٥", number(1234.5, Locale.forLanguageTag("ar-EG")))
    }

    @Test
    fun `number uses the default locale of the theme when the render sets none`() {
        assertEquals("1${NBSP}234,5", number(1234.5, locale = null))
    }

    @Test
    fun `negative number is formatted`() {
        assertEquals("-1${NBSP}234,5", number(-1234.5, POLISH))
    }

    // --- number: input types --------------------------------------------------------------------

    @Test
    fun `whole numbers of every type are formatted without losing digits`() {
        assertEquals("1,234", number(1234))
        assertEquals("9,007,199,254,740,993", number(9_007_199_254_740_993L))
        assertEquals("123,456,789,012,345,678,901,234,567,890", number(BigInteger("123456789012345678901234567890")))
    }

    @Test
    fun `BigDecimal is formatted without going through Double`() {
        assertEquals("12,345,678,901,234,567,890.125", number(BigDecimal("12345678901234567890.125")))
    }

    @Test
    fun `BigDecimal keeps all digits that maxFractionDigits allows`() {
        assertEquals("1.2345678901", number(BigDecimal("1.23456789012345"), options = "(maxFractionDigits = 10)"))
    }

    @Test
    fun `BigDecimal rounds its exact value`() {
        assertEquals("1.01", number(BigDecimal("1.005"), options = "(maxFractionDigits = 2)"))
    }

    // --- number: fraction digits and rounding ---------------------------------------------------

    @Test
    fun `number shows up to three fraction digits by default`() {
        assertEquals("1,234.568", number(1234.5678))
    }

    @Test
    fun `fixed fraction digits pad and round`() {
        assertEquals("1,234.50", number(1234.5, options = "(minFractionDigits = 2, maxFractionDigits = 2)"))
        assertEquals("3.00", number(3, options = "(minFractionDigits = 2, maxFractionDigits = 2)"))
    }

    @Test
    fun `minFractionDigits alone raises the maximum`() {
        assertEquals("1.5000", number(1.5, options = "(minFractionDigits = 4)"))
    }

    @Test
    fun `maxFractionDigits alone rounds`() {
        assertEquals("1,234.6", number(1234.56, options = "(maxFractionDigits = 1)"))
    }

    @Test
    fun `number rounds half up by default`() {
        assertEquals("3", number(2.5, options = "(maxFractionDigits = 0)"))
        assertEquals("4", number(3.5, options = "(maxFractionDigits = 0)"))
    }

    @Test
    fun `roundingMode changes the rounding`() {
        assertEquals("2", number(2.5, options = """(maxFractionDigits = 0, roundingMode = "halfEven")"""))
        assertEquals("2", number(2.9, options = """(maxFractionDigits = 0, roundingMode = "floor")"""))
        assertEquals("3", number(2.1, options = """(maxFractionDigits = 0, roundingMode = "ceiling")"""))
        assertEquals("2", number(2.9, options = """(maxFractionDigits = 0, roundingMode = "down")"""))
        assertEquals("3", number(2.1, options = """(maxFractionDigits = 0, roundingMode = "up")"""))
        assertEquals("2", number(2.5, options = """(maxFractionDigits = 0, roundingMode = "halfDown")"""))
        assertEquals("3", number(2.5, options = """(maxFractionDigits = 0, roundingMode = "halfUp")"""))
    }

    // --- number: compact ------------------------------------------------------------------------

    @Test
    fun `short compact form for en and pl`() {
        assertEquals("1.2K", number(1234, options = """(compact = "short")"""))
        assertEquals("1.2M", number(1_200_000, options = """(compact = "short")"""))
        assertEquals("1,2${NBSP}tys.", number(1234, POLISH, """(compact = "short")"""))
        assertEquals("1,2${NBSP}mln", number(1_200_000, POLISH, """(compact = "short")"""))
    }

    @Test
    fun `long compact form for en and pl`() {
        assertEquals("1.2 thousand", number(1234, options = """(compact = "long")"""))
        assertEquals("1,2 tysiąca", number(1234, POLISH, """(compact = "long")"""))
    }

    @Test
    fun `compact form drops a zero fraction and leaves small numbers as they are`() {
        assertEquals("1K", number(1000, options = """(compact = "short")"""))
        assertEquals("999", number(999, options = """(compact = "short")"""))
    }

    @Test
    fun `compact form respects maxFractionDigits`() {
        assertEquals("1K", number(1234, options = """(compact = "short", maxFractionDigits = 0)"""))
    }

    @Test
    fun `compact form of a BigDecimal shows one fraction digit`() {
        assertEquals("1.2K", number(BigDecimal("1234.5"), options = """(compact = "short")"""))
    }

    // --- percent --------------------------------------------------------------------------------

    @Test
    fun `percent follows the render locale`() {
        assertEquals("25%", percent(0.25, Locale.ENGLISH))
        assertEquals("25%", percent(0.25, POLISH))
        assertEquals("123,450%", percent(1234.5, Locale.ENGLISH))
    }

    @Test
    fun `percent accepts whole numbers and BigDecimal`() {
        assertEquals("100%", percent(1))
        assertEquals("50%", percent(BigDecimal("0.5")))
    }

    @Test
    fun `percent fraction digits`() {
        assertEquals("12.3%", percent(0.1234, Locale.ENGLISH, "(minFractionDigits = 1, maxFractionDigits = 1)"))
        assertEquals("12,3%", percent(0.1234, POLISH, "(minFractionDigits = 1, maxFractionDigits = 1)"))
    }

    @Test
    fun `percent rounds half up by default`() {
        assertEquals("13%", percent(0.125))
        assertEquals("12%", percent(0.125, options = """(roundingMode = "halfEven")"""))
    }

    // --- null -----------------------------------------------------------------------------------

    @Test
    fun `null prints nothing`() {
        assertEquals("", number(null))
        assertEquals("", percent(null))
    }

    // --- errors ---------------------------------------------------------------------------------

    @Test
    fun `non-number input fails`() {
        assertEquals(
            "Filter 'number' failed: expected a Number value, got String at memory:layouts/main.html:1:12",
            failure("value | number", "1234"),
        )
        assertEquals(
            "Filter 'number' failed: expected a Number value, got Boolean at memory:layouts/main.html:1:12",
            failure("value | number", true),
        )
        assertEquals(
            "Filter 'percent' failed: expected a Number value, got String at memory:layouts/main.html:1:12",
            failure("value | percent", "0.25"),
        )
    }

    @Test
    fun `fraction digit counts from 0 to 20 are accepted for BigDecimal and Double`() {
        assertEquals("2", number(BigDecimal("1.5"), options = "(minFractionDigits = 0, maxFractionDigits = 0)"))
        assertEquals("2", number(1.5, options = "(minFractionDigits = 0, maxFractionDigits = 0)"))
        assertEquals("1.50000000000000000000", number(BigDecimal("1.5"), options = "(minFractionDigits = 20)"))
        assertEquals("1.50000000000000000000", number(1.5, options = "(minFractionDigits = 20)"))
        assertEquals(
            "0.12345678901234567891",
            number(BigDecimal("0.12345678901234567891234"), options = "(maxFractionDigits = 20)"),
        )
        assertEquals("12.50000000000000000000%", percent(BigDecimal("0.125"), options = "(minFractionDigits = 20)"))
        assertEquals("12.50000000000000000000%", percent(0.125, options = "(minFractionDigits = 20)"))
        assertEquals("13%", percent(BigDecimal("0.125"), options = "(maxFractionDigits = 0)"))
    }

    @Test
    fun `fraction digit count outside 0 to 20 fails`() {
        listOf("number" to BigDecimal("1.5"), "number" to 1.5, "percent" to BigDecimal("0.5"), "percent" to 0.5).forEach { (filter, value) ->
            listOf("minFractionDigits", "maxFractionDigits").forEach { argument ->
                listOf(21, -1).forEach { digits ->
                    assertEquals(
                        "Filter '$filter' failed: $argument must be between 0 and 20, got '$digits' " +
                            "at memory:layouts/main.html:1:12",
                        failure("value | $filter($argument = digits)", value, mapOf("digits" to digits)),
                        "Unexpected message for $filter($argument = $digits) of ${value::class.simpleName}",
                    )
                }
            }
        }
    }

    @Test
    fun `huge fraction digit count fails before formatting`() {
        val started = System.nanoTime()

        assertEquals(
            "Filter 'number' failed: minFractionDigits must be between 0 and 20, got '300000000' " +
                "at memory:layouts/main.html:1:12",
            failure("value | number(minFractionDigits = 300000000)", BigDecimal("1.5")),
        )
        assertEquals(
            "Filter 'percent' failed: minFractionDigits must be between 0 and 20, got '2147483647' " +
                "at memory:layouts/main.html:1:12",
            failure("value | percent(minFractionDigits = 2147483647)", BigDecimal("0.5")),
        )
        assertTrue((System.nanoTime() - started) / 1_000_000 < 1_000, "Formatting was not stopped early")
    }

    @Test
    fun `fraction digit count that is not a whole number fails`() {
        assertEquals(
            "Filter 'number' failed: maxFractionDigits must be a whole number, got '2.5' " +
                "at memory:layouts/main.html:1:12",
            failure("value | number(maxFractionDigits = 2.5)", 1.5),
        )
        assertEquals(
            "Filter 'number' failed: maxFractionDigits must be an Int, got String " +
                "at memory:layouts/main.html:1:12",
            failure("""value | number(maxFractionDigits = "2")""", 1.5),
        )
    }

    @Test
    fun `minimum above maximum fails`() {
        assertEquals(
            "Filter 'number' failed: minFractionDigits (3) must not be greater than maxFractionDigits (2) " +
                "at memory:layouts/main.html:1:12",
            failure("value | number(minFractionDigits = 3, maxFractionDigits = 2)", 1.5),
        )
    }

    @Test
    fun `unknown compact value fails`() {
        assertEquals(
            "Filter 'number' failed: compact must be \"short\" or \"long\", got 'tiny' " +
                "at memory:layouts/main.html:1:12",
            failure("""value | number(compact = "tiny")""", 1234),
        )
    }

    @Test
    fun `unknown rounding mode fails`() {
        assertEquals(
            "Filter 'number' failed: roundingMode must be \"up\", \"down\", \"ceiling\", \"floor\", \"halfUp\", " +
                "\"halfDown\", \"halfEven\" or \"unnecessary\", got 'nearest' at memory:layouts/main.html:1:12",
            failure("""value | number(roundingMode = "nearest")""", 1.5),
        )
    }
}
