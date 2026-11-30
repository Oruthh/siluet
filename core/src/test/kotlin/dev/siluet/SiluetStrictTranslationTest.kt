package dev.siluet

import dev.siluet.exception.SiluetViewException
import dev.siluet.support.InMemorySiluetAssetLoader
import dev.siluet.theme.SiluetTheme
import org.junit.jupiter.api.Test
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/**
 * Strict mode and the fallback chain: a key missing only in the requested locale falls back without an error,
 * a key missing from every file of the chain (including the default locale) fails the render. The error names
 * the requested locale and the locale files that were searched; for a translated property it also names the
 * property and the JSON file it comes from.
 */
class SiluetStrictTranslationTest {

    /** JSON for a translated property value. */
    private fun translated(key: String): String = """{ "${'$'}t": "$key" }"""

    private val locales = mapOf(
        "locales/en.json" to """{ "cart": { "title": "Cart", "checkout": "Checkout", "empty": "Empty" } }""",
        "locales/pt.json" to """{ "cart": { "title": "Carrinho", "checkout": "Finalizar compra" } }""",
        "locales/pt-BR.json" to """{ "cart": { "checkout": "Fechar pedido" } }""",
    )

    private fun theme(strict: Boolean, assets: Map<String, String>): SiluetTheme =
        Siluet {
            defaultLocale = Locale.ENGLISH
            strictMode = strict
        }.theme {
            assetLoader = InMemorySiluetAssetLoader(locales + assets)
        }

    private fun layoutTheme(strict: Boolean, layout: String): SiluetTheme =
        theme(
            strict,
            mapOf(
                "templates/home.json" to """{ "layout": "main" }""",
                "layouts/main.html" to layout,
            ),
        )

    private fun sectionTheme(strict: Boolean, title: String, label: String = "\"Label\""): SiluetTheme =
        theme(
            strict,
            mapOf(
                "templates/home.json" to """
                    {
                      "layout": "main",
                      "sections": {
                        "hero": {
                          "name": "hero",
                          "properties": { "title": $title },
                          "blocks": {
                            "first": { "name": "item", "properties": { "label": $label } }
                          }
                        }
                      }
                    }
                """.trimIndent(),
                "layouts/main.html" to "@sections()",
                "sections/hero.html" to "<h1>{{ section.properties.title }}</h1>\n" +
                    "@for(block in section.blocks) {<li>{{ block.properties.label }}</li>}",
            ),
        )

    private fun groupTheme(strict: Boolean, title: String): SiluetTheme =
        theme(
            strict,
            mapOf(
                "templates/home.json" to """{ "layout": "main" }""",
                "layouts/main.html" to """<footer>@sections("footer")</footer>""",
                "sections/groups/footer.json" to
                    """{ "sections": { "links": { "name": "links", "properties": { "title": $title } } } }""",
                "sections/links.html" to "<h2>{{ section.properties.title }}</h2>",
            ),
        )

    private fun SiluetTheme.renderIn(tag: String): String = render("home") { locale = Locale.forLanguageTag(tag) }

    // --- strict mode: falling back is not an error ----------------------------------------------

    @Test
    fun `strict t filter falls back from the regional file to the language file`() {
        val theme = layoutTheme(strict = true, """{{ "cart.title" | t }}|{{ "cart.checkout" | t }}""")

        assertEquals("Carrinho|Fechar pedido", theme.renderIn("pt-BR"))
    }

    @Test
    fun `strict t filter falls back to the default locale`() {
        val theme = layoutTheme(strict = true, """{{ "cart.empty" | t }}""")

        assertEquals("Empty", theme.renderIn("pt-BR"))
    }

    @Test
    fun `strict t filter falls back when the requested locale has no file`() {
        val theme = layoutTheme(strict = true, """{{ "cart.title" | t }}|{{ "cart.empty" | t }}""")

        assertEquals("Carrinho|Empty", theme.renderIn("pt-PT"))
    }

    @Test
    fun `strict translated properties fall back along the chain`() {
        val theme = sectionTheme(strict = true, title = translated("cart.title"), label = translated("cart.empty"))

        assertEquals("<h1>Carrinho</h1>\n<li>Empty</li>", theme.renderIn("pt-BR").trim())
    }

    // --- strict mode: missing from the whole chain ----------------------------------------------

    @Test
    fun `strict t filter names the requested locale and the searched files`() {
        val theme = layoutTheme(strict = true, """<a>{{ "cart.total" | t }}</a>""")

        val exception = assertFailsWith<SiluetViewException> { theme.renderIn("pt-BR") }

        assertEquals(
            "Filter 't' failed: missing translation 'cart.total' for locale 'pt-BR' (searched: pt-BR, pt, en) " +
                "at memory:layouts/main.html:1:22",
            exception.message,
        )
        assertEquals(1 to 22, exception.sourceLocation.line to exception.sourceLocation.column)
    }

    @Test
    fun `strict t filter lists only the files that exist`() {
        val theme = layoutTheme(strict = true, """<a>{{ "cart.total" | t }}</a>""")

        val exception = assertFailsWith<SiluetViewException> { theme.renderIn("pt-PT") }

        assertEquals(
            "Filter 't' failed: missing translation 'cart.total' for locale 'pt-PT' (searched: pt, en) " +
                "at memory:layouts/main.html:1:22",
            exception.message,
        )
    }

    @Test
    fun `strict section property names the property and its template`() {
        val theme = sectionTheme(strict = true, title = translated("cart.total"))

        val exception = assertFailsWith<SiluetViewException> { theme.renderIn("pt-BR") }

        assertEquals(
            "Missing translation 'cart.total' for locale 'pt-BR' (searched: pt-BR, pt, en) " +
                "in property 'title' of memory:templates/home.json at memory:sections/hero.html:1:27",
            exception.message,
        )
        assertEquals(1 to 27, exception.sourceLocation.line to exception.sourceLocation.column)
    }

    @Test
    fun `strict block property names the property and its template`() {
        val theme = sectionTheme(strict = true, title = "\"Title\"", label = translated("cart.total"))

        val exception = assertFailsWith<SiluetViewException> { theme.renderIn("pt-BR") }

        assertEquals(
            "Missing translation 'cart.total' for locale 'pt-BR' (searched: pt-BR, pt, en) " +
                "in property 'label' of memory:templates/home.json at memory:sections/hero.html:2:56",
            exception.message,
        )
    }

    @Test
    fun `strict property of a section group names the group file`() {
        val theme = groupTheme(strict = true, title = translated("cart.total"))

        val exception = assertFailsWith<SiluetViewException> { theme.renderIn("pt-BR") }

        assertEquals(
            "Missing translation 'cart.total' for locale 'pt-BR' (searched: pt-BR, pt, en) " +
                "in property 'title' of memory:sections/groups/footer.json at memory:sections/links.html:1:27",
            exception.message,
        )
    }

    // --- without strict mode --------------------------------------------------------------------

    @Test
    fun `key missing from the whole chain prints the key without strict mode`() {
        val theme = layoutTheme(strict = false, """{{ "cart.total" | t }}|{{ "cart.title" | t }}""")

        assertEquals("cart.total|Carrinho", theme.renderIn("pt-BR"))
    }

    @Test
    fun `translated property missing from the whole chain prints the key without strict mode`() {
        val theme = sectionTheme(strict = false, title = translated("cart.total"), label = translated("cart.empty"))

        assertEquals("<h1>cart.total</h1>\n<li>Empty</li>", theme.renderIn("pt-BR").trim())
    }
}
