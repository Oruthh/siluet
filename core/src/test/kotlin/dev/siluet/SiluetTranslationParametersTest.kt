package dev.siluet

import dev.siluet.exception.SiluetViewException
import dev.siluet.html.asSafeHTML
import dev.siluet.render.SiluetPrintable
import dev.siluet.support.InMemorySiluetAssetLoader
import dev.siluet.theme.SiluetTheme
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/**
 * Translation parameters: a translation can contain `{name}` placeholders, filled with named arguments of the `t`
 * filter (`{{ "cart.greeting" | t(name = user.name) }}`). Spaces inside the braces do not matter, `\{` and `\}` print
 * literal braces and `\\` prints a backslash.
 *
 * Numbers are formatted for the render locale like the `number` filter does, `null` prints nothing and other
 * printable values print their text. The result is escaped once when printed; a `SafeHTML` parameter is inserted as it is, with the rest
 * of the translation escaped. A missing parameter fails in strict mode and is printed as `{name}` without it.
 */
class SiluetTranslationParametersTest {

    private val locales = mapOf(
        "locales/en.json" to """
            {
              "greeting": "Hello {name}!",
              "spaced": "Hello { name }, welcome to {  shop  }",
              "order": "{first} before {second}",
              "twice": "{name}, oh {name}",
              "count": "Items: {count}",
              "value": "[{value}]",
              "terms": "Accept {link} & <rules>",
              "markup": "<b>{name}</b>",
              "literal": "Use \\{name\\} to print a name, not {name}",
              "backslash": "C:\\\\{dir}",
              "plain": "Don't panic: 100% \\ safe",
              "unicode": "Cześć {imię}"
            }
        """.trimIndent(),
        "locales/pl.json" to """{ "count": "Pozycje: {count}" }""",
        "locales/pt.json" to """{ "greeting": "Olá {nome}!" }""",
        "locales/pt-BR.json" to """{ "count": "Itens: {count}" }""",
    )

    private fun theme(layout: String, strict: Boolean = false): SiluetTheme =
        Siluet {
            defaultLocale = Locale.ENGLISH
            strictMode = strict
        }.theme {
            assetLoader = InMemorySiluetAssetLoader(
                locales + mapOf(
                    "templates/home.json" to """{ "layout": "main" }""",
                    "layouts/main.html" to layout,
                )
            )
        }

    private fun render(layout: String, model: Map<String, Any?> = emptyMap(), tag: String = "en", strict: Boolean = false): String =
        theme(layout, strict).render("home", model) { locale = Locale.forLanguageTag(tag) }

    private fun renderError(layout: String, model: Map<String, Any?> = emptyMap(), tag: String = "en", strict: Boolean = true): SiluetViewException =
        assertFailsWith<SiluetViewException> { render(layout, model, tag, strict) }

    private class Person(private val name: String) : SiluetPrintable {
        override fun toTemplateText(): CharSequence = name
    }

    // --- substitution ---------------------------------------------------------------------------

    @Test
    fun `parameter is replaced with the named argument`() {
        assertEquals("<p>Hello Ann!</p>", render("""<p>{{ "greeting" | t(name = "Ann") }}</p>"""))
    }

    @Test
    fun `parameter can come from the model`() {
        assertEquals("<p>Hello Ann!</p>", render("""<p>{{ "greeting" | t(name = user) }}</p>""", mapOf("user" to "Ann")))
    }

    @Test
    fun `spaces inside the braces do not matter`() {
        assertEquals(
            "<p>Hello Ann, welcome to Shop</p>",
            render("""<p>{{ "spaced" | t(name = "Ann", shop = "Shop") }}</p>""")
        )
    }

    @Test
    fun `arguments can be given in any order`() {
        assertEquals("<p>A before B</p>", render("""<p>{{ "order" | t(second = "B", first = "A") }}</p>"""))
    }

    @Test
    fun `the same parameter can be used twice`() {
        assertEquals("<p>Ann, oh Ann</p>", render("""<p>{{ "twice" | t(name = "Ann") }}</p>"""))
    }

    @Test
    fun `arguments the translation does not use are ignored`() {
        assertEquals("<p>Hello Ann!</p>", render("""<p>{{ "greeting" | t(name = "Ann", age = 30) }}</p>"""))
    }

