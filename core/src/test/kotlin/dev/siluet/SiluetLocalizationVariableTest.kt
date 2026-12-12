package dev.siluet

import dev.siluet.exception.SiluetSecurityException
import dev.siluet.exception.SiluetViewException
import dev.siluet.support.InMemorySiluetAssetLoader
import dev.siluet.theme.SiluetTheme
import org.junit.jupiter.api.Test
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/**
 * Built-in template variables start with `$` and come from the engine, not from the model, so they never
 * collide with model keys. `$localization` describes the render locale (`locale`), the theme's default locale
 * (`defaultLocale`) and the locales the theme has files for (`availableLocales`). Each locale has a `tag`,
 * a `language`, a `name` in its own language and a text `direction`.
 */
class SiluetLocalizationVariableTest {

    private val english: Locale = Locale.ENGLISH
    private val polish: Locale = Locale.forLanguageTag("pl")
    private val brazilian: Locale = Locale.forLanguageTag("pt-BR")

    private fun theme(
        layout: String,
        assets: Map<String, String> = emptyMap(),
        availableLocales: Set<Locale> = emptySet(),
        strict: Boolean = false,
    ): SiluetTheme =
        Siluet {
            defaultLocale = Locale.ENGLISH
            strictMode = strict
        }.theme {
            assetLoader = InMemorySiluetAssetLoader(
                mapOf(
                    "templates/home.json" to """{ "layout": "main" }""",
                    "layouts/main.html" to layout,
                    "locales/en.json" to """{ "greeting": "Hello" }""",
                ) + assets,
                availableLocales = availableLocales,
            )
        }

    private fun SiluetTheme.renderIn(tag: String?, model: Any = Unit): String =
        render("home", model) { if (tag != null) locale = Locale.forLanguageTag(tag) }

    private fun direction(tag: String): String =
        theme("{{ \$localization.locale.direction }}").renderIn(tag)

    // --- the render locale --------------------------------------------------------------------

    @Test
    fun `layout sets lang and dir from the render locale`() {
        val theme = theme("""<html lang="{{ ${'$'}localization.locale.tag }}" dir="{{ ${'$'}localization.locale.direction }}"></html>""")

        assertEquals("""<html lang="pt-BR" dir="ltr"></html>""", theme.renderIn("pt-BR"))
        assertEquals("""<html lang="ar-EG" dir="rtl"></html>""", theme.renderIn("ar-EG"))
    }

    @Test
    fun `locale has a tag and a language`() {
        val theme = theme("{{ \$localization.locale.tag }}|{{ \$localization.locale.language }}")

        assertEquals("pt-BR|pt", theme.renderIn("pt-BR"))
        assertEquals("zh-Hant-TW|zh", theme.renderIn("zh-Hant-TW"))
    }

    @Test
    fun `locale name is written in its own language and starts with a capital letter`() {
        val theme = theme("{{ \$localization.locale.name }}")

        assertEquals("English", theme.renderIn("en"))
        assertEquals("Polski", theme.renderIn("pl"))
        assertEquals("Português (Brasil)", theme.renderIn("pt-BR"))
    }

    @Test
    fun `render without a locale describes the default locale of the theme`() {
        val theme = theme("{{ \$localization.locale.tag }}")

        assertEquals("en", theme.renderIn(null))
    }

    @Test
    fun `tag is the requested locale, not the file a translation came from`() {
        val theme = theme("""{{ ${'$'}localization.locale.tag }}|{{ "greeting" | t }}""")

        assertEquals("pt-BR|Hello", theme.renderIn("pt-BR"))
    }

    // --- direction ----------------------------------------------------------------------------

    @Test
    fun `right-to-left languages without a script give rtl`() {
        listOf("ar", "he", "fa", "ur", "ps", "ckb", "yi", "dv", "ug", "sd").forEach { tag ->
            assertEquals("rtl", direction(tag), "direction of $tag")
        }
    }

    @Test
    fun `regional variants of right-to-left languages give rtl`() {
        listOf("ar-EG", "he-IL", "fa-IR", "ur-PK").forEach { tag ->
            assertEquals("rtl", direction(tag), "direction of $tag")
        }
    }

    @Test
    fun `an explicit script decides the direction`() {
        assertEquals("rtl", direction("az-Arab"))
        assertEquals("rtl", direction("pa-Arab"))
        assertEquals("ltr", direction("az-Latn"))
        assertEquals("ltr", direction("sd-Deva"))
    }

    @Test
    fun `left-to-right languages give ltr`() {
        listOf("en", "pl", "de-CH", "zh-Hant-TW", "ja", "ru", "hi").forEach { tag ->
            assertEquals("ltr", direction(tag), "direction of $tag")
        }
    }

    // --- default and available locales --------------------------------------------------------

    @Test
    fun `default locale of the theme`() {
        val theme = theme("{{ \$localization.defaultLocale.tag }}|{{ \$localization.defaultLocale.name }}")

        assertEquals("en|English", theme.renderIn("pl"))
    }

    @Test
    fun `available locales are listed sorted by tag`() {
        val theme = theme(
            """@for(language in ${'$'}localization.availableLocales) {[{{ language.tag }}:{{ language.name }}]}""",
            availableLocales = setOf(brazilian, english, polish),
        )

        assertEquals("[en:English][pl:Polski][pt-BR:Português (Brasil)]", theme.renderIn("pl"))
    }

