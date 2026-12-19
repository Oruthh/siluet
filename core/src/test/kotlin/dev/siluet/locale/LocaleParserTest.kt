package dev.siluet.locale

import dev.siluet.exception.SiluetException
import dev.siluet.exception.SiluetLocaleException
import org.junit.jupiter.api.Test
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs

/**
 * Locale files are flattened into `a.b.c` keys. Values must be text or nested objects; `null`, arrays, a root that is not
 * an object, keys that collide after flattening, key segments starting with `$` and invalid `{name}` parameters are
 * reported as [SiluetLocaleException] with the key (`null` for the root) and the source name.
 */
class LocaleParserTest {

    private val source = "memory:locales/en.json"

    private fun parse(content: String): Map<String, String> =
        LocaleParser(emptySet()).parse(content = content, sourceName = source, locale = Locale.ENGLISH)
            .mapValues { (_, message) -> message.toSource() }

    /** Writes a parsed text message back in the locale file syntax, so tests can compare plain strings. */
    private fun TranslationMessage.toSource(): String = when (this) {
        is TranslationMessage.Pattern -> parts.toSource()
        else -> error("Plural messages are tested in LocaleParserPluralTest")
    }

    private fun List<TranslationMessagePart>.toSource(): String = joinToString("") { part ->
        when (part) {
            is TranslationMessagePart.Text -> part.text.replace("\\", "\\\\").replace("{", "\\{").replace("}", "\\}")
            is TranslationMessagePart.Placeholder -> "{${part.name}}"
            is TranslationMessagePart.Tag -> "{#${part.tagName}${part.parameter?.let { " $it" }.orEmpty()}}${part.parts.toSource()}{/${part.tagName}}"
        }
    }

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

    // --- parameters ------------------------------------------------------------------------------

    @Test
    fun `placeholders are parsed`() {
        assertEquals(mapOf("a" to "Hello {name}, {count} items"), parse("""{ "a": "Hello {name}, {count} items" }"""))
    }

    @Test
    fun `spaces inside placeholders are dropped`() {
        assertEquals(mapOf("a" to "{name} and {shop}"), parse("""{ "a": "{ name } and {  shop  }" }"""))
    }

    @Test
    fun `escaped braces and backslashes are text`() {
        assertEquals(
            mapOf("a" to "\\{name\\} \\\\{dir}"),
            parse("""{ "a": "\\{name\\} \\\\{dir}" }""")
        )
    }

    @Test
    fun `other backslashes stay as they are`() {
        assertEquals(mapOf("a" to "C:\\\\Users"), parse("""{ "a": "C:\\Users" }"""))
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

    // --- reserved keys ---------------------------------------------------------------------------

    @Test
    fun `key starting with a dollar sign is reported`() {
        assertError(
            """{ "${'$'}title": "Cart" }""",
            "Translation key '\$title' is invalid: segments starting with '\$' are reserved",
            key = "\$title"
        )
    }

    @Test
    fun `nested key starting with a dollar sign is reported with the full key`() {
        assertError(
            """{ "cart": { "${'$'}title": "Cart" } }""",
            "Translation key 'cart.\$title' is invalid: segments starting with '\$' are reserved",
            key = "cart.\$title"
        )
    }

    @Test
    fun `object under a key starting with a dollar sign is reported`() {
        assertError(
            """{ "${'$'}cart": { "title": "Cart" } }""",
            "Translation key '\$cart' is invalid: segments starting with '\$' are reserved",
            key = "\$cart"
        )
    }

    @Test
    fun `dotted key with a segment starting with a dollar sign is reported`() {
        assertError(
            """{ "cart.${'$'}title": "Cart" }""",
            "Translation key 'cart.\$title' is invalid: segments starting with '\$' are reserved",
            key = "cart.\$title"
        )
    }

    @Test
    fun `dollar sign inside a key segment is allowed`() {
        assertEquals(mapOf("price${'$'}" to "Price", "a.b${'$'}c" to "x"), parse("""{ "price${'$'}": "Price", "a": { "b${'$'}c": "x" } }"""))
    }

    // --- parameter syntax ------------------------------------------------------------------------

    @Test
    fun `unclosed brace is reported with its position`() {
        assertError(
            """{ "greeting": "Hello {name" }""",
            "Translation 'greeting' has invalid syntax: unclosed '{' at position 7",
            key = "greeting"
        )
    }

    @Test
    fun `closing brace without an opening one is reported with its position`() {
        assertError(
            """{ "a": { "b": "Hello name}" } }""",
            "Translation 'a.b' has invalid syntax: unexpected '}' at position 11",
            key = "a.b"
        )
    }

    @Test
    fun `empty parameter is reported`() {
        assertError("""{ "a": "Hello {}" }""", "Translation 'a' has invalid syntax: empty parameter at position 7", key = "a")
        assertError("""{ "a": "Hello {  }" }""", "Translation 'a' has invalid syntax: empty parameter at position 7", key = "a")
    }

    @Test
    fun `parameter name that is not an identifier is reported`() {
        assertError(
            """{ "a": "Hi {user.name}" }""",
            "Translation 'a' has invalid syntax: invalid parameter name 'user.name' at position 4",
            key = "a"
        )
        assertError(
            """{ "a": "Hi { first name }" }""",
            "Translation 'a' has invalid syntax: invalid parameter name 'first name' at position 4",
            key = "a"
        )
        assertError(
            """{ "a": "{1st}" }""",
            "Translation 'a' has invalid syntax: invalid parameter name '1st' at position 1",
            key = "a"
        )
        assertError(
            """{ "a": "{_name}" }""",
            "Translation 'a' has invalid syntax: invalid parameter name '_name' at position 1",
            key = "a"
        )
    }

    @Test
    fun `positions count the text after JSON escapes are decoded`() {
        assertError(
            """{ "a": "\"Hi\" {" }""",
            "Translation 'a' has invalid syntax: unclosed '{' at position 6",
            key = "a"
        )
    }

    @Test
    fun `escaped braces are not a syntax error`() {
        parse("""{ "a": "\\{ not a parameter \\}", "b": "only \\}" }""")
    }

    @Test
    fun `syntax is checked for every translation of the file`() {
        assertError(
            """{ "ok": "Hello {name}", "broken": { "title": "{oops" } }""",
            "Translation 'broken.title' has invalid syntax: unclosed '{' at position 1",
            key = "broken.title"
        )
    }
}
