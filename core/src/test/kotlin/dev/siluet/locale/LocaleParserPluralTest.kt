package dev.siluet.locale

import dev.siluet.exception.SiluetLocaleException
import org.junit.jupiter.api.Test
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/**
 * Plural messages in locale files: an object with `$plural` is a single translation. Its branches are CLDR categories
 * of the file's locale (`$one`, `$few`, ...) or exact numbers (`$0`, `$1`, ...), `$other` is required, and a branch
 * is text or a nested `$plural` or `$select` object. Mistakes are reported when the file is loaded, with the message key as the
 * exception key and the path to the branch in the message.
 */
class LocaleParserPluralTest {

    private val source = "memory:locales/en.json"

    private fun parse(content: String, tag: String = "en") =
        LocaleParser(emptySet()).parse(content = content, sourceName = source, locale = Locale.forLanguageTag(tag))

    private fun assertError(content: String, message: String, key: String = "cart.items", tag: String = "en") {
        val exception = assertFailsWith<SiluetLocaleException>("No error for:\n$content") { parse(content, tag) }

        assertEquals("$message in $source", exception.message)
        assertEquals(source, exception.sourceName)
        assertEquals(key, exception.key)
    }

    /** A plural message for `cart.items` with the given members (JSON object body). */
    private fun cartItems(members: String) = """{ "cart": { "items": { $members } } }"""

    private val d = '$'

    // --- valid messages ------------------------------------------------------------------------

