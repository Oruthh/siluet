package dev.siluet.theme

import dev.siluet.Siluet
import dev.siluet.exception.SiluetAssetNotFoundException
import dev.siluet.exception.SiluetLocaleException
import dev.siluet.loader.SiluetAssetType
import dev.siluet.support.CountingSiluetAssetLoader
import dev.siluet.support.InMemorySiluetAssetLoader
import org.junit.jupiter.api.Test
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * Locale files are named by BCP 47 tag. A render looks keys up along a fallback chain: the candidates of the
 * requested locale (e.g. `pt-BR` → `pt`), then the candidates of the theme's default locale. A key is taken
 * from the first file in the chain that defines it, and every locale file is cached once, whatever chains use it.
 */
class SiluetLocaleFallbackChainTest {

    private fun source(layout: String, vararg locales: Pair<String, String>) = InMemorySiluetAssetLoader(
        mapOf(
            "templates/home.json" to """{ "layout": "main" }""",
            "layouts/main.html" to layout,
        ) + locales.map { (tag, json) -> "locales/$tag.json" to json }
    )

    private fun theme(
        loader: InMemorySiluetAssetLoader,
        defaultLocale: Locale = Locale.ENGLISH,
    ): SiluetTheme = Siluet { this.defaultLocale = defaultLocale }.theme { assetLoader = loader }

    private fun SiluetTheme.renderIn(tag: String): String = render("home") { locale = Locale.forLanguageTag(tag) }

    // --- files named by language tag -------------------------------------------------------------

    @Test
    fun `regional locale file is loaded by its full tag`() {
        val theme = theme(source("""{{ "greeting" | t }}""", "pt-BR" to """{ "greeting": "Oi" }"""))

        assertEquals("Oi", theme.renderIn("pt-BR"))
    }

    @Test
    fun `regional variants of one language use different files`() {
        val theme = theme(
            source(
                """{{ "greeting" | t }}""",
                "pt-BR" to """{ "greeting": "Oi" }""",
                "pt" to """{ "greeting": "Olá" }""",
            )
        )

        assertEquals("Oi", theme.renderIn("pt-BR"))
        assertEquals("Olá", theme.renderIn("pt-PT"))
        assertEquals("Olá", theme.renderIn("pt"))
    }

    @Test
    fun `traditional and simplified chinese use different files`() {
        val theme = theme(
            source(
                """{{ "cart" | t }}""",
                "zh-Hant" to """{ "cart": "購物車" }""",
                "zh-Hans" to """{ "cart": "购物车" }""",
            )
        )

        assertEquals("購物車", theme.renderIn("zh-Hant"))
        assertEquals("购物车", theme.renderIn("zh-Hans"))
    }

    @Test
    fun `chinese region without a script uses the file of its script`() {
        val theme = theme(
            source(
                """{{ "cart" | t }}""",
                "zh-Hant" to """{ "cart": "購物車" }""",
                "zh-Hans" to """{ "cart": "购物车" }""",
            )
        )

        assertEquals("購物車", theme.renderIn("zh-TW"))
        assertEquals("購物車", theme.renderIn("zh-HK"))
        assertEquals("购物车", theme.renderIn("zh-CN"))
    }

    @Test
    fun `latin and cyrillic serbian use different files`() {
        val theme = theme(
            source(
                """{{ "cart" | t }}""",
                "sr-Latn" to """{ "cart": "Korpa" }""",
                "sr" to """{ "cart": "Корпа" }""",
            )
        )

        assertEquals("Korpa", theme.renderIn("sr-Latn-RS"))
        assertEquals("Корпа", theme.renderIn("sr-RS"))
    }

    @Test
    fun `norwegian bokmal falls back to norwegian`() {
        val theme = theme(source("""{{ "cart" | t }}""", "no" to """{ "cart": "Handlekurv" }"""))

        assertEquals("Handlekurv", theme.renderIn("nb-NO"))
    }

    // --- merging along the chain -----------------------------------------------------------------

    @Test
    fun `missing keys fall back key by key along the chain`() {
        val theme = theme(
            source(
                """{{ "greeting" | t }}|{{ "farewell" | t }}|{{ "thanks" | t }}""",
                "pt-BR" to """{ "greeting": "Oi" }""",
                "pt" to """{ "greeting": "Olá", "farewell": "Adeus" }""",
                "en" to """{ "greeting": "Hello", "farewell": "Goodbye", "thanks": "Thanks" }""",
            )
        )

        assertEquals("Oi|Adeus|Thanks", theme.renderIn("pt-BR"))
    }

