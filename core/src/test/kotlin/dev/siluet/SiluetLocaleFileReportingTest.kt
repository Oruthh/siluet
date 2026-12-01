package dev.siluet

import dev.siluet.exception.SiluetAssetNotFoundException
import dev.siluet.exception.SiluetLocaleException
import dev.siluet.support.InMemorySiluetAssetLoader
import dev.siluet.theme.SiluetTheme
import org.junit.jupiter.api.Test
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/**
 * Errors in locale files and missing locale files reach the caller of `theme.render` as public exceptions:
 * [SiluetLocaleException] for an invalid locale file and [SiluetAssetNotFoundException] when no locale file
 * can be found, both for the `t` filter and for translated section properties.
 */
class SiluetLocaleFileReportingTest {

    /** JSON for a translated property value. */
    private fun translated(key: String): String = """{ "${'$'}t": "$key" }"""

    private fun siluetTheme(
        layout: String,
        locales: Map<String, String> = emptyMap(),
        section: String = "",
        sectionTitle: String = "\"\"",
    ): SiluetTheme = Siluet { defaultLocale = Locale.ENGLISH }.theme {
        assetLoader = InMemorySiluetAssetLoader(
            mapOf(
                "templates/home.json" to """{ "layout": "main" }""",
                "templates/hero.json" to """
                    {
                      "layout": "main",
                      "sections": {
                        "hero": { "name": "hero", "properties": { "title": $sectionTitle } }
                      }
                    }
                """.trimIndent(),
                "layouts/main.html" to layout,
                "sections/hero.html" to section,
            ) + locales.mapKeys { "locales/${it.key}.json" }
        )
    }

    private fun SiluetTheme.renderIn(locale: Locale, template: String = "home") = render(template) { this.locale = locale }

    // --- invalid locale file ---------------------------------------------------------------------

    @Test
    fun `null translation fails the t filter with the source of the locale file`() {
        val theme = siluetTheme("""<p>{{ "nav.home" | t }}</p>""", mapOf("en" to """{ "nav": { "home": null } }"""))

        val exception = assertFailsWith<SiluetLocaleException> { theme.renderIn(Locale.ENGLISH) }

        assertEquals("Translation 'nav.home' must be text or a nested object, but was null in memory:locales/en.json", exception.message)
        assertEquals("memory:locales/en.json", exception.sourceName)
        assertEquals("nav.home", exception.key)
    }

    @Test
    fun `duplicate key fails the t filter with the source of the locale file`() {
        val theme = siluetTheme("""<p>{{ "a.b" | t }}</p>""", mapOf("en" to """{ "a.b": "x", "a": { "b": "y" } }"""))

        val exception = assertFailsWith<SiluetLocaleException> { theme.renderIn(Locale.ENGLISH) }

        assertEquals("Duplicate translation key 'a.b' in memory:locales/en.json", exception.message)
    }

    @Test
    fun `invalid locale file fails even when the requested key itself is valid`() {
        val theme = siluetTheme(
            """<p>{{ "nav.home" | t }}</p>""",
            mapOf("en" to """{ "nav": { "home": "Home", "items": [] } }""")
        )

        val exception = assertFailsWith<SiluetLocaleException> { theme.renderIn(Locale.ENGLISH) }

        assertEquals("Translation 'nav.items' must be text or a nested object, but was an array in memory:locales/en.json", exception.message)
    }

    @Test
    fun `invalid parameter syntax fails the render even when the requested key is valid`() {
        val theme = siluetTheme(
            """<p>{{ "nav.home" | t }}</p>""",
            mapOf("en" to """{ "nav": { "home": "Home", "hello": "Hello {name" } }""")
        )

        val exception = assertFailsWith<SiluetLocaleException> { theme.renderIn(Locale.ENGLISH) }

        assertEquals(
            "Translation 'nav.hello' has invalid syntax: unclosed '{' at position 7 in memory:locales/en.json",
            exception.message,
        )
        assertEquals("nav.hello", exception.key)
    }

    @Test
    fun `reserved key fails the render with the source of the locale file`() {
        val theme = siluetTheme("""<p>{{ "nav.home" | t }}</p>""", mapOf("en" to """{ "nav": { "home": "Home", "${'$'}cart": "Cart" } }"""))

        val exception = assertFailsWith<SiluetLocaleException> { theme.renderIn(Locale.ENGLISH) }

        assertEquals(
            "Translation key 'nav.\$cart' is invalid: segments starting with '\$' are reserved in memory:locales/en.json",
            exception.message,
        )
    }

    @Test
    fun `invalid locale file fails a translated section property`() {
        val theme = siluetTheme(
            layout = "@sections()",
            locales = mapOf("en" to """{ "nav": { "home": null } }"""),
            section = "<h1>{{ section.properties.title }}</h1>",
            sectionTitle = translated("nav.home"),
        )

        val exception = assertFailsWith<SiluetLocaleException> { theme.renderIn(Locale.ENGLISH, "hero") }

        assertEquals("Translation 'nav.home' must be text or a nested object, but was null in memory:locales/en.json", exception.message)
    }

    @Test
    fun `invalid locale file fails the render again after the first failure`() {
        val theme = siluetTheme("""<p>{{ "nav.home" | t }}</p>""", mapOf("en" to """{ "nav": { "home": null } }"""))

        assertFailsWith<SiluetLocaleException> { theme.renderIn(Locale.ENGLISH) }
        assertFailsWith<SiluetLocaleException> { theme.renderIn(Locale.ENGLISH) }
    }

    // --- missing locale file ---------------------------------------------------------------------

    @Test
    fun `missing locale fails the t filter with the requested language tag`() {
        val theme = siluetTheme("""<p>{{ "nav.home" | t }}</p>""")

        val exception = assertFailsWith<SiluetAssetNotFoundException> {
            theme.renderIn(Locale.forLanguageTag("pt-BR"))
        }

        assertEquals("Could not find locale 'pt-BR'", exception.message)
        assertEquals("locale", exception.assetType)
        assertEquals("pt-BR", exception.name)
    }

    @Test
    fun `missing locale fails a translated section property`() {
        val theme = siluetTheme(
            layout = "@sections()",
            section = "<h1>{{ section.properties.title }}</h1>",
            sectionTitle = translated("nav.home"),
        )

        val exception = assertFailsWith<SiluetAssetNotFoundException> { theme.renderIn(Locale.forLanguageTag("pl"), "hero") }

        assertEquals("Could not find locale 'pl'", exception.message)
    }

    @Test
    fun `page without translations renders without any locale file`() {
        val theme = siluetTheme("<p>{{ title }}</p>")

        assertEquals("<p>Shop</p>", theme.render("home", mapOf("title" to "Shop")) { locale = Locale.forLanguageTag("pl") })
    }

    // --- valid locale file -----------------------------------------------------------------------

    @Test
    fun `valid nested locale file translates as before`() {
        val theme = siluetTheme(
            """<p>{{ "nav.home" | t }}|{{ "nav.cart.title" | t }}</p>""",
            mapOf("en" to """{ "nav": { "home": "Home", "cart": { "title": "Cart" } } }""")
        )

        assertEquals("<p>Home|Cart</p>", theme.renderIn(Locale.ENGLISH))
    }
}
