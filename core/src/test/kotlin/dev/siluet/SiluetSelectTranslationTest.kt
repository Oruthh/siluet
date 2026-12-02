package dev.siluet

import dev.siluet.exception.SiluetViewException
import dev.siluet.html.asSafeHTML
import dev.siluet.support.InMemorySiluetAssetLoader
import dev.siluet.theme.SiluetTheme
import org.junit.jupiter.api.Test
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/**
 * Select translations: a translation can be an object with `$select` naming a parameter. The branch is `$` plus the
 * value of the parameter, compared case-sensitively: text as it is, an enum by its name, a boolean as `true` or
 * `false`. `null` or a value without a branch chooses `$other`. A missing parameter fails in strict mode and chooses
 * `$other` without it; a value of another type always fails. Branches are ordinary translations and can nest
 * `$plural` and `$select` objects.
 */
class SiluetSelectTranslationTest {

    private companion object {
        const val D = '$'
    }

    enum class Plan { FREE, PREMIUM }

    private val locales = mapOf(
        "locales/en.json" to """
            {
              "user": {
                "welcome": {
                  "${D}select": "gender",
                  "${D}male": "Welcome {name}, he is logged in",
                  "${D}female": "Welcome {name}, she is logged in",
                  "${D}other": "Welcome {name}, they are logged in"
                }
              },
              "plan": { "${D}select": "plan", "${D}PREMIUM": "Premium", "${D}other": "Basic" },
              "status": { "${D}select": "status", "${D}in-progress": "Working", "${D}other": "Idle" },
              "flag": { "${D}select": "on", "${D}true": "On", "${D}false": "Off", "${D}other": "Unknown" },
              "terms": { "${D}select": "kind", "${D}shop": "Accept {link} & <rules>", "${D}other": "Accept" },
              "cart": {
                "${D}plural": "count",
                "${D}one": { "${D}select": "kind", "${D}gift": "1 gift", "${D}other": "1 item" },
                "${D}other": { "${D}select": "kind", "${D}gift": "{count} gifts", "${D}other": "{count} items" }
              }
            }
        """.trimIndent(),
        "locales/pl.json" to """
            {
              "invited": {
                "${D}select": "gender",
                "${D}female": {
                  "${D}plural": "count",
                  "${D}one": "Zaprosiła {count} osobę",
                  "${D}few": "Zaprosiła {count} osoby",
                  "${D}many": "Zaprosiła {count} osób",
                  "${D}other": "Zaprosiła {count} osoby"
                },
                "${D}other": {
                  "${D}plural": "count",
                  "${D}one": "Zaprosił {count} osobę",
                  "${D}few": "Zaprosił {count} osoby",
                  "${D}many": "Zaprosił {count} osób",
                  "${D}other": "Zaprosił {count} osoby"
                }
              }
            }
        """.trimIndent(),
    )

    private fun theme(layout: String, strict: Boolean = false, extra: Map<String, String> = emptyMap()): SiluetTheme =
        Siluet {
            defaultLocale = Locale.ENGLISH
            strictMode = strict
        }.theme {
            assetLoader = InMemorySiluetAssetLoader(
                locales + mapOf(
                    "templates/home.json" to """{ "layout": "main" }""",
                    "layouts/main.html" to layout,
                ) + extra
            )
        }

    private fun render(layout: String, model: Map<String, Any?> = emptyMap(), tag: String = "en", strict: Boolean = false): String =
        theme(layout, strict).render("home", model) { locale = Locale.forLanguageTag(tag) }

    /** Renders `key` with `param = value` for each value and returns the results joined with `|`. */
    private fun each(key: String, param: String, vararg values: Any?, strict: Boolean = false): String =
        values.joinToString("|") { render("""{{ "$key" | t($param = v) }}""", mapOf("v" to it), strict = strict) }

    // --- choosing the branch -------------------------------------------------------------------

    @Test
    fun `text value chooses its branch`() {
        assertEquals(
            "Welcome Ann, she is logged in|Welcome Bob, he is logged in",
            render("""{{ "user.welcome" | t(gender = "female", name = "Ann") }}|{{ "user.welcome" | t(gender = "male", name = "Bob") }}""")
        )
    }