    @Test
    fun `key missing in the requested file uses the default locale text`() {
        val theme = theme(
            source(
                """{{ "greeting" | t }}|{{ "checkout" | t }}""",
                "de" to """{ "greeting": "Hallo" }""",
                "en" to """{ "greeting": "Hello", "checkout": "Checkout" }""",
            )
        )

        assertEquals("Hallo|Checkout", theme.renderIn("de"))
    }

    @Test
    fun `key missing in the whole chain prints the key`() {
        val theme = theme(
            source(
                """{{ "nav.missing" | t }}""",
                "pt" to """{ "greeting": "Olá" }""",
                "en" to """{ "greeting": "Hello" }""",
            )
        )

        assertEquals("nav.missing", theme.renderIn("pt-BR"))
    }

    @Test
    fun `default locale candidates are part of the chain`() {
        val theme = theme(
            source(
                """{{ "colour" | t }}|{{ "greeting" | t }}""",
                "en-GB" to """{ "colour": "Colour" }""",
                "en" to """{ "colour": "Color", "greeting": "Hello" }""",
            ),
            defaultLocale = Locale.forLanguageTag("en-GB"),
        )

        assertEquals("Colour|Hello", theme.renderIn("de"))
        assertEquals("Colour|Hello", theme.render("home"))
    }

    @Test
    fun `requested locale wins over the default locale`() {
        val theme = theme(
            source(
                """{{ "greeting" | t }}""",
                "pt" to """{ "greeting": "Olá" }""",
                "en" to """{ "greeting": "Hello" }""",
            )
        )

        assertEquals("Olá", theme.renderIn("pt-BR"))
    }

    @Test
    fun `translated section property uses the chain`() {
        val loader = InMemorySiluetAssetLoader(
            mapOf(
                "templates/home.json" to """
                    { "layout": "main", "sections": { "hero": { "name": "hero", "properties": { "title": { "${'$'}t": "hero.title" } } } } }
                """.trimIndent(),
                "layouts/main.html" to "@sections()",
                "sections/hero.html" to "<h1>{{ section.properties.title }}</h1>",
                "locales/pt-BR.json" to """{ "greeting": "Oi" }""",
                "locales/en.json" to """{ "hero": { "title": "Summer sale" } }""",
            )
        )

        assertEquals("<h1>Summer sale</h1>", theme(loader).renderIn("pt-BR"))
    }

    // --- errors ----------------------------------------------------------------------------------

    @Test
    fun `no file in the whole chain fails with the requested locale`() {
        val theme = theme(source("""{{ "greeting" | t }}""", "fr" to """{ "greeting": "Bonjour" }"""))

        val exception = assertFailsWith<SiluetAssetNotFoundException> { theme.renderIn("pt-BR") }

        assertEquals("Could not find locale 'pt-BR'", exception.message)
    }

    @Test
    fun `invalid file anywhere in the chain fails the render`() {
        val theme = theme(
            source(
                """{{ "greeting" | t }}""",
                "pt-BR" to """{ "greeting": "Oi" }""",
                "en" to """{ "greeting": null }""",
            )
        )

        val exception = assertFailsWith<SiluetLocaleException> { theme.renderIn("pt-BR") }

        assertEquals("memory:locales/en.json", exception.sourceName)
    }

    // --- caching ---------------------------------------------------------------------------------

    @Test
    fun `cached chain is rendered again without loading locale files`() {
        val loader = CountingSiluetAssetLoader(
            source(
                """{{ "greeting" | t }}""",
                "pt-BR" to """{ "greeting": "Oi" }""",
                "pt" to """{ "greeting": "Olá" }""",
                "en" to """{ "greeting": "Hello" }""",
            )
        )
        val theme = Siluet { defaultLocale = Locale.ENGLISH }.theme { assetLoader = loader }

        theme.renderIn("pt-BR")
        loader.reset()
        theme.renderIn("pt-BR")

        assertEquals(0, loader.totalCallsFor("locales/"))
    }

