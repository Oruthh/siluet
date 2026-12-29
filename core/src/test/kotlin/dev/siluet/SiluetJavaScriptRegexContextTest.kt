package dev.siluet

import dev.siluet.exception.SiluetViewException
import dev.siluet.support.InMemorySiluetAssetLoader
import org.junit.jupiter.api.Test
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * A regular expression literal in a `<script>` or an `on*` handler must be recognised as a regular expression even
 * when it follows the `)` that closes the head of an `if`, `for`, `while` or `switch`. In those positions a `/`
 * begins a regular expression, not a division. Treating it as a division makes the scanner read the characters of
 * the regular expression as code, so a quote inside the regular expression opens a string that swallows the author's
 * own quote and leaves a later print in code context, where it is wrapped in quotes and breaks out of the string the
 * browser actually sees.
 */
class SiluetJavaScriptRegexContextTest {

    private fun render(layout: String, model: Map<String, Any?> = emptyMap()): String =
        Siluet { defaultLocale = Locale.ENGLISH }.theme {
            assetLoader = InMemorySiluetAssetLoader(
                mapOf("templates/home.json" to """{ "layout": "main" }""", "layouts/main.html" to layout)
            )
        }.render("home", model)

    private fun assertLoadError(view: String, vararg messageParts: String) {
        val exception = assertFailsWith<SiluetViewException> { render("@if(false) { $view }") }
        messageParts.forEach { assertTrue(exception.message.orEmpty().contains(it), "Unexpected message: ${exception.message}") }
    }

    @Test
    fun `print in a regular expression after a control flow condition fails when the view loads`() {
        listOf(
            "<script>if (ready) /{{ x }}/.test(s)</script>",
            "<script>for (;;) /{{ x }}/.test(s)</script>",
            "<script>while (go) /{{ x }}/.test(s)</script>",
            "<script>switch (k) { default: /{{ x }}/.test(s) }</script>",
            "<a onclick=\"if (ready) /{{ x }}/.test(s)\">x</a>",
        ).forEach { view -> assertLoadError(view, "JavaScript regular expression") }
    }

    @Test
    fun `a quote in a regular expression after a condition does not shift a later string`() {
        val model = mapOf("x" to "+alert(1)+")

        assertEquals(
            "<script>if (a) /[\"]/.test(\"+alert(1)+\")</script>",
            render("<script>if (a) /[\"]/.test(\"{{ x }}\")</script>", model),
        )
        assertEquals(
            "<script>for (var i = 0; i < 1; i++) /[\"]/.test(\"+alert(1)+\")</script>",
            render("<script>for (var i = 0; i < 1; i++) /[\"]/.test(\"{{ x }}\")</script>", model),
        )
        assertEquals(
            "<div onclick='if (a) /[\"]/.test(\"+alert(1)+\")'>x</div>",
            render("<div onclick='if (a) /[\"]/.test(\"{{ x }}\")'>x</div>", model),
        )
    }

    @Test
    fun `a regular expression without a print after a condition still renders`() {
        assertEquals(
            "<script>if (a) /[\"]/.test(s); var t = \"y\";</script>",
            render("<script>if (a) /[\"]/.test(s); var t = {{ v }};</script>", mapOf("v" to "y")),
        )
    }
}