    @Test
    fun `available locales are empty when the loader does not know them`() {
        val theme = theme("""@for(language in ${'$'}localization.availableLocales) {[{{ language.tag }}]}|""")

        assertEquals("|", theme.renderIn("pl"))
    }

    @Test
    fun `language switcher marks the current locale`() {
        val theme = theme(
            """@for(language in ${'$'}localization.availableLocales) {""" +
                """@if(language.tag == ${'$'}localization.locale.tag) {<b>{{ language.tag }}</b>} @else {<a>{{ language.tag }}</a>}}""",
            availableLocales = setOf(english, polish),
        )

        assertEquals("<a>en</a><b>pl</b>", theme.renderIn("pl").replace(" ", ""))
    }

    // --- visibility ---------------------------------------------------------------------------

    @Test
    fun `sections see the variable`() {
        val theme = theme(
            "@sections()",
            mapOf(
                "templates/home.json" to """{ "layout": "main", "sections": { "hero": { "name": "hero" } } }""",
                "sections/hero.html" to "<section>{{ \$localization.locale.tag }}</section>",
            ),
        )

        assertEquals("<section>pl</section>", theme.renderIn("pl").trim())
    }

    @Test
    fun `components see the variable without passing it, also in strict mode`() {
        val theme = theme(
            """<main>@component("flag")</main>""",
            mapOf("components/flag.html" to "<i>{{ \$localization.locale.tag }}</i>"),
            strict = true,
        )

        assertEquals("<main><i>pl</i></main>", theme.renderIn("pl"))
    }

    @Test
    fun `model entry with the same name does not change the variable`() {
        val theme = theme("{{ localization }}|{{ \$localization.locale.tag }}")

        assertEquals("mine|pl", theme.renderIn("pl", mapOf("localization" to "mine")))
    }

    @Test
    fun `variable works in conditions and filter arguments`() {
        val theme = theme(
            """@if(${'$'}localization.locale.direction == "rtl") {R} @else {L}|{{ ${'$'}localization.locale.name | uppercase }}"""
        )

        assertEquals("L|POLSKI", theme.renderIn("pl").replace(" ", ""))
    }

    // --- dollar signs that are not variables --------------------------------------------------

    @Test
    fun `dollar sign in text and in string literals is printed as is`() {
        val theme = theme("""<p>Only $5! {{ "costs $5" }}</p>""")

        assertEquals("<p>Only $5! costs $5</p>", theme.renderIn("en"))
    }

    // --- strict mode and errors ---------------------------------------------------------------

    @Test
    fun `unknown property of the locale is undefined in strict mode`() {
        val theme = theme("<p>{{ \$localization.locale.foo }}</p>", strict = true)

        val exception = assertFailsWith<SiluetViewException> { theme.renderIn("pl") }

        assertEquals(
            "Undefined property 'foo' of '\$localization.locale' at memory:layouts/main.html:1:28",
            exception.message,
        )
    }

    @Test
    fun `unknown built-in variable is undefined in strict mode`() {
        val theme = theme("<p>{{ \$localisation.locale.tag }}</p>", strict = true)

        val exception = assertFailsWith<SiluetViewException> { theme.renderIn("pl") }

        assertEquals("Undefined global object '\$localisation' at memory:layouts/main.html:1:7", exception.message)
    }

    @Test
    fun `unknown built-in variable prints nothing without strict mode`() {
        val theme = theme("<p>{{ \$localisation }}</p>")

        assertEquals("<p></p>", theme.renderIn("pl"))
    }

    @Test
    fun `dollar sign without a name is a syntax error`() {
        listOf("<p>{{ $ }}</p>", "<p>{{ \$1 }}</p>").forEach { layout ->
            val exception = assertFailsWith<SiluetViewException>(layout) { theme(layout).renderIn("pl") }

            assertEquals(
                "Parse error: Expected a global object name after '\$', e.g. '\$localization' at memory:layouts/main.html:1:7",
                exception.message,
            )
        }
    }

    @Test
    fun `global object cannot be used as a loop variable and the error shows the dollar sign`() {
        val theme = theme("@for(\$x in items) {a}")

        val exception = assertFailsWith<SiluetViewException> { theme.renderIn("pl", mapOf("items" to listOf(1))) }

        assertEquals(
            "Parse error: Expected a loop variable name in '@for', e.g. '@for(item in items)'. Found '\$x'. " +
                "at memory:layouts/main.html:1:6",
            exception.message,
        )
    }

    // --- printing whole objects ---------------------------------------------------------------

    @Test
    fun `printing a locale prints its tag`() {
        val theme = theme("""<html lang="{{ ${'$'}localization.locale }}">{{ ${'$'}localization.defaultLocale }}</html>""")

        assertEquals("""<html lang="pl">en</html>""", theme.renderIn("pl"))
    }

    @Test
    fun `printing the localization object fails`() {
        val theme = theme("<p>{{ \$localization }}</p>")

        assertFailsWith<SiluetSecurityException> { theme.renderIn("pl") }
    }
}