    @Test
    fun `each locale file is loaded at most once for one render`() {
        val loader = CountingSiluetAssetLoader(
            source(
                """{{ "a" | t }}{{ "b" | t }}{{ "c" | t }}""",
                "pt-BR" to """{ "a": "1" }""",
                "pt" to """{ "b": "2" }""",
                "en" to """{ "c": "3" }""",
            )
        )
        val theme = Siluet { defaultLocale = Locale.ENGLISH }.theme { assetLoader = loader }

        assertEquals("123", theme.renderIn("pt-BR"))
        assertEquals(1, loader.callsFor("locales/pt-BR"))
        assertEquals(1, loader.callsFor("locales/pt"))
        assertEquals(1, loader.callsFor("locales/en"))
    }

    @Test
    fun `many unknown locales do not evict compiled views`() {
        val loader = CountingSiluetAssetLoader(source("""{{ "greeting" | t }}""", "en" to """{ "greeting": "Hello" }"""))
        val theme = Siluet { defaultLocale = Locale.ENGLISH }.theme {
            assetLoader = loader
            maxCacheEntries = 5
        }

        theme.renderIn("en")
        Locale.getISOCountries().take(200).forEach { country ->
            assertEquals("Hello", theme.renderIn("en-$country"))
        }

        assertEquals(1, loader.callsFor("layouts/main"))
        assertEquals(1, loader.callsFor("templates/home"))
        assertTrue(theme.cacheStats().size <= 5, "cache size ${theme.cacheStats().size}")
    }

    // --- invalidation ----------------------------------------------------------------------------

    @Test
    fun `invalidating a parent locale refreshes renders of its regional locales`() {
        val source = source(
            """{{ "greeting" | t }}|{{ "farewell" | t }}""",
            "pt-BR" to """{ "greeting": "Oi" }""",
            "pt" to """{ "farewell": "Adeus" }""",
        )
        val theme = theme(source)

        assertEquals("Oi|Adeus", theme.renderIn("pt-BR"))
        source["locales/pt.json"] = """{ "farewell": "Tchau" }"""
        theme.invalidate(SiluetAssetType.LOCALE, "pt")

        assertEquals("Oi|Tchau", theme.renderIn("pt-BR"))
    }

    @Test
    fun `invalidating a regional locale refreshes its renders`() {
        val source = source("""{{ "greeting" | t }}""", "pt-BR" to """{ "greeting": "Oi" }""")
        val theme = theme(source)

        assertEquals("Oi", theme.renderIn("pt-BR"))
        source["locales/pt-BR.json"] = """{ "greeting": "Olá, tudo bem?" }"""
        theme.invalidate(SiluetAssetType.LOCALE, "pt-BR")

        assertEquals("Olá, tudo bem?", theme.renderIn("pt-BR"))
    }

    @Test
    fun `invalidating the default locale refreshes renders that fall back to it`() {
        val source = source(
            """{{ "greeting" | t }}|{{ "checkout" | t }}""",
            "de" to """{ "greeting": "Hallo" }""",
            "en" to """{ "checkout": "Checkout" }""",
        )
        val theme = theme(source)

        assertEquals("Hallo|Checkout", theme.renderIn("de"))
        source["locales/en.json"] = """{ "checkout": "Pay now" }"""
        theme.invalidate(SiluetAssetType.LOCALE, "en")

        assertEquals("Hallo|Pay now", theme.renderIn("de"))
    }

    @Test
    fun `newly added file is used after clearing the cache`() {
        val source = source("""{{ "greeting" | t }}""", "pt" to """{ "greeting": "Olá" }""")
        val theme = theme(source)

        assertEquals("Olá", theme.renderIn("pt-BR"))
        source["locales/pt-BR.json"] = """{ "greeting": "Oi" }"""
        theme.clearCache()

        assertEquals("Oi", theme.renderIn("pt-BR"))
    }

    @Test
    fun `newly added file is used after invalidating its tag`() {
        val source = source("""{{ "greeting" | t }}""", "pt" to """{ "greeting": "Olá" }""")
        val theme = theme(source)

        assertEquals("Olá", theme.renderIn("pt-BR"))
        source["locales/pt-BR.json"] = """{ "greeting": "Oi" }"""
        theme.invalidate(SiluetAssetType.LOCALE, "pt-BR")

        assertEquals("Oi", theme.renderIn("pt-BR"))
    }
}