    @Test
    fun `value without a branch chooses other`() {
        assertEquals("Welcome Kim, they are logged in", render("""{{ "user.welcome" | t(gender = "x", name = "Kim") }}"""))
    }

    @Test
    fun `values are compared case-sensitively`() {
        assertEquals("Basic|Premium", each("plan", "plan", "premium", "PREMIUM"))
    }

    @Test
    fun `enum chooses the branch of its name`() {
        assertEquals("Premium|Basic", each("plan", "plan", Plan.PREMIUM, Plan.FREE))
    }

    @Test
    fun `boolean chooses true or false`() {
        assertEquals("On|Off", each("flag", "on", true, false))
    }

    @Test
    fun `branch names can contain dashes`() {
        assertEquals("Working|Idle", each("status", "status", "in-progress", "done"))
    }

    @Test
    fun `null chooses other even in strict mode`() {
        assertEquals("Unknown", each("flag", "on", null, strict = true))
    }

    // --- nesting -------------------------------------------------------------------------------

    @Test
    fun `plural nested in a select uses the rules of the file`() {
        val layout = """{{ "invited" | t(gender = g, count = n) }}"""

        assertEquals(
            "Zaprosiła 1 osobę|Zaprosiła 3 osoby|Zaprosił 5 osób|Zaprosił 22 osoby",
            listOf("female" to 1, "female" to 3, "male" to 5, "x" to 22)
                .joinToString("|") { (g, n) -> render(layout, mapOf("g" to g, "n" to n), tag = "pl") }
        )
    }

    @Test
    fun `select nested in a plural chooses on each level`() {
        val layout = """{{ "cart" | t(count = n, kind = k) }}"""

        assertEquals(
            "1 gift|1 item|3 gifts|3 items",
            listOf(1 to "gift", 1 to "book", 3 to "gift", 3 to "book")
                .joinToString("|") { (n, k) -> render(layout, mapOf("n" to n, "k" to k)) }
        )
    }

    // --- branches ------------------------------------------------------------------------------

    @Test
    fun `branch text and parameters are escaped`() {
        assertEquals(
            "Welcome &lt;b&gt;Ann&lt;/b&gt;, she is logged in",
            render("""{{ "user.welcome" | t(gender = "female", name = "<b>Ann</b>") }}""")
        )
    }

    @Test
    fun `SafeHTML parameter in the chosen branch is inserted as it is`() {
        val model = mapOf("link" to "<a>terms</a>".asSafeHTML())

        assertEquals(
            "Accept <a>terms</a> &amp; &lt;rules&gt;",
            render("""{{ "terms" | t(kind = "shop", link = link) }}""", model)
        )
    }

    // --- missing and invalid values ------------------------------------------------------------

    @Test
    fun `missing select parameter fails in strict mode`() {
        val exception = assertFailsWith<SiluetViewException> { render("""<p>{{ "plan" | t }}</p>""", strict = true) }

        assertEquals(
            "Filter 't' failed: missing parameter 'plan' for translation 'plan' in locale 'en' at memory:layouts/main.html:1:16",
            exception.message,
        )
    }

    @Test
    fun `missing select parameter chooses other without strict mode`() {
        assertEquals("Basic", render("""{{ "plan" | t }}"""))
    }

    @Test
    fun `value of another type fails even without strict mode`() {
        val exception = assertFailsWith<SiluetViewException> { render("""<p>{{ "plan" | t(plan = 1) }}</p>""") }

        assertEquals(
            "Filter 't' failed: parameter 'plan' of translation 'plan' must be text, an enum or a boolean, but was Int " +
                "at memory:layouts/main.html:1:16",
            exception.message,
        )
    }

    @Test
    fun `branches cannot be used as keys`() {
        val exception = assertFailsWith<SiluetViewException> { render("""<p>{{ "plan.${D}PREMIUM" | t }}</p>""") }

        assertEquals(
            "Filter 't' failed: translation key 'plan.\$PREMIUM' is invalid: segments starting with '\$' are reserved " +
                "at memory:layouts/main.html:1:25",
            exception.message,
        )
    }
}