    @Test
    fun `arguments are ignored by a translation without parameters`() {
        assertEquals("<p>Don&#39;t panic: 100% \\ safe</p>", render("""<p>{{ "plain" | t(name = "Ann") }}</p>"""))
    }

    @Test
    fun `parameter names can contain non-ASCII letters`() {
        assertEquals("<p>Cześć Ann</p>", render("""<p>{{ "unicode" | t(imię = "Ann") }}</p>"""))
    }

    @Test
    fun `translation with parameters can be chained with other filters`() {
        assertEquals("<p>HELLO ANN!</p>", render("""<p>{{ "greeting" | t(name = "Ann") | uppercase }}</p>"""))
    }

    // --- escapes --------------------------------------------------------------------------------

    @Test
    fun `escaped braces print literal braces`() {
        assertEquals(
            "<p>Use {name} to print a name, not Ann</p>",
            render("""<p>{{ "literal" | t(name = "Ann") }}</p>""")
        )
    }

    @Test
    fun `escaped backslash prints a backslash before a parameter`() {
        assertEquals("<p>C:\\Users</p>", render("""<p>{{ "backslash" | t(dir = "Users") }}</p>"""))
    }

    @Test
    fun `translation without braces is unchanged`() {
        assertEquals("<p>Don&#39;t panic: 100% \\ safe</p>", render("""<p>{{ "plain" | t }}</p>"""))
    }

    // --- values ---------------------------------------------------------------------------------

    @Test
    fun `numbers are formatted for the render locale`() {
        val layout = """<p>{{ "count" | t(count = count) }}</p>"""
        val model = mapOf("count" to 1234.5)

        assertEquals("<p>Items: 1,234.5</p>", render(layout, model, "en"))
        assertEquals("<p>Pozycje: 1\u00A0234,5</p>", render(layout, model, "pl"))
    }

    @Test
    fun `numbers use the render locale even when the translation comes from a fallback file`() {
        val layout = """<p>{{ "greeting" | t(nome = count) }}</p>"""

        assertEquals("<p>Olá 1.234,5!</p>", render(layout, mapOf("count" to 1234.5), "pt-BR"))
    }

    @Test
    fun `integers and big decimals are formatted like the number filter does`() {
        assertEquals("<p>Items: 1,000</p>", render("""<p>{{ "count" | t(count = count) }}</p>""", mapOf("count" to 1000)))
        assertEquals(
            "<p>Items: 1,234.5</p>",
            render("""<p>{{ "count" | t(count = count) }}</p>""", mapOf("count" to BigDecimal("1234.50")))
        )
    }

    @Test
    fun `null prints nothing`() {
        assertEquals("<p>[]</p>", render("""<p>{{ "value" | t(value = nick) }}</p>""", mapOf("nick" to null)))
    }

    @Test
    fun `booleans and printable objects print their text`() {
        assertEquals("<p>[true]</p>", render("""<p>{{ "value" | t(value = flag) }}</p>""", mapOf("flag" to true)))
        assertEquals("<p>[Ann]</p>", render("""<p>{{ "value" | t(value = person) }}</p>""", mapOf("person" to Person("Ann"))))
    }

    // --- escaping -------------------------------------------------------------------------------

    @Test
    fun `parameter values are escaped`() {
        assertEquals(
            "<p>Hello &lt;script&gt;alert(1)&lt;/script&gt;!</p>",
            render("""<p>{{ "greeting" | t(name = "<script>alert(1)</script>") }}</p>""")
        )
    }

    @Test
    fun `parameter values are escaped inside an attribute`() {
        assertEquals(
            """<input placeholder="Hello &quot;Ann&quot; &amp; co!">""",
            render("""<input placeholder="{{ "greeting" | t(name = name) }}">""", mapOf("name" to "\"Ann\" & co"))
        )
    }

    @Test
    fun `rawHTML prints the translation and its parameters raw`() {
        assertEquals(
            "<p><b><i>Ann</i></b></p>",
            render("""<p>{{ "markup" | t(name = "<i>Ann</i>") | rawHTML }}</p>""")
        )
    }

    @Test
    fun `SafeHTML parameter is inserted as it is and the rest of the translation is escaped`() {
        val model = mapOf("link" to """<a href="/terms">terms</a>""".asSafeHTML())

        assertEquals(
            """<p>Accept <a href="/terms">terms</a> &amp; &lt;rules&gt;</p>""",
            render("""<p>{{ "terms" | t(link = link) }}</p>""", model)
        )
    }

