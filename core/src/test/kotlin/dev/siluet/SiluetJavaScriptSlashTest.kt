package dev.siluet

import dev.siluet.exception.SiluetViewException
import dev.siluet.support.InMemorySiluetAssetLoader
import org.junit.jupiter.api.Test
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/**
 * A `/` in JavaScript is a division or the start of a regular expression, depending on the code before it. Reading it
 * the wrong way moves the quotes that follow, so a print inside a string would be written as code. Where the code
 * before the `/` decides, the print is encoded for the string; where it does not, the view fails to load.
 */
class SiluetJavaScriptSlashTest {

    private val payload = "+alert(1)+"

    private fun render(view: String): String =
        Siluet { defaultLocale = Locale.ENGLISH }.theme {
            assetLoader = InMemorySiluetAssetLoader(
                mapOf("templates/home.json" to """{ "layout": "main" }""", "layouts/main.html" to view)
            )
        }.render("home", mapOf("x" to payload, "y" to "abc"))

    /** Every `{{ x }}` of [codes] is inside a string, so the payload is printed without quotes of its own. */
    private fun assertPrintedInString(vararg codes: String) = codes.forEach { code ->
        assertEquals("<script>${code.replace("{{ x }}", payload)}</script>", render("<script>$code</script>"))
    }

    private fun assertLoadErrors(vararg codes: String) = codes.forEach { code ->
        assertFailsWith<SiluetViewException>("Expected a load error: $code") {
            render("@if(false) { <script>$code</script> }")
        }
    }

    @Test
    fun `regular expression after a for await head`() = assertPrintedInString(
        """async function f() { for await (const a of b) /["]/.test("{{ x }}") }""",
    )

    @Test
    fun `parentheses after a name that only looks like a keyword are a value`() = assertPrintedInString(
        """var o = { if: (h) / 2, s: "/" + "{{ x }}" };""",
        """var o = { while: (h) / 2, s: "/" + "{{ x }}" };""",
        """var n = a.if(b) / 2, s = "/" + "{{ x }}";""",
        """class A { #if(a) {} m() { return this.#if(1) / 2 + "/" + "{{ x }}" } }""",
    )

    @Test
    fun `division after a number that ends with a dot`() = assertPrintedInString(
        """var n = 1. / 2, s = "/" + "{{ x }}";""",
        """var n = 1./2, s = "/" + "{{ x }}";""",
    )

    @Test
    fun `regular expression after a spread`() = assertPrintedInString(
        """f(.../["]/.exec("{{ x }}"));""",
        """f(...typeof /["]/.exec("{{ x }}"));""",
    )

    @Test
    fun `separate signs are not an increment`() = assertPrintedInString(
        """var n = 1 + +/["]/.test("{{ x }}");""",
        """var n = 1 - -/["]/.test("{{ x }}");""",
    )

    @Test
    fun `sign after a print is not an increment`() {
        assertEquals(
            """<script>var s = "" + "abc" + /["]/.test("$payload");</script>""",
            render("""<script>var s = "" + {{ y }} + /["]/.test("{{ x }}");</script>"""),
        )
    }

    @Test
    fun `increment before and after a value`() = assertPrintedInString(
        """++/["]/["{{ x }}"];""",
        """var n = i++ / 2, s = "/" + "{{ x }}";""",
        "a\n++/[\"]/[\"{{ x }}\"];",
    )

    @Test
    fun `regular expression after other keywords`() = assertPrintedInString(
        "do { break\n/[\"]/.test(\"{{ x }}\") } while (0);",
        "while (a) { continue\n/[\"]/.test(\"{{ x }}\") }",
        "debugger\n/[\"]/.test(\"{{ x }}\");",
        """class B extends /["]/["{{ x }}"] {}""",
        """export default /["]/.test("{{ x }}");""",
    )

    @Test
    fun `division after a name with characters outside ASCII`() = assertPrintedInString(
        "var n = a\u0301 / 2, s = \"/\" + \"{{ x }}\";",
        "var n = \uD835\uDCB3 / 2, s = \"/\" + \"{{ x }}\";",
        "var n = a\uFEFF/ 2, s = \"/\" + \"{{ x }}\";",
    )

    @Test
    fun `print after an undecidable slash fails when the view loads`() = assertLoadErrors(
        """var n = {} / 2, s = "/" + "{{ x }}";""",
        """var n = function() {} / 2, s = "/" + "{{ x }}";""",
        "if (a) {}\n/[\"]/.test(\"{{ x }}\");",
        """var n = of / 2, s = "/" + "{{ x }}";""",
        """var n = await / 2, s = "/" + "{{ x }}";""",
        """var n = yield / 2, s = "/" + "{{ x }}";""",
        "var n = a. return / 2, s = \"/\" + \"{{ x }}\";",
        "let a\n/[\"]/.test(\"{{ x }}\");",
        "var n = 1. in /[\"]/.exec(\"{{ x }}\");",
        "1.\nif (a) /[\"]/.test(\"{{ x }}\");",
        "var n = \\u0061 / 2, s = \"/\" + \"{{ x }}\";",
        "f({} / {{ x }});",
    )

    @Test
    fun `print after a legacy comment fails when the view loads`() {
        assertLoadErrors("\n--> \"\nvar a = \"{{ x }}\";", "/*\n*/ --> \"\nvar a = \"{{ x }}\";", "#! \"\nvar a = \"{{ x }}\";")
        assertFailsWith<SiluetViewException> { render("<a onclick='1 <!-- \"\nvar a = \"{{ x }}\"'>x</a>") }
    }

    @Test
    fun `undecidable slash is allowed when nothing is printed after it`() = assertPrintedInString(
        """var s = "{{ x }}"; var n = {} / 2;""",
        "var s = \"{{ x }}\"; if (a) {}\n/[\"]/.test(b);",
    )

    @Test
    fun `division on the next line after parentheses or brackets`() = assertPrintedInString(
        "var n = f(1)\n    / 2, s = \"/\" + \"{{ x }}\";",
        "var n = a[1]\n    / 2, s = \"/\" + \"{{ x }}\";",
    )

    @Test
    fun `division of printed values`() {
        assertEquals("<script>var n = \"abc\" / \"abc\";</script>", render("<script>var n = {{ y }} / {{ y }};</script>"))
        assertEquals("<script>var n = \"abc\"\n    / \"abc\";</script>", render("<script>var n = {{ y }}\n    / {{ y }};</script>"))
    }

    @Test
    fun `semicolon or parentheses make the slash decidable`() = assertPrintedInString(
        """var n = ({}) / 2, s = "/" + "{{ x }}";""",
        """if (a) {}; /["]/.test("{{ x }}");""",
        """var n = (await) / 2, s = "/" + "{{ x }}";""",
    )

    @Test
    fun `comments after a block and a decrement in a condition keep working`() = assertPrintedInString(
        "if (a) {} // it's fine\nvar s = \"{{ x }}\";",
        "if (a) {} /* it's fine */ var s = \"{{ x }}\";",
        """while (n --> 0) f("{{ x }}");""",
        """var s = `${'$'}{ { a: 1 }.a }/` + "{{ x }}";""",
    )
}
