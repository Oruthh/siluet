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
 * the requested locale and the locale files that were searched.
 */
class SiluetStrictTranslationTest {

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

    // --- without strict mode --------------------------------------------------------------------

    @Test
    fun `key missing from the whole chain prints the key without strict mode`() {
        val theme = layoutTheme(strict = false, """{{ "cart.total" | t }}|{{ "cart.title" | t }}""")

        assertEquals("cart.total|Carrinho", theme.renderIn("pt-BR"))
    }
}