    @Test
    fun `other parameters are escaped next to a SafeHTML parameter`() {
        val model = mapOf("link" to "<a>x</a>".asSafeHTML(), "name" to "<i>Ann</i>")

        assertEquals(
            "<p>&lt;i&gt;Ann&lt;/i&gt; before <a>x</a></p>",
            render("""<p>{{ "order" | t(first = name, second = link) }}</p>""", model)
        )
    }

    @Test
    fun `translation with a SafeHTML parameter is not escaped twice by rawHTML`() {
        val model = mapOf("link" to "<a>x</a>".asSafeHTML())

        assertEquals(
            "<p>Accept <a>x</a> &amp; &lt;rules&gt;</p>",
            render("""<p>{{ "terms" | t(link = link) | rawHTML }}</p>""", model)
        )
    }

    // --- fallback -------------------------------------------------------------------------------

    @Test
    fun `parameters work for a translation from a fallback file`() {
        assertEquals("<p>Olá Ann!</p>", render("""<p>{{ "greeting" | t(nome = "Ann") }}</p>""", tag = "pt-BR"))
    }

    // --- missing parameters ---------------------------------------------------------------------

    @Test
    fun `missing parameter fails in strict mode with the key and the locale`() {
        val exception = renderError("""<p>{{ "greeting" | t(nick = "Ann") }}</p>""")

        assertEquals(
            "Filter 't' failed: missing parameter 'name' for translation 'greeting' in locale 'en' " +
                "at memory:layouts/main.html:1:20",
            exception.message,
        )
    }

    @Test
    fun `missing parameter fails in strict mode when t has no arguments`() {
        val exception = renderError("""<p>{{ "greeting" | t }}</p>""")

        assertEquals(
            "Filter 't' failed: missing parameter 'name' for translation 'greeting' in locale 'en' " +
                "at memory:layouts/main.html:1:20",
            exception.message,
        )
    }

    @Test
    fun `missing parameter names the locale of the file the translation comes from`() {
        val exception = renderError("""<p>{{ "greeting" | t(name = "Ann") }}</p>""", tag = "pt-BR")

        assertEquals(
            "Filter 't' failed: missing parameter 'nome' for translation 'greeting' in locale 'pt' " +
                "at memory:layouts/main.html:1:20",
            exception.message,
        )
    }

    @Test
    fun `missing parameter is printed as a placeholder without strict mode`() {
        assertEquals("<p>Hello {name}!</p>", render("""<p>{{ "greeting" | t }}</p>"""))
        assertEquals("<p>Hello {name}!</p>", render("""<p>{{ "greeting" | t(nick = "Ann") }}</p>"""))
    }

    @Test
    fun `null argument is not a missing parameter in strict mode`() {
        assertEquals(
            "<p>Hello !</p>",
            render("""<p>{{ "greeting" | t(name = nick) }}</p>""", mapOf("nick" to null), strict = true)
        )
    }

    // --- invalid calls --------------------------------------------------------------------------

    @Test
    fun `positional arguments fail when the view is loaded`() {
        val exception = renderError("""<p>{{ "greeting" | t("Ann") }}</p>""", strict = false)

        assertEquals(
            "Filter 't': too many arguments: expected at most 0, got 1 at memory:layouts/main.html:1:20",
            exception.message,
        )
    }

    @Test
    fun `key with a segment starting with a dollar sign fails even without strict mode`() {
        val exception = renderError("""<p>{{ "cart.${'$'}title" | t }}</p>""", strict = false)

        assertEquals(
            "Filter 't' failed: translation key 'cart.\$title' is invalid: segments starting with '\$' are reserved " +
                "at memory:layouts/main.html:1:23",
            exception.message,
        )
    }

    @Test
    fun `key starting with a dollar sign fails`() {
        val exception = renderError("""<p>{{ "${'$'}greeting" | t }}</p>""", strict = false)

        assertEquals(
            "Filter 't' failed: translation key '\$greeting' is invalid: segments starting with '\$' are reserved " +
                "at memory:layouts/main.html:1:21",
            exception.message,
        )
    }
}
