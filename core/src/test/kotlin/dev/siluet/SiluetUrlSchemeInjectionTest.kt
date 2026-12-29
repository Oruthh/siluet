package dev.siluet

import dev.siluet.exception.SiluetViewException
import dev.siluet.support.InMemorySiluetAssetLoader
import org.junit.jupiter.api.Test
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * When a URL attribute starts with a literal scheme that is not allowed (`javascript:`, `data:`, `vbscript:`…), a
 * value printed later in that URL is in the opaque part of a scheme the browser decodes before running, so
 * percent-encoding it does not make it safe. Such a print fails when the view loads. The scheme check used to run
 * only for a value at the very start of the URL; here the author wrote the scheme, so the check has to look at the
 * literal scheme in front of the print too. A literal allowed scheme (`https`, `mailto`, `tel`, `sms`) keeps working.
 */
class SiluetUrlSchemeInjectionTest {

    private fun render(layout: String, model: Map<String, Any?> = emptyMap()): String =
        Siluet { defaultLocale = Locale.ENGLISH }.theme {
            assetLoader = InMemorySiluetAssetLoader(
                mapOf("templates/home.json" to """{ "layout": "main" }""", "layouts/main.html" to layout)
            )
        }.render("home", model)

    private fun assertLoadError(view: String, model: Map<String, Any?>) {
        val exception = assertFailsWith<SiluetViewException> { render(view, model) }
        assertTrue(exception.message.orEmpty().contains("scheme"), "Unexpected message: ${exception.message}")
    }

    @Test
    fun `a print inside a literal javascript URL fails when the view loads`() {
        assertLoadError("<a href=\"javascript:show({{ x }})\">x</a>", mapOf("x" to "alert(1)"))
        assertLoadError("<a href=\"javascript:open_('{{ x }}')\">x</a>", mapOf("x" to "');alert(1);('"))
        assertLoadError("<a href=\"javascript:void(0)//{{ x }}\">x</a>", mapOf("x" to "\nalert(1)"))
        assertLoadError("<iframe src=\"javascript:top.f('{{ x }}')\"></iframe>", mapOf("x" to "'+alert(1)+'"))
        assertLoadError("<form action=\"javascript:f('{{ x }}')\"><button>go</button></form>", mapOf("x" to "'+alert(1)+'"))
    }

    @Test
    fun `a print inside a literal data URL fails when the view loads`() {
        assertLoadError("<a href=\"data:text/html,{{ x }}\">x</a>", mapOf("x" to "<script>alert(1)</script>"))
    }

    @Test
    fun `a print inside a literal allowed scheme keeps working`() {
        assertEquals(
            "<a href=\"https://shop.example/products/shoes\">x</a>",
            render("<a href=\"https://shop.example/products/{{ p }}\">x</a>", mapOf("p" to "shoes")),
        )
        assertEquals(
            "<a href=\"mailto:team@example.com?subject=Order%20123\">x</a>",
            render("<a href=\"mailto:team@example.com?subject={{ s }}\">x</a>", mapOf("s" to "Order 123")),
        )
    }
}
