package dev.siluet

import dev.siluet.exception.SiluetViewException
import dev.siluet.html.asSafeHTML
import dev.siluet.support.InMemorySiluetAssetLoader
import dev.siluet.theme.SiluetTheme
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/**
 * Plural translations: a translation can be an object with `$plural` naming a numeric parameter. The branch is chosen
 * by the CLDR plural category of the number for the locale of the file the translation comes from; exact branches
 * (`$0`, `$1`, ...) win over categories. The category is taken from the number as it is printed, so `1.0` counts as `1`.
 *
 * A missing plural parameter fails in strict mode and chooses `$other` without it; `null` chooses `$other`; a value
 * that is not a number always fails. Branches are ordinary translations with `{name}` placeholders and can be nested.
 */
class SiluetPluralTranslationTest {

    private companion object {
        const val D = '$'
    }

    private val locales = mapOf(
        "locales/en.json" to """
            {
              "cart": {
                "items": { "${D}plural": "count", "${D}0": "Your cart is empty", "${D}one": "{count} item", "${D}other": "{count} items" }
              },
              "notice": { "${D}plural": "count", "${D}one": "You have a message", "${D}other": "You have messages" },
              "greeting": { "${D}plural": "count", "${D}one": "Hello {name}, one message", "${D}other": "Hello {name}, {count} messages" },
              "terms": { "${D}plural": "count", "${D}one": "Accept {link} & 1 rule", "${D}other": "Accept {link} & {count} rules" },
              "files": {
                "${D}plural": "files",
                "${D}one": { "${D}plural": "folders", "${D}one": "1 file in 1 folder", "${D}other": "1 file in {folders} folders" },
                "${D}other": { "${D}plural": "folders", "${D}one": "{files} files in 1 folder", "${D}other": "{files} files in {folders} folders" }
              }
            }
        """.trimIndent(),
        "locales/pl.json" to """
            {
              "cart": {
                "items": {
                  "${D}plural": "count",
                  "${D}0": "Koszyk jest pusty",
                  "${D}one": "{count} przedmiot",
                  "${D}few": "{count} przedmioty",
                  "${D}many": "{count} przedmiotów",
                  "${D}other": "{count} przedmiotu"
                }
              }
            }
        """.trimIndent(),
        "locales/ar.json" to """
            {
              "cart": {
                "items": {
                  "${D}plural": "count",
                  "${D}zero": "zero", "${D}one": "one", "${D}two": "two", "${D}few": "few", "${D}many": "many", "${D}other": "other"
                }
              }
            }
        """.trimIndent(),
        "locales/fr.json" to """
            {
              "cart": {
                "items": {
                  "${D}plural": "count", "${D}1": "un seul article", "${D}one": "{count} article", "${D}many": "des millions", "${D}other": "{count} articles"
                }
              }
            }
        """.trimIndent(),
        "locales/pt.json" to """{ "cart": { "items": { "${D}plural": "count", "${D}one": "{count} item", "${D}other": "{count} itens" } } }""",
        "locales/de.json" to """{ "cart": { "title": "Warenkorb" } }""",
    )

    private fun theme(layout: String, strict: Boolean = false, extra: Map<String, String> = emptyMap()): SiluetTheme =
        Siluet {
            defaultLocale = Locale.ENGLISH
            strictMode = strict
        }.theme {
            assetLoader = InMemorySiluetAssetLoader(
                locales + mapOf(
                    "templates/home.json" to """{ "layout": "main" }""",
                    "layouts/main.html" to layout,
                ) + extra
            )
        }

    private fun render(
        layout: String,
        model: Map<String, Any?> = emptyMap(),
        tag: String = "en",
        strict: Boolean = false,
        extra: Map<String, String> = emptyMap(),
    ): String = theme(layout, strict, extra).render("home", model) { locale = Locale.forLanguageTag(tag) }

    /** Renders `cart.items` for each count and returns the results joined with `|`. */
    private fun items(tag: String, vararg counts: Any, extra: Map<String, String> = emptyMap()): String =
        counts.joinToString("|") { render("""{{ "cart.items" | t(count = n) }}""", mapOf("n" to it), tag, extra = extra) }

    // --- choosing the branch -------------------------------------------------------------------

    @Test
    fun `english chooses one and other`() {
        assertEquals("1 item|2 items|21 items", items("en", 1, 2, 21))
    }

    @Test
    fun `exact branch wins over the category`() {
        assertEquals("Your cart is empty", items("en", 0))
        assertEquals("un seul article|0 article", items("fr", 1, 0))
    }

    @Test
    fun `polish chooses one, few, many and other`() {
        assertEquals(
            "1 przedmiot|3 przedmioty|22 przedmioty|5 przedmiotów|12 przedmiotów|21 przedmiotów|1,5 przedmiotu",
            items("pl", 1, 3, 22, 5, 12, 21, 1.5)
        )
    }

    @Test
    fun `arabic chooses all six categories`() {
        assertEquals("zero|one|two|few|many|other", items("ar", 0, 1, 2, 3, 11, 100))
    }

    @Test
    fun `french chooses one for fractions below 2 and many for millions`() {
        assertEquals("1,5 article|2 articles|des millions", items("fr", 1.5, 2, 1_000_000))
    }

    @Test
    fun `long and big decimal values choose the branch like integers`() {
        assertEquals("1 item|3 przedmioty", items("en", 1L) + "|" + items("pl", BigDecimal("3")))
    }

    // --- the printed number decides ------------------------------------------------------------

