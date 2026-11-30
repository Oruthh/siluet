package dev.siluet.theme

import dev.siluet.Siluet
import dev.siluet.exception.SiluetAssetNotFoundException
import dev.siluet.loader.SiluetAssetType
import dev.siluet.support.CountingSiluetAssetLoader
import dev.siluet.support.InMemorySiluetAssetLoader
import org.junit.jupiter.api.Test
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/**
 * A loader can report which locales it has files for. The theme exposes that set, and when it is known,
 * the fallback chain is built from it: the loader is asked only for files that exist, and files outside
 * the set are never loaded. An empty set means "unknown", and the theme asks the loader for every candidate.
 */
class SiluetAvailableLocalesTest {

    private val english: Locale = Locale.ENGLISH
    private val portuguese: Locale = Locale.forLanguageTag("pt")
    private val brazilian: Locale = Locale.forLanguageTag("pt-BR")

    private fun assets(layout: String, vararg locales: Pair<String, String>): Map<String, String> =
        mapOf(
            "templates/home.json" to """{ "layout": "main" }""",
            "layouts/main.html" to layout,
        ) + locales.map { (tag, json) -> "locales/$tag.json" to json }

    private fun theme(loader: InMemorySiluetAssetLoader): SiluetTheme =
        Siluet { defaultLocale = Locale.ENGLISH }.theme { assetLoader = loader }

    private fun countingTheme(loader: CountingSiluetAssetLoader): SiluetTheme =
        Siluet { defaultLocale = Locale.ENGLISH }.theme { assetLoader = loader }

    private fun SiluetTheme.renderIn(tag: String): String = render("home") { locale = Locale.forLanguageTag(tag) }

    // --- listing ---------------------------------------------------------------------------------

    @Test
    fun `theme lists the locales of its loader`() {
        val loader = InMemorySiluetAssetLoader(assets("<p></p>"), availableLocales = setOf(english, portuguese, brazilian))

        assertEquals(setOf(english, portuguese, brazilian), theme(loader).availableLocales())
    }

    @Test
    fun `theme lists no locales when the loader does not know them`() {
        val loader = InMemorySiluetAssetLoader(assets("<p></p>", "en" to """{ "greeting": "Hello" }"""))

        assertEquals(emptySet(), theme(loader).availableLocales())
    }

    @Test
    fun `loader is asked for its locales once`() {
        val loader = CountingSiluetAssetLoader(
            InMemorySiluetAssetLoader(
                assets("""{{ "greeting" | t }}""", "pt" to """{ "greeting": "Olá" }""", "en" to """{ "greeting": "Hello" }"""),
                availableLocales = setOf(english, portuguese),
            )
        )
        val theme = countingTheme(loader)

        theme.availableLocales()
        theme.renderIn("pt-BR")
        theme.renderIn("en-GB")
        theme.availableLocales()

        assertEquals(1, loader.availableLocalesCalls())
    }

    @Test
    fun `listed locales are refreshed after clearing the cache`() {
        val locales = mutableSetOf(english)
        val theme = theme(InMemorySiluetAssetLoader(assets("<p></p>"), availableLocales = locales))

        assertEquals(setOf(english), theme.availableLocales())
        locales += portuguese
        assertEquals(setOf(english), theme.availableLocales())

        theme.clearCache()

        assertEquals(setOf(english, portuguese), theme.availableLocales())
    }

    @Test
    fun `listed locales are refreshed after invalidating a locale`() {
        val locales = mutableSetOf(english)
        val theme = theme(InMemorySiluetAssetLoader(assets("<p></p>"), availableLocales = locales))

        assertEquals(setOf(english), theme.availableLocales())
        locales += portuguese
        assertEquals(setOf(english), theme.availableLocales())

        theme.invalidate(SiluetAssetType.LOCALE, "pt")

        assertEquals(setOf(english, portuguese), theme.availableLocales())
    }

    // --- chain from the known locales ------------------------------------------------------------

    @Test
    fun `known locales translate along the fallback chain`() {
        val loader = InMemorySiluetAssetLoader(
            assets(
                """{{ "greeting" | t }}|{{ "farewell" | t }}|{{ "thanks" | t }}""",
                "pt-BR" to """{ "greeting": "Oi" }""",
                "pt" to """{ "farewell": "Adeus" }""",
                "en" to """{ "thanks": "Thanks" }""",
            ),
            availableLocales = setOf(english, portuguese, brazilian),
        )

        assertEquals("Oi|Adeus|Thanks", theme(loader).renderIn("pt-BR"))
    }

