package dev.siluet.filter.string

import dev.siluet.adapter.ValueAdapters
import dev.siluet.declaration.Args
import dev.siluet.filter.SiluetFilter
import dev.siluet.render.RenderContext
import dev.siluet.render.attribute.RenderAttributes
import org.junit.jupiter.api.Test
import java.time.ZoneOffset
import java.util.Locale
import kotlin.test.assertEquals

/**
 * `uppercase`, `lowercase` and `capitalize` follow the casing rules of the render locale.
 */
class LocaleAwareCaseFilterTest {

    private val turkish: Locale = Locale.forLanguageTag("tr")
    private val azerbaijani: Locale = Locale.forLanguageTag("az")

    private fun SiluetFilter<String>.applyIn(locale: Locale, value: String): Any? =
        apply(value, Args(emptyMap()), RenderContext(
            locale = locale,
            zoneId = ZoneOffset.UTC,
            attributes = RenderAttributes.EMPTY,
            adapters = ValueAdapters.EMPTY
        ))

    // --- uppercase -------------------------------------------------------------------------------

    @Test
    fun `uppercase uses the dotted capital i in turkish`() {
        assertEquals("İSTANBUL", UpperCaseFilter().applyIn(turkish, "istanbul"))
    }

    @Test
    fun `uppercase uses the dotted capital i in azerbaijani`() {
        assertEquals("İLHAM", UpperCaseFilter().applyIn(azerbaijani, "ilham"))
    }

    @Test
    fun `uppercase uses the plain capital i in english`() {
        assertEquals("ISTANBUL", UpperCaseFilter().applyIn(Locale.ENGLISH, "istanbul"))
    }

    @Test
    fun `uppercase keeps the dotless i as capital i in turkish`() {
        assertEquals("ILIK", UpperCaseFilter().applyIn(turkish, "ılık"))
    }

    // --- lowercase -------------------------------------------------------------------------------

    @Test
    fun `lowercase uses the dotless small i in turkish`() {
        assertEquals("ısparta", LowerCaseFilter().applyIn(turkish, "ISPARTA"))
    }

    @Test
    fun `lowercase turns the dotted capital i into a plain small i in turkish`() {
        assertEquals("istanbul", LowerCaseFilter().applyIn(turkish, "İSTANBUL"))
    }

    @Test
    fun `lowercase uses the plain small i in english`() {
        assertEquals("isparta", LowerCaseFilter().applyIn(Locale.ENGLISH, "ISPARTA"))
    }

    // --- capitalize ------------------------------------------------------------------------------

    @Test
    fun `capitalize uses the dotted capital i in turkish`() {
        assertEquals("İstanbul", CapitalizeFilter().applyIn(turkish, "istanbul"))
    }

    @Test
    fun `capitalize uses the plain capital i in english`() {
        assertEquals("Istanbul", CapitalizeFilter().applyIn(Locale.ENGLISH, "istanbul"))
    }

    @Test
    fun `capitalize changes only the first character`() {
        assertEquals("İzmir ili", CapitalizeFilter().applyIn(turkish, "izmir ili"))
    }

    @Test
    fun `capitalize uses the title case form of a digraph`() {
        assertEquals("ǅungla", CapitalizeFilter().applyIn(Locale.forLanguageTag("hr"), "ǆungla"))
    }

    // --- behaviour that does not depend on the locale --------------------------------------------

    @Test
    fun `plain ascii text is unchanged by the locale`() {
        listOf(Locale.ENGLISH, Locale.forLanguageTag("pl"), turkish).forEach { locale ->
            assertEquals("HELLO WORLD", UpperCaseFilter().applyIn(locale, "Hello World"), "uppercase in $locale")
            assertEquals("hello world", LowerCaseFilter().applyIn(locale, "Hello World"), "lowercase in $locale")
            assertEquals("Hello world", CapitalizeFilter().applyIn(locale, "hello world"), "capitalize in $locale")
        }
    }

    @Test
    fun `polish letters change case in every locale`() {
        assertEquals("ŻÓŁĆ", UpperCaseFilter().applyIn(Locale.ENGLISH, "żółć"))
        assertEquals("żółć", LowerCaseFilter().applyIn(Locale.forLanguageTag("pl"), "ŻÓŁĆ"))
        assertEquals("Łódź", CapitalizeFilter().applyIn(Locale.forLanguageTag("pl"), "łódź"))
    }

    @Test
    fun `empty string stays empty`() {
        assertEquals("", UpperCaseFilter().applyIn(turkish, ""))
        assertEquals("", LowerCaseFilter().applyIn(turkish, ""))
        assertEquals("", CapitalizeFilter().applyIn(turkish, ""))
    }
}
