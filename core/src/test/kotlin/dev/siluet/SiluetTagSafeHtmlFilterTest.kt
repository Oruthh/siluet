package dev.siluet

import dev.siluet.support.InMemorySiluetAssetLoader
import dev.siluet.exception.SiluetViewException
import org.junit.jupiter.api.Test
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * Inside a tag a print renders attributes: names from text, `name="value"` pairs from a map, and `rawHTML` as it is,
 * which the author opts into. The `json` and `t` filters also return `SafeHTML`, so their output is printed in the
 * tag without the attribute-name validation that plain text goes through, which turns attacker data into attributes
 * and handlers. Like `json` in a JavaScript string, `json` and `t` in a tag fail when the view loads; `rawHTML`, a
 * map and text keep working.
 */
class SiluetTagSafeHtmlFilterTest {

    private fun render(layout: String, model: Map<String, Any?> = emptyMap()): String =
        Siluet { defaultLocale = Locale.ENGLISH }.theme {
            assetLoader = InMemorySiluetAssetLoader(
                mapOf(
                    "locales/en.json" to """{ "attrs": "data-id" }""",
                    "templates/home.json" to """{ "layout": "main" }""",
                    "layouts/main.html" to layout,
                )
            )
        }.render("home", model)

    @Test
    fun `json inside a tag fails when the view loads`() {
        val exception = assertFailsWith<SiluetViewException> { render("@if(false) { <button {{ x | json }}>x</button> }") }
        assertTrue(exception.message.orEmpty().contains("'json'"), "Unexpected message: ${exception.message}")
    }

    @Test
    fun `translation inside a tag fails when the view loads`() {
        assertFailsWith<SiluetViewException> { render("""@if(false) { <button {{ "attrs" | t }}>x</button> }""") }
    }

    @Test
    fun `rawHTML inside a tag keeps working`() {
        assertEquals(
            """<button data-id="1" aria-label="Save">x</button>""",
            render("<button {{ a | rawHTML }}>x</button>", mapOf("a" to """data-id="1" aria-label="Save"""")),
        )
    }

    @Test
    fun `a map and text inside a tag keep working`() {
        assertEquals(
            """<button type="submit">x</button>""",
            render("<button {{ a }}>x</button>", mapOf("a" to linkedMapOf("type" to "submit"))),
        )
        assertEquals("<button disabled>x</button>", render("<button {{ a }}>x</button>", mapOf("a" to "disabled")))
    }
}
