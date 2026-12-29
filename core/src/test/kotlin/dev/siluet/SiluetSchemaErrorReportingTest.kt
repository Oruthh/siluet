package dev.siluet

import dev.siluet.exception.SiluetViewException
import dev.siluet.support.InMemorySiluetAssetLoader
import org.junit.jupiter.api.Test
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * The body of `@schema { ... }` is JSON written by the author of a view, so a mistake in it is an error in that view:
 * a [SiluetViewException] that points at the directive, never an exception of the JSON library.
 */
class SiluetSchemaErrorReportingTest {

    private fun render(section: String): String =
        Siluet { defaultLocale = Locale.ENGLISH }.theme {
            assetLoader = InMemorySiluetAssetLoader(
                mapOf(
                    "templates/home.json" to """{ "layout": "main", "sections": { "hero": { "name": "hero" } } }""",
                    "layouts/main.html" to "@sections()",
                    "sections/hero.html" to section,
                )
            )
        }.render("home")

    private fun assertSchemaError(section: String, line: Int, column: Int) {
        val exception = assertFailsWith<SiluetViewException>("Expected an error: $section") { render(section) }

        assertTrue(exception.message.orEmpty().contains("@schema"), "Unexpected message: ${exception.message}")
        assertTrue(exception.sourceLocation.filePath.endsWith("sections/hero.html"), "Unexpected location: ${exception.sourceLocation}")
        assertEquals(line to column, exception.sourceLocation.line to exception.sourceLocation.column)
    }

    @Test
    fun `malformed JSON is reported at the directive`() {
        assertSchemaError("""@schema { "name": }""", line = 1, column = 2)
        assertSchemaError("""@schema { "name" "Hero" }""", line = 1, column = 2)
        assertSchemaError("<h1>Hero</h1>\n  @schema { name }", line = 2, column = 4)
    }

    @Test
    fun `missing name is reported at the directive`() {
        assertSchemaError("@schema {}", line = 1, column = 2)
        assertSchemaError("""<p>a</p>@schema { "description": "A banner" }""", line = 1, column = 10)
    }

    @Test
    fun `value of a wrong type is reported at the directive`() {
        assertSchemaError("""@schema { "name": "Hero", "properties": [] }""", line = 1, column = 2)
        assertSchemaError(
            """@schema { "name": "Hero", "properties": { "a": { "type": "colour", "label": "A" } } }""",
            line = 1,
            column = 2,
        )
    }

    @Test
    fun `valid schema prints nothing`() {
        assertEquals("<h1>Hero</h1>", render("""<h1>Hero</h1>@schema { "name": "Hero" }"""))
    }
}
