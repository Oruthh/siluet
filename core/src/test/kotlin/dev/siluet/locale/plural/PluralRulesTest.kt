package dev.siluet.locale.plural

import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.util.Locale
import kotlin.test.assertEquals

/**
 * CLDR plural rules: the category of a number for a locale. The number is given as it is printed, so its visible
 * fraction digits count (`1` and `1.0` are different numbers for CLDR). Rules are looked up by the full locale tag,
 * then by the language; a language without rules has only `other`.
 */
class PluralRulesTest {

    private fun assertCategories(tag: String, expected: Map<String, PluralCategory>) {
        val locale = Locale.forLanguageTag(tag)
        val actual = expected.keys.associateWith { PluralRules.category(locale, BigDecimal(it)) }

        assertEquals(expected, actual, "Plural categories for '$tag'")
    }

    // --- categories of a number --------------------------------------------------------------

    @Test
    fun `english has one only for 1 without fraction digits`() {
        assertCategories(
            "en",
            mapOf(
                "1" to PluralCategory.ONE,
                "0" to PluralCategory.OTHER,
                "2" to PluralCategory.OTHER,
                "1.0" to PluralCategory.OTHER,
                "1.5" to PluralCategory.OTHER,
            )
        )
    }

    @Test
    fun `polish has one, few, many and other for fractions`() {
        assertCategories(
            "pl",
            mapOf(
                "1" to PluralCategory.ONE,
                "2" to PluralCategory.FEW,
                "4" to PluralCategory.FEW,
                "22" to PluralCategory.FEW,
                "102" to PluralCategory.FEW,
                "0" to PluralCategory.MANY,
                "5" to PluralCategory.MANY,
                "11" to PluralCategory.MANY,
                "12" to PluralCategory.MANY,
                "14" to PluralCategory.MANY,
                "21" to PluralCategory.MANY,
                "112" to PluralCategory.MANY,
                "0.5" to PluralCategory.OTHER,
                "1.5" to PluralCategory.OTHER,
                "2.0" to PluralCategory.OTHER,
            )
        )
    }

    @Test
    fun `russian one depends on the last digit`() {
        assertCategories(
            "ru",
            mapOf(
                "1" to PluralCategory.ONE,
                "21" to PluralCategory.ONE,
                "101" to PluralCategory.ONE,
                "11" to PluralCategory.MANY,
                "2" to PluralCategory.FEW,
                "24" to PluralCategory.FEW,
                "5" to PluralCategory.MANY,
                "1.5" to PluralCategory.OTHER,
            )
        )
    }

    @Test
    fun `czech uses many for fractions`() {
        assertCategories(
            "cs",
            mapOf(
                "1" to PluralCategory.ONE,
                "3" to PluralCategory.FEW,
                "1.5" to PluralCategory.MANY,
                "5" to PluralCategory.OTHER,
            )
        )
    }

    @Test
    fun `arabic uses all six categories`() {
        assertCategories(
            "ar",
            mapOf(
                "0" to PluralCategory.ZERO,
                "1" to PluralCategory.ONE,
                "2" to PluralCategory.TWO,
                "3" to PluralCategory.FEW,
                "10" to PluralCategory.FEW,
                "103" to PluralCategory.FEW,
                "11" to PluralCategory.MANY,
                "99" to PluralCategory.MANY,
                "111" to PluralCategory.MANY,
                "100" to PluralCategory.OTHER,
                "102" to PluralCategory.OTHER,
                "1.5" to PluralCategory.OTHER,
                "3.0" to PluralCategory.FEW,
            )
        )
    }

    @Test
    fun `french uses one for 0 and fractions below 2 and many for millions`() {
        assertCategories(
            "fr",
            mapOf(
                "0" to PluralCategory.ONE,
                "1" to PluralCategory.ONE,
                "1.5" to PluralCategory.ONE,
                "2" to PluralCategory.OTHER,
                "1000000" to PluralCategory.MANY,
                "2000000" to PluralCategory.MANY,
                "1000001" to PluralCategory.OTHER,
                "1000000.5" to PluralCategory.OTHER,
            )
        )
    }

    @Test
    fun `japanese has only other`() {
        assertCategories("ja", mapOf("0" to PluralCategory.OTHER, "1" to PluralCategory.OTHER, "1.5" to PluralCategory.OTHER))
    }

    @Test
    fun `negative numbers use their absolute value`() {
        assertCategories("en", mapOf("-1" to PluralCategory.ONE, "-2" to PluralCategory.OTHER))
        assertCategories("pl", mapOf("-3" to PluralCategory.FEW, "-5" to PluralCategory.MANY))
    }

    @Test
    fun `numbers larger than a long work`() {
        assertCategories(
            "pl",
            mapOf("12345678901234567892" to PluralCategory.FEW, "12345678901234567890" to PluralCategory.MANY)
        )
    }

    // --- lookup by locale --------------------------------------------------------------------

    @Test
    fun `full tag is used before the language`() {
        assertCategories("pt", mapOf("0" to PluralCategory.ONE, "1.5" to PluralCategory.ONE, "1" to PluralCategory.ONE))
        assertCategories("pt-PT", mapOf("0" to PluralCategory.OTHER, "1.5" to PluralCategory.OTHER, "1" to PluralCategory.ONE))
    }

    @Test
    fun `region without own rules uses the language`() {
        assertCategories("pt-BR", mapOf("0" to PluralCategory.ONE))
        assertCategories("pl-PL", mapOf("3" to PluralCategory.FEW))
        assertCategories("en-GB", mapOf("1" to PluralCategory.ONE, "1.0" to PluralCategory.OTHER))
    }

    @Test
    fun `language without rules has only other`() {
        assertCategories("tlh", mapOf("0" to PluralCategory.OTHER, "1" to PluralCategory.OTHER, "2" to PluralCategory.OTHER))
        assertEquals(setOf(PluralCategory.OTHER), PluralRules.categories(Locale.forLanguageTag("tlh")))
    }

    // --- categories of a locale --------------------------------------------------------------

    @Test
    fun `categories lists the categories a locale uses`() {
        assertEquals(setOf(PluralCategory.ONE, PluralCategory.OTHER), PluralRules.categories(Locale.ENGLISH))
        assertEquals(
            setOf(PluralCategory.ONE, PluralCategory.FEW, PluralCategory.MANY, PluralCategory.OTHER),
            PluralRules.categories(Locale.forLanguageTag("pl"))
        )
        assertEquals(PluralCategory.entries.toSet(), PluralRules.categories(Locale.forLanguageTag("ar")))
        assertEquals(setOf(PluralCategory.OTHER), PluralRules.categories(Locale.JAPANESE))
        assertEquals(
            setOf(PluralCategory.ONE, PluralCategory.MANY, PluralCategory.OTHER),
            PluralRules.categories(Locale.forLanguageTag("pt-PT"))
        )
    }
}
