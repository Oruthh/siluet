package dev.siluet.theme

import dev.siluet.Siluet
import dev.siluet.SiluetConfig
import dev.siluet.exception.SiluetAssetNotFoundException
import dev.siluet.support.InMemorySiluetAssetLoader
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/**
 * Every theme has a default locale: its own `defaultLocale`, or the engine's when the theme sets none.
 * A render without `locale` uses it, missing locale files fall back to it, and the JVM default locale
 * never changes the output.
 */
class SiluetThemeDefaultLocaleTest {

    private val polish: Locale = Locale.forLanguageTag("pl")
    private val german: Locale = Locale.GERMAN

    private val locales = mapOf(
        "locales/en.json" to """{ "greeting": "Hello" }""",
        "locales/pl.json" to """{ "greeting": "Cześć" }""",
    )

    private fun assets(layout: String, locales: Map<String, String> = this.locales) = InMemorySiluetAssetLoader(
        mapOf(
            "templates/home.json" to """{ "layout": "main" }""",
            "layouts/main.html" to layout,
        ) + locales
    )

    private fun theme(
        layout: String,
        themeDefault: Locale? = null,
        engineDefault: Locale? = null,
        locales: Map<String, String> = this.locales,
        engine: SiluetConfig.() -> Unit = {},
    ): SiluetTheme = Siluet {
        engineDefault?.let { defaultLocale = it }
        engine()
    }.theme {
        assetLoader = assets(layout, locales)
        themeDefault?.let { defaultLocale = it }
    }

    private fun <T> withJvmDefault(locale: Locale, block: () -> T): T {
        val previous = Locale.getDefault()
        Locale.setDefault(locale)
        try {
            return block()
        } finally {
            Locale.setDefault(previous)
        }
    }

    // --- configuration ---------------------------------------------------------------------------

    @Test
    fun `theme without a default locale on the theme or the engine is rejected`() {
        val exception = assertFailsWith<IllegalArgumentException> {
            Siluet { }.theme { assetLoader = assets("<p></p>") }
        }

        assertEquals("defaultLocale must be configured in SiluetThemeConfig or SiluetConfig.", exception.message)
    }

    @Test
    fun `theme uses the engine default locale when it sets none`() {
        val theme = theme("""<p>{{ "greeting" | t }}</p>""", engineDefault = polish)

        assertEquals("<p>Cześć</p>", theme.render("home"))
    }

    @Test
    fun `theme default locale wins over the engine default locale`() {
        val theme = theme("""<p>{{ "greeting" | t }}</p>""", themeDefault = Locale.ENGLISH, engineDefault = polish)

        assertEquals("<p>Hello</p>", theme.render("home"))
    }

    @Test
    fun `themes of one engine can have different default locales`() {
        val siluet = Siluet { defaultLocale = Locale.ENGLISH }
        val english = siluet.theme { assetLoader = assets("""<p>{{ "greeting" | t }}</p>""") }
        val polishTheme = siluet.theme {
            assetLoader = assets("""<p>{{ "greeting" | t }}</p>""")
            defaultLocale = polish
        }

        assertEquals("<p>Hello</p>", english.render("home"))
        assertEquals("<p>Cześć</p>", polishTheme.render("home"))
    }

    // --- render without a locale -----------------------------------------------------------------

    @Test
    fun `render without a locale translates in the default locale`() {
        val theme = theme("""<p>{{ "greeting" | t }}</p>""", themeDefault = polish)

        assertEquals("<p>Cześć</p>", theme.render("home"))
    }

    @Test
    fun `render without a locale formats dates in the default locale`() {
        val theme = theme("""<p>{{ day | date("d MMMM yyyy") }}</p>""", themeDefault = polish)

        assertEquals("<p>3 listopada 2026</p>", theme.render("home", mapOf("day" to LocalDate.of(2026, 11, 3))))
    }

    @Test
    fun `render without a locale gives filters the default locale`() {
        val theme = theme(
            """<p>{{ "x" | localeTag }}</p>""",
            themeDefault = polish,
            engine = { filter<Any?>("localeTag") { apply { _, context -> context.locale.toLanguageTag() } } },
        )

        assertEquals("<p>pl</p>", theme.render("home"))
    }

    @Test
    fun `explicit locale wins over the default locale`() {
        val theme = theme("""<p>{{ "greeting" | t }}</p>""", themeDefault = polish)

        assertEquals("<p>Hello</p>", theme.render("home") { locale = Locale.ENGLISH })
    }

    // --- fallback --------------------------------------------------------------------------------

    @Test
    fun `missing requested locale file falls back to the default locale file`() {
        val theme = theme("""<p>{{ "greeting" | t }}</p>""", themeDefault = Locale.ENGLISH)

        assertEquals("<p>Hello</p>", theme.render("home") { locale = german })
    }

    @Test
    fun `missing requested and default locale files fail with the requested locale`() {
        val theme = theme(
            """<p>{{ "greeting" | t }}</p>""",
            themeDefault = Locale.FRENCH,
            locales = mapOf("locales/pl.json" to """{ "greeting": "Cześć" }"""),
        )

        val exception = assertFailsWith<SiluetAssetNotFoundException> { theme.render("home") { locale = german } }

        assertEquals("Could not find locale 'de'", exception.message)
    }

    // --- jvm default locale ----------------------------------------------------------------------

    @Test
    fun `jvm default locale does not change a render without a locale`() {
        val theme = theme("""<p>{{ "greeting" | t }}</p>""", themeDefault = Locale.ENGLISH)

        assertEquals("<p>Hello</p>", withJvmDefault(polish) { theme.render("home") })
        assertEquals("<p>Hello</p>", withJvmDefault(german) { theme.render("home") })
    }

    @Test
    fun `jvm default locale is not used as a fallback`() {
        val theme = theme("""<p>{{ "greeting" | t }}</p>""", themeDefault = Locale.ENGLISH)

        assertEquals("<p>Hello</p>", withJvmDefault(polish) { theme.render("home") { locale = german } })
    }

    @Test
    fun `jvm default locale does not change dates`() {
        val theme = theme("""<p>{{ day | date("d MMMM yyyy") }}</p>""", themeDefault = Locale.ENGLISH)

        assertEquals(
            "<p>3 November 2026</p>",
            withJvmDefault(polish) { theme.render("home", mapOf("day" to LocalDate.of(2026, 11, 3))) }
        )
    }

    @Test
    fun `missing locale without any locale files fails even when the jvm default has one`() {
        val theme = theme(
            """<p>{{ "greeting" | t }}</p>""",
            themeDefault = Locale.FRENCH,
            locales = mapOf("locales/pl.json" to """{ "greeting": "Cześć" }"""),
        )

        assertFailsWith<SiluetAssetNotFoundException> { withJvmDefault(polish) { theme.render("home") { locale = german } } }
    }
}
