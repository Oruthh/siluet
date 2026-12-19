package dev.siluet.locale

import dev.siluet.exception.SiluetLocaleException
import org.junit.jupiter.api.Test
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/**
 * Select messages in locale files: an object with `$select` is a single translation. Its branches are `$` plus a value
 * (letters, digits, `_` and `-`), `$other` is required, and a branch is text or a nested `$plural` or `$select`
 * object. Mistakes are reported when the file is loaded, with the message key as the exception key and the path to
 * the branch in the message.
 */
class LocaleParserSelectTest {

    private val source = "memory:locales/en.json"

    private fun parse(content: String, tag: String = "en") =
        LocaleParser(emptySet()).parse(content = content, sourceName = source, locale = Locale.forLanguageTag(tag))

    private fun assertError(content: String, message: String, key: String = "user.welcome", tag: String = "en") {
        val exception = assertFailsWith<SiluetLocaleException>("No error for:\n$content") { parse(content, tag) }

        assertEquals("$message in $source", exception.message)
        assertEquals(source, exception.sourceName)
        assertEquals(key, exception.key)
    }

    /** A select message for `user.welcome` with the given members (JSON object body). */
    private fun welcome(members: String) = """{ "user": { "welcome": { $members } } }"""

    private val d = '$'

    // --- valid messages ------------------------------------------------------------------------

    @Test
    fun `select message is one translation`() {
        val translations = parse(
            """{ "user": { "title": "Account", "welcome": { "${d}select": "gender", "${d}male": "Hi", "${d}other": "Hello" } } }"""
        )

        assertEquals(setOf("user.title", "user.welcome"), translations.keys)
    }

    @Test
    fun `branch names can contain letters, digits, underscores and dashes`() {
        parse(
            welcome(
                """"${d}select": "status", "${d}in-progress": "a", "${d}on_hold": "b", "${d}PREMIUM": "c", "${d}v2": "d", "${d}other": "e""""
            )
        )
    }

    @Test
    fun `plural category names are ordinary values in a select`() {
        parse(welcome(""""${d}select": "size", "${d}few": "a", "${d}many": "b", "${d}other": "c""""))
    }

    @Test
    fun `select and plural can be nested in both directions`() {
        parse(
            welcome(
                """
                "${d}select": "gender",
                "${d}female": { "${d}plural": "count", "${d}one": "She invited {count} person", "${d}other": "She invited {count} people" },
                "${d}other": { "${d}plural": "count", "${d}one": "They invited {count} person", "${d}other": "They invited {count} people" }
                """
            )
        )
        parse(
            """
            { "cart": { "items": {
              "${d}plural": "count",
              "${d}one": { "${d}select": "kind", "${d}gift": "1 gift", "${d}other": "1 item" },
              "${d}other": { "${d}select": "kind", "${d}gift": "{count} gifts", "${d}other": "{count} items" }
            } } }
            """
        )
    }

    @Test
    fun `plural nested in a select is checked against the locale of the file`() {
        assertError(
            welcome(""""${d}select": "gender", "${d}other": { "${d}plural": "count", "${d}few": "x", "${d}other": "y" }"""),
            "Plural translation 'user.welcome.\$other' has branch '\$few', which is not a plural category of 'en' " +
                "(use '\$one', '\$other' or an exact number such as '\$0')",
        )
        parse(welcome(""""${d}select": "gender", "${d}other": { "${d}plural": "count", "${d}few": "x", "${d}other": "y" }"""), "pl")
    }

    // --- the parameter -------------------------------------------------------------------------

    @Test
    fun `select parameter must be a name`() {
        assertError(
            welcome(""""${d}select": "user.gender", "${d}other": "x""""),
            "Select translation 'user.welcome' must name its parameter in '\$select', but was 'user.gender'",
        )
        assertError(
            welcome(""""${d}select": "", "${d}other": "x""""),
            "Select translation 'user.welcome' must name its parameter in '\$select', but was ''",
        )
        assertError(
            welcome(""""${d}select": true, "${d}other": "x""""),
            "Select translation 'user.welcome' must name its parameter in '\$select', but was a boolean",
        )
        assertError(
            welcome(""""${d}select": null, "${d}other": "x""""),
            "Select translation 'user.welcome' must name its parameter in '\$select', but was null",
        )
    }

    // --- branches ------------------------------------------------------------------------------

    @Test
    fun `other branch is required`() {
        assertError(
            welcome(""""${d}select": "gender", "${d}male": "Hi""""),
            "Select translation 'user.welcome' must have an '\$other' branch",
        )
    }

    @Test
    fun `branch name with other characters is reported`() {
        assertError(
            welcome(""""${d}select": "gender", "${d}a b": "x", "${d}other": "y""""),
            "Select translation 'user.welcome' has invalid branch '\$a b'",
        )
        assertError(
            welcome(""""${d}select": "gender", "${d}": "x", "${d}other": "y""""),
            "Select translation 'user.welcome' has invalid branch '\$'",
        )
        assertError(
            welcome(""""${d}select": "gender", "${d}a.b": "x", "${d}other": "y""""),
            "Select translation 'user.welcome' has invalid branch '\$a.b'",
        )
    }

    @Test
    fun `plain keys cannot be mixed with branches`() {
        assertError(
            welcome(""""${d}select": "gender", "${d}other": "x", "title": "Hi""""),
            "Select translation 'user.welcome' can only contain '\$select' and branches starting with '\$', but also has 'title'",
        )
    }

    @Test
    fun `plural and select cannot be used in the same object`() {
        assertError(
            welcome(""""${d}select": "gender", "${d}plural": "count", "${d}other": "x""""),
            "Translation 'user.welcome' cannot have both '\$plural' and '\$select'",
        )
    }

    @Test
    fun `branch that is null, an array or a plain object is reported with its path`() {
        assertError(
            welcome(""""${d}select": "gender", "${d}male": null, "${d}other": "x""""),
            "Translation 'user.welcome.\$male' must be text, a \$plural or a \$select object, but was null",
        )
        assertError(
            welcome(""""${d}select": "gender", "${d}other": ["a"]"""),
            "Translation 'user.welcome.\$other' must be text, a \$plural or a \$select object, but was an array",
        )
        assertError(
            welcome(""""${d}select": "gender", "${d}other": { "text": "x" }"""),
            "Translation 'user.welcome.\$other' must be text, a \$plural or a \$select object, " +
                "but was an object without '\$plural' or '\$select'",
        )
    }

    @Test
    fun `syntax error in a branch is reported with its path`() {
        assertError(
            welcome(""""${d}select": "gender", "${d}male": "Hi {name", "${d}other": "x""""),
            "Translation 'user.welcome.\$male' has invalid syntax: unclosed '{' at position 4",
        )
    }

    @Test
    fun `errors in nested messages name the whole path`() {
        assertError(
            welcome(
                """"${d}select": "gender", "${d}other": { "${d}select": "role", "${d}admin": "{x", "${d}other": "y" }"""
            ),
            "Translation 'user.welcome.\$other.\$admin' has invalid syntax: unclosed '{' at position 1",
        )
        assertError(
            welcome(""""${d}select": "gender", "${d}other": { "${d}select": "role", "${d}admin": "y" }"""),
            "Select translation 'user.welcome.\$other' must have an '\$other' branch",
        )
    }

    @Test
    fun `select message colliding with a dotted key is a duplicate`() {
        assertError(
            """{ "user.welcome": "x", "user": { "welcome": { "${d}select": "gender", "${d}other": "y" } } }""",
            "Duplicate translation key 'user.welcome'",
        )
    }
}