    @Test
    fun `a number that prints without fraction digits counts as an integer`() {
        assertEquals("1 item", items("en", 1.0))
        assertEquals("1 item", items("en", BigDecimal("1.00")))
        assertEquals("2 przedmioty", items("pl", 2.0004))
    }

    @Test
    fun `a number that prints with fraction digits counts as a fraction`() {
        assertEquals("1.5 items", items("en", BigDecimal("1.50")))
        assertEquals("1.001 items", items("en", BigDecimal("1.0005")))
    }

    @Test
    fun `negative numbers use the category of their absolute value`() {
        assertEquals("-1 item", items("en", -1))
    }

    // --- locale of the rules -------------------------------------------------------------------

    @Test
    fun `rules come from the file the translation comes from`() {
        assertEquals("0 item|1,5 item", items("pt-BR", 0, 1.5))
        assertEquals("0 item", items("pt-PT", 0))
    }

    @Test
    fun `a regional file uses its own rules`() {
        val ptPT = mapOf("locales/pt-PT.json" to """{ "cart": { "items": { "${D}plural": "count", "${D}one": "{count} item", "${D}other": "{count} itens" } } }""")

        assertEquals("0 itens|1 item", items("pt-PT", 0, 1, extra = ptPT))
    }

    @Test
    fun `a translation from the default locale uses the default locale rules`() {
        assertEquals("2 items|Warenkorb", items("de", 2) + "|" + render("""{{ "cart.title" | t }}""", tag = "de"))
    }

    // --- branches ------------------------------------------------------------------------------

    @Test
    fun `other placeholders work inside branches`() {
        assertEquals(
            "Hello Ann, one message|Hello Ann, 3 messages",
            listOf(1, 3).joinToString("|") { render("""{{ "greeting" | t(count = n, name = "Ann") }}""", mapOf("n" to it)) }
        )
    }

    @Test
    fun `nested plural messages choose a branch on each level`() {
        val layout = """{{ "files" | t(files = f, folders = d) }}"""

        assertEquals(
            "1 file in 1 folder|1 file in 3 folders|5 files in 1 folder|5 files in 2 folders",
            listOf(1 to 1, 1 to 3, 5 to 1, 5 to 2).joinToString("|") { (f, d) -> render(layout, mapOf("f" to f, "d" to d)) }
        )
    }

    @Test
    fun `branch text and parameters are escaped`() {
        assertEquals(
            "Hello &lt;b&gt;Ann&lt;/b&gt;, 2 messages",
            render("""{{ "greeting" | t(count = 2, name = "<b>Ann</b>") }}""")
        )
    }

    @Test
    fun `SafeHTML parameter in the chosen branch is inserted as it is`() {
        val model = mapOf("link" to "<a>terms</a>".asSafeHTML())

        assertEquals("Accept <a>terms</a> &amp; 2 rules", render("""{{ "terms" | t(count = 2, link = link) }}""", model))
    }

    // --- missing and invalid values ------------------------------------------------------------

    @Test
    fun `missing plural parameter fails in strict mode`() {
        val exception = assertFailsWith<SiluetViewException> { render("""<p>{{ "notice" | t }}</p>""", strict = true) }

        assertEquals(
            "Filter 't' failed: missing parameter 'count' for translation 'notice' in locale 'en' at memory:layouts/main.html:1:18",
            exception.message,
        )
    }

    @Test
    fun `missing plural parameter chooses other without strict mode`() {
        assertEquals("You have messages", render("""{{ "notice" | t }}"""))
        assertEquals("{count} items", render("""{{ "cart.items" | t }}"""))
    }

    @Test
    fun `null chooses other even in strict mode`() {
        assertEquals("You have messages", render("""{{ "notice" | t(count = n) }}""", mapOf("n" to null), strict = true))
    }

    @Test
    fun `value that is not a number fails even without strict mode`() {
        val exception = assertFailsWith<SiluetViewException> {
            render("""<p>{{ "notice" | t(count = n) }}</p>""", mapOf("n" to "5"))
        }

        assertEquals(
            "Filter 't' failed: parameter 'count' of translation 'notice' must be a number, but was String " +
                "at memory:layouts/main.html:1:18",
            exception.message,
        )
    }

    @Test
    fun `branches cannot be used as keys`() {
        val exception = assertFailsWith<SiluetViewException> { render("""<p>{{ "cart.items.${D}one" | t }}</p>""") }

        assertEquals(
            "Filter 't' failed: translation key 'cart.items.\$one' is invalid: segments starting with '\$' are reserved " +
                "at memory:layouts/main.html:1:27",
            exception.message,
        )
    }

    // --- translated properties -----------------------------------------------------------------

    private fun sectionTheme(strict: Boolean): SiluetTheme = theme(
        layout = "@sections()",
        strict = strict,
        extra = mapOf(
            "templates/home.json" to
                """{ "layout": "main", "sections": { "hero": { "name": "hero", "properties": { "title": { "${D}t": "notice" } } } } }""",
            "sections/hero.html" to "<h1>{{ section.properties.title }}</h1>",
        ),
    )

    @Test
    fun `translated property with a plural message chooses other without strict mode`() {
        assertEquals("<h1>You have messages</h1>", sectionTheme(strict = false).render("home") { locale = Locale.ENGLISH }.trim())
    }

    @Test
    fun `translated property with a plural message fails in strict mode with the property path`() {
        val exception = assertFailsWith<SiluetViewException> {
            sectionTheme(strict = true).render("home") { locale = Locale.ENGLISH }
        }

        assertEquals(
            "Missing parameter 'count' for translation 'notice' in locale 'en' " +
                "in property 'title' of memory:templates/home.json at memory:sections/hero.html:1:27",
            exception.message,
        )
    }
}
