package dev.siluet.locale

import dev.siluet.exception.SiluetException
import dev.siluet.exception.SiluetLocaleException
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs

/**
 * Locale files are flattened into `a.b.c` keys. Values must be text or nested objects; `null`, arrays, a root that is not
 * an object and keys that collide after flattening are reported as [SiluetLocaleException] with the key
 * (`null` for the root) and the source name.
 */
class LocaleParserTest {

    private val source = "memory:locales/en.json"

    private fun parse(content: String): Map<String, String> = LocaleParser.parse(content = content, sourceName = source)

    private fun parseError(content: String): SiluetLocaleException =
        assertFailsWith<SiluetLocaleException>("No error for:\n$content") { parse(content) }

    private fun assertError(content: String, message: String, key: String?) {
        val exception = parseError(content)

        assertEquals("$message in $source", exception.message)
        assertEquals(source, exception.sourceName)
        assertEquals(key, exception.key)
    }

    // --- valid files -----------------------------------------------------------------------------

    @Test
    fun `nested objects are flattened`() {
        assertEquals(
            mapOf("nav.home" to "Home", "nav.cart.title" to "Cart", "footer" to "Bye"),
            parse("""{ "nav": { "home": "Home", "cart": { "title": "Cart" } }, "footer": "Bye" }""")
        )
    }

    @Test
    fun `dotted keys are kept as they are`() {
        assertEquals(mapOf("nav.home" to "Home"), parse("""{ "nav.home": "Home" }"""))
    }

    @Test
    fun `empty file gives no translations`() {
        assertEquals(emptyMap(), parse("{}"))
    }

    @Test
    fun `empty nested object gives no translations`() {
        assertEquals(mapOf("b" to "x"), parse("""{ "a": {}, "b": "x" }"""))
    }

    @Test
    fun `empty string is a valid translation`() {
        assertEquals(mapOf("a" to ""), parse("""{ "a": "" }"""))
    }

    @Test
    fun `locale errors belong to the siluet exception hierarchy`() {
        assertIs<SiluetException>(parseError("""{ "a": null }"""))
    }

    // --- invalid values --------------------------------------------------------------------------

    @Test
    fun `null value is reported with its key`() {
        assertError("""{ "nav": { "home": null } }""", "Translation 'nav.home' must be text or a nested object, but was null", key = "nav.home")
    }

    @Test
    fun `null value at the top level is reported with its key`() {
        assertError("""{ "title": null }""", "Translation 'title' must be text or a nested object, but was null", key = "title")
    }

    @Test
    fun `array value is reported with its key`() {
        assertError("""{ "nav": { "items": ["Home", "Cart"] } }""", "Translation 'nav.items' must be text or a nested object, but was an array", key = "nav.items")
    }

    @Test
    fun `empty array is reported as well`() {
        assertError("""{ "items": [] }""", "Translation 'items' must be text or a nested object, but was an array", key = "items")
    }

    // --- invalid root ----------------------------------------------------------------------------

    @Test
    fun `array as the root is reported`() {
        assertError("""["Home"]""", "Locale file must contain a JSON object, but was an array", key = null)
    }

    @Test
    fun `string as the root is reported`() {
        assertError("\"Home\"", "Locale file must contain a JSON object, but was a string", key = null)
    }

    @Test
    fun `null as the root is reported`() {
        assertError("null", "Locale file must contain a JSON object, but was null", key = null)
    }

    // --- colliding keys --------------------------------------------------------------------------

    @Test
    fun `dotted key followed by the same nested key is reported`() {
        assertError("""{ "a.b": "x", "a": { "b": "y" } }""", "Duplicate translation key 'a.b'", key = "a.b")
    }

    @Test
    fun `nested key followed by the same dotted key is reported`() {
        assertError("""{ "a": { "b": "y" }, "a.b": "x" }""", "Duplicate translation key 'a.b'", key = "a.b")
    }

    @Test
    fun `deeply nested collision is reported with the full key`() {
        assertError(
            """{ "shop": { "cart.items": "x", "cart": { "items": "y" } } }""",
            "Duplicate translation key 'shop.cart.items'",
            key = "shop.cart.items"
        )
    }

    @Test
    fun `same last segment under different parents is not a collision`() {
        assertEquals(
            mapOf("nav.title" to "Nav", "footer.title" to "Footer"),
            parse("""{ "nav": { "title": "Nav" }, "footer": { "title": "Footer" } }""")
        )
    }
}
