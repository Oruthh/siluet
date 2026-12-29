package dev.siluet

import dev.siluet.exception.SiluetViewException
import dev.siluet.support.InMemorySiluetAssetLoader
import org.junit.jupiter.api.Test
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

/**
 * The encoding of a print depends on the text right next to it: the attribute name before it, a `$` or `&` in front
 * of it, or an empty value printed earlier in the same URL. None of these may move a value into a place it was not
 * encoded for.
 */
class SiluetPrintBoundaryTest {

    private val script = "javascript:alert(1)"

    private fun render(view: String, vararg model: Pair<String, Any?>): String =
        Siluet { defaultLocale = Locale.ENGLISH }.theme {
            assetLoader = InMemorySiluetAssetLoader(
                mapOf("templates/home.json" to """{ "layout": "main" }""", "layouts/main.html" to view)
            )
        }.render("home", mapOf(*model))

    private fun assertLoadErrors(vararg views: String) = views.forEach { view ->
        assertFailsWith<SiluetViewException>("Expected a load error: $view") { render("@if(false) { $view }") }
    }

    @Test
    fun `attribute right after the opening brace of a block keeps its rules`() {
        val url = """<a @if(c) {href="{{ x }}"} @else {src="{{ x }}"}>a</a>"""
        assertEquals("""<a href="about:invalid#siluet">a</a>""", render(url, "c" to true, "x" to script))
        assertEquals("""<a src="about:invalid#siluet">a</a>""", render(url, "c" to false, "x" to script))
        assertEquals("""<a href="/p">a</a>""", render(url, "c" to true, "x" to "/p"))
        assertEquals(
            """<b onclick="f('\u0027')">a</b>""",
            render("""<b @if(c) {onclick="f('{{ x }}')"}>a</b>""", "c" to true, "x" to "'"),
        )
        assertLoadErrors("""<iframe @if(c) {srcdoc="{{ x }}"}></iframe>""")
    }

    @Test
    fun `attribute right after a directive without a block keeps its rules`() {
        val html = Siluet {
            defaultLocale = Locale.ENGLISH
            directive("track") { apply { _, _, out -> out.append("data-track ") } }
        }.theme {
            assetLoader = InMemorySiluetAssetLoader(
                mapOf(
                    "templates/home.json" to """{ "layout": "main" }""",
                    "layouts/main.html" to """<a class="b" @track()href="{{ x }}">a</a>""",
                )
            )
        }.render("home", mapOf("x" to script))

        assertFalse(html.contains("javascript:"), html)
    }

    @Test
    fun `block glued to an attribute name fails when the view loads`() = assertLoadErrors(
        """<a @if(c) { target="_blank" }href="{{ x }}">a</a>""",
        """<a @for(i in l) { a }style="{{ x }}">a</a>""",
        """<b @if(c) {on}click="f('{{ x }}')">a</b>""",
        """<b on@if(c) {click="f('{{ x }}')"}>a</b>""",
        """<b @if(c){on}@if(c){click="f('{{ x }}')"}>a</b>""",
    )

    @Test
    fun `separated blocks inside a tag keep working`() {
        assertEquals("<input checked>", render("<input@if(c) { checked}>", "c" to true))
        assertEquals(
            """<a class="n" id="q">a</a>""",
            render("""<a @if(c) {href="/"}@else{class="n"} {{ m }}>a</a>""", "c" to false, "m" to mapOf("id" to "q")),
        )
    }

    @Test
    fun `dollar sign before a print in a template literal is text`() {
        assertEquals(
            "<script>var t = `Total: \$12 USD`; var n = \"alert(1)\";</script>",
            render("<script>var t = `Total: \${{ p }} USD`; var n = {{ n }};</script>", "p" to 12, "n" to "alert(1)"),
        )
        assertFalse(render("<script>var t = `\${{ x }}`;</script>", "x" to "{alert(1)}").contains("\${"))
        assertFalse(render("<script>var t = `\${{ e }}{{ x }}`;</script>", "e" to "", "x" to "{alert(1)}").contains("\${"))
    }

    @Test
    fun `print right after an ampersand in an event handler or SVG script fails when the view loads`() = assertLoadErrors(
        """<b onclick="go('/list?a=1&{{ x }}')">a</b>""",
        """<svg><script>var a = '?a=1&{{ x }}';</script></svg>""",
    )

    @Test
    fun `empty value in a path does not turn the next segment into a host`() {
        listOf("", null).forEach { empty ->
            val html = render("""<a href="/{{ a }}/{{ b }}">a</a>""", "a" to empty, "b" to "evil.example")
            assertFalse(html.contains("\"//"), html)
        }
        assertEquals("""<a href="/pl/a">a</a>""", render("""<a href="/{{ a }}/{{ b }}">a</a>""", "a" to "pl", "b" to "a"))
    }

    @Test
    fun `page number below one shows the first page and a huge one shows no items`() {
        val view = "@paginate(l as p by 2, page = n) { @for(i in p.items) { [{{ i }}] } }"
        fun items(page: Int) = Regex("\\[(\\d)]").findAll(render(view, "l" to listOf(1, 2, 3), "n" to page)).map { it.groupValues[1] }.toList()

        assertEquals(listOf("1", "2"), items(0))
        assertEquals(listOf("1", "2"), items(-5))
        assertEquals(listOf("3"), items(2))
        assertEquals(emptyList(), items(1_610_612_737))
    }
}