    @Test
    fun `plural message is one translation`() {
        val translations = parse(cartItems(""""${d}plural": "count", "${d}one": "{count} item", "${d}other": "{count} items""""))

        assertEquals(setOf("cart.items"), translations.keys)
    }

    @Test
    fun `plural message can sit next to plain translations`() {
        val translations = parse(
            """{ "cart": { "title": "Cart", "items": { "${d}plural": "count", "${d}other": "{count} items" } } }"""
        )

        assertEquals(setOf("cart.title", "cart.items"), translations.keys)
    }

    @Test
    fun `exact branches are allowed in every locale`() {
        parse(cartItems(""""${d}plural": "count", "${d}0": "Empty", "${d}1": "One", "${d}12": "A dozen", "${d}other": "{count}""""), "ja")
    }

    @Test
    fun `every category of the locale can be used`() {
        parse(
            cartItems(
                """"${d}plural": "n", "${d}zero": "0", "${d}one": "1", "${d}two": "2", "${d}few": "3", "${d}many": "11", "${d}other": "x""""
            ),
            "ar"
        )
        parse(cartItems(""""${d}plural": "n", "${d}one": "1", "${d}few": "2", "${d}many": "5", "${d}other": "x""""), "pl")
    }

    @Test
    fun `plural messages can be nested`() {
        parse(
            cartItems(
                """
                "${d}plural": "files",
                "${d}one": { "${d}plural": "folders", "${d}one": "1 file in 1 folder", "${d}other": "1 file in {folders} folders" },
                "${d}other": { "${d}plural": "folders", "${d}one": "{files} files in 1 folder", "${d}other": "{files} files" }
                """
            )
        )
    }

    @Test
    fun `numbers and booleans are accepted as branch text`() {
        parse(cartItems(""""${d}plural": "count", "${d}one": 1, "${d}other": true"""))
    }

    // --- the parameter -------------------------------------------------------------------------

    @Test
    fun `plural parameter must be a name`() {
        assertError(
            cartItems(""""${d}plural": "user.count", "${d}other": "x""""),
            "Plural translation 'cart.items' must name its parameter in '\$plural', but was 'user.count'",
        )
        assertError(
            cartItems(""""${d}plural": "", "${d}other": "x""""),
            "Plural translation 'cart.items' must name its parameter in '\$plural', but was ''",
        )
        assertError(
            cartItems(""""${d}plural": 5, "${d}other": "x""""),
            "Plural translation 'cart.items' must name its parameter in '\$plural', but was a number",
        )
        assertError(
            cartItems(""""${d}plural": null, "${d}other": "x""""),
            "Plural translation 'cart.items' must name its parameter in '\$plural', but was null",
        )
    }

    // --- branches ------------------------------------------------------------------------------

    @Test
    fun `other branch is required`() {
        assertError(
            cartItems(""""${d}plural": "count", "${d}one": "{count} item""""),
            "Plural translation 'cart.items' must have an '\$other' branch",
        )
    }

    @Test
    fun `category the locale does not use is reported with the categories it does use`() {
        assertError(
            cartItems(""""${d}plural": "count", "${d}one": "1", "${d}few": "2", "${d}other": "x""""),
            "Plural translation 'cart.items' has branch '\$few', which is not a plural category of 'en' (use '\$one', '\$other' or an exact number such as '\$0')",
        )
        assertError(
            cartItems(""""${d}plural": "count", "${d}one": "1", "${d}other": "x""""),
            "Plural translation 'cart.items' has branch '\$one', which is not a plural category of 'ja' (use '\$other' or an exact number such as '\$0')",
            tag = "ja",
        )
    }

    @Test
    fun `categories are checked for the full tag of the file`() {
        parse(cartItems(""""${d}plural": "count", "${d}one": "1", "${d}many": "m", "${d}other": "x""""), "pt-PT")
        parse(cartItems(""""${d}plural": "count", "${d}few": "2", "${d}other": "x""""), "pl-PL")
    }

    @Test
    fun `unknown dollar keys are reported`() {
        assertError(
            cartItems(""""${d}plural": "count", "${d}several": "x", "${d}other": "x""""),
            "Plural translation 'cart.items' has unknown branch '\$several'",
        )
        assertError(
            cartItems(""""${d}plural": "count", "${d}-1": "x", "${d}other": "x""""),
            "Plural translation 'cart.items' has unknown branch '\$-1'",
        )
        assertError(
            cartItems(""""${d}plural": "count", "${d}1.5": "x", "${d}other": "x""""),
            "Plural translation 'cart.items' has unknown branch '\$1.5'",
        )
        assertError(
            cartItems(""""${d}plural": "count", "${d}selected": "x", "${d}other": "x""""),
            "Plural translation 'cart.items' has unknown branch '\$selected'",
        )
    }

    @Test
    fun `plain keys cannot be mixed with branches`() {
        assertError(
            cartItems(""""${d}plural": "count", "${d}other": "x", "title": "Cart""""),
            "Plural translation 'cart.items' can only contain '\$plural' and branches starting with '\$', but also has 'title'",
        )
    }

    @Test
    fun `branch that is null, an array or a plain object is reported with its path`() {
        assertError(
            cartItems(""""${d}plural": "count", "${d}one": null, "${d}other": "x""""),
            "Translation 'cart.items.\$one' must be text, a \$plural or a \$select object, but was null",
        )
        assertError(
            cartItems(""""${d}plural": "count", "${d}other": ["a", "b"]"""),
            "Translation 'cart.items.\$other' must be text, a \$plural or a \$select object, but was an array",
        )
        assertError(
            cartItems(""""${d}plural": "count", "${d}other": { "text": "x" }"""),
            "Translation 'cart.items.\$other' must be text, a \$plural or a \$select object, " +
                "but was an object without '\$plural' or '\$select'",
        )
    }

    @Test
    fun `syntax error in a branch is reported with its path`() {
        assertError(
            cartItems(""""${d}plural": "count", "${d}one": "{count item", "${d}other": "x""""),
            "Translation 'cart.items.\$one' has invalid syntax: unclosed '{' at position 1",
        )
    }

    @Test
    fun `errors in nested messages name the whole path`() {
        assertError(
            cartItems(
                """"${d}plural": "files", "${d}other": { "${d}plural": "folders", "${d}one": "{x", "${d}other": "y" }"""
            ),
            "Translation 'cart.items.\$other.\$one' has invalid syntax: unclosed '{' at position 1",
        )
        assertError(
            cartItems(""""${d}plural": "files", "${d}other": { "${d}plural": "folders", "${d}one": "y" }"""),
            "Plural translation 'cart.items.\$other' must have an '\$other' branch",
        )
    }

    @Test
    fun `plural message colliding with a dotted key is a duplicate`() {
        assertError(
            """{ "cart.items": "x", "cart": { "items": { "${d}plural": "count", "${d}other": "y" } } }""",
            "Duplicate translation key 'cart.items'",
        )
    }
}