    @Test
    fun `loader is asked only for known locales of the chain`() {
        val loader = CountingSiluetAssetLoader(
            InMemorySiluetAssetLoader(
                assets("""{{ "greeting" | t }}""", "pt" to """{ "greeting": "Olá" }""", "en" to """{ "greeting": "Hello" }"""),
                availableLocales = setOf(english, portuguese),
            )
        )

        assertEquals("Olá", countingTheme(loader).renderIn("pt-BR"))

        assertEquals(0, loader.callsFor("locales/pt-BR"))
        assertEquals(1, loader.callsFor("locales/pt"))
        assertEquals(1, loader.callsFor("locales/en"))
    }

    @Test
    fun `unknown locale makes no loader calls when its chain is already loaded`() {
        val loader = CountingSiluetAssetLoader(
            InMemorySiluetAssetLoader(
                assets("""{{ "greeting" | t }}""", "en" to """{ "greeting": "Hello" }"""),
                availableLocales = setOf(english),
            )
        )
        val theme = countingTheme(loader)

        theme.renderIn("en")
        loader.reset()
        Locale.getISOCountries().take(50).forEach { country ->
            assertEquals("Hello", theme.renderIn("en-$country"))
        }

        assertEquals(0, loader.totalCallsFor("locales/"))
    }

    @Test
    fun `file outside the known locales is not loaded`() {
        val loader = CountingSiluetAssetLoader(
            InMemorySiluetAssetLoader(
                assets("""{{ "greeting" | t }}""", "pt" to """{ "greeting": "Olá" }""", "en" to """{ "greeting": "Hello" }"""),
                availableLocales = setOf(english),
            )
        )

        assertEquals("Hello", countingTheme(loader).renderIn("pt"))
        assertEquals(0, loader.callsFor("locales/pt"))
    }

    @Test
    fun `known locale without a file fails with that locale`() {
        val loader = InMemorySiluetAssetLoader(
            assets("""{{ "greeting" | t }}""", "en" to """{ "greeting": "Hello" }"""),
            availableLocales = setOf(english, Locale.GERMAN),
        )

        val exception = assertFailsWith<SiluetAssetNotFoundException> { theme(loader).renderIn("de") }

        assertEquals("Could not find locale 'de'", exception.message)
    }

    @Test
    fun `no known locale in the chain fails with the requested locale`() {
        val loader = InMemorySiluetAssetLoader(
            assets("""{{ "greeting" | t }}""", "fr" to """{ "greeting": "Bonjour" }"""),
            availableLocales = setOf(Locale.FRENCH),
        )

        val exception = assertFailsWith<SiluetAssetNotFoundException> { theme(loader).renderIn("pt-BR") }

        assertEquals("Could not find locale 'pt-BR'", exception.message)
    }

    // --- changes ---------------------------------------------------------------------------------

    @Test
    fun `newly listed locale is used after invalidating its tag`() {
        val locales = mutableSetOf(english, portuguese)
        val loader = InMemorySiluetAssetLoader(
            assets(
                """{{ "greeting" | t }}""",
                "pt" to """{ "greeting": "Olá" }""",
                "pt-BR" to """{ "greeting": "Oi" }""",
                "en" to """{ "greeting": "Hello" }""",
            ),
            availableLocales = locales,
        )
        val theme = theme(loader)

        assertEquals("Olá", theme.renderIn("pt-BR"))
        locales += brazilian
        theme.invalidate(SiluetAssetType.LOCALE, "pt-BR")

        assertEquals("Oi", theme.renderIn("pt-BR"))
    }

    @Test
    fun `newly listed locale is used after clearing the cache`() {
        val locales = mutableSetOf(english)
        val loader = InMemorySiluetAssetLoader(
            assets("""{{ "greeting" | t }}""", "pt" to """{ "greeting": "Olá" }""", "en" to """{ "greeting": "Hello" }"""),
            availableLocales = locales,
        )
        val theme = theme(loader)

        assertEquals("Hello", theme.renderIn("pt"))
        locales += portuguese
        theme.clearCache()

        assertEquals("Olá", theme.renderIn("pt"))
    }
}
