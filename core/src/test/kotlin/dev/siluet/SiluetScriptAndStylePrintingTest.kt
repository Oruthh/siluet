package dev.siluet

import dev.siluet.exception.SiluetException
import dev.siluet.exception.SiluetViewException
import dev.siluet.html.asSafeHTML
import dev.siluet.support.InMemorySiluetAssetLoader
import org.junit.jupiter.api.Test
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

private class ScriptOpaque

/**
 * Values printed in JavaScript and CSS are encoded for the place they are printed in, because HTML escaping does not
 * protect there:
 * - JavaScript code (`<script>`, `on*` attributes): the value becomes a JavaScript literal, as with `json`;
 * - inside a JavaScript string or template literal: the value is escaped as `\uXXXX`, without adding quotes;
 * - JavaScript comments and regular expressions: the view fails to load;
 * - CSS values (`<style>`, `style`): only colors, numbers with units, names and a few functions are printed,
 *   anything else fails the render;
 * - inside a CSS string: the value is escaped as `\HEX `;
 * - CSS comments and `url()`: the view fails to load;
 * - `srcdoc`: the view fails to load.
 *
 * `rawHTML` prints a value as it is in JavaScript code and strings, CSS values and strings and `srcdoc`.
 */
class SiluetScriptAndStylePrintingTest {

    private fun render(layout: String, model: Map<String, Any?> = emptyMap()): String =
        Siluet { defaultLocale = Locale.ENGLISH }.theme {
            assetLoader = InMemorySiluetAssetLoader(
                mapOf("templates/home.json" to """{ "layout": "main" }""", "layouts/main.html" to layout)
            )
        }.render("home", model)

    private fun loadError(layout: String, model: Map<String, Any?> = attack): SiluetViewException =
        assertFailsWith<SiluetViewException> { render(layout, model) }

    private fun renderError(layout: String, model: Map<String, Any?>): SiluetException =
        assertFailsWith<SiluetException> { render(layout, model) }

    private fun SiluetException.assertMessageContains(vararg parts: String) {
        parts.forEach { assertTrue(message.orEmpty().contains(it), "Unexpected message: $message") }
    }

    /** The error points at the first <span v-pre>`{{`</span> of [view]. */
    private fun SiluetViewException.assertAtFirstPrint(view: String) {
        val index = view.indexOf("{{")
        val line = view.substring(0, index).count { it == '\n' } + 1
        val column = index - (view.lastIndexOf('\n', index - 1) + 1) + 1
        assertEquals(line to column, sourceLocation.line to sourceLocation.column, "Unexpected location: $message")
    }

    /** The error points at the expression of the first print of [view], right after <span v-pre>`{{ `</span>. */
    private fun SiluetViewException.assertAtFirstExpression(view: String) {
        val index = view.indexOf("{{ ") + 3
        val column = index - (view.lastIndexOf('\n', index - 1) + 1) + 1
        assertEquals(1 to column, sourceLocation.line to sourceLocation.column, "Unexpected location: $message")
    }

    /** The view fails when it loads, even though the print is in a branch that never runs; the lexer points at <span v-pre>`{{`</span>. */
    private fun assertLoadError(view: String, vararg messageParts: String) {
        val wrapped = "@if(false) { $view }"
        val exception = loadError(wrapped)
        exception.assertMessageContains(*messageParts)
        exception.assertAtFirstPrint(wrapped)
    }

    /** Like [assertLoadError], for checks of the view validator, which point at the printed expression. */
    private fun assertValidationError(view: String, vararg messageParts: String) {
        val wrapped = "@if(false) { $view }"
        val exception = loadError(wrapped)
        exception.assertMessageContains(*messageParts)
        exception.assertAtFirstExpression(wrapped)
    }

    private val attack = mapOf(
        "x" to "y",
        "q" to "');alert(1)//",
        "c" to "#fff",
    )

    // ============================================================================================
    // JavaScript code: values are printed as JavaScript literals
    // ============================================================================================

    @Test
    fun `string in script code is printed as an escaped string literal`() {
        assertEquals(
            "<script>var a = \"\\u003C/script\\u003E\\u003Cscript\\u003Ealert(1)//\";</script>",
            render("<script>var a = {{ x }};</script>", mapOf("x" to "</script><script>alert(1)//")),
        )
    }

    @Test
    fun `print without quotes cannot add code`() {
        assertEquals(
            "<script>var id = \"1;alert(1)\";</script>",
            render("<script>var id = {{ id }};</script>", mapOf("id" to "1;alert(1)")),
        )
    }

    @Test
    fun `numbers, booleans, null, lists and maps in script code are JavaScript literals`() {
        val model = mapOf(
            "n" to 5, "d" to 1.5, "b" to true, "z" to null, "l" to listOf(1, "a"), "m" to mapOf("k" to false),
        )

        assertEquals(
            "<script>var n = 5, d = 1.5, b = true, z = null, l = [1,\"a\"], m = {\"k\":false};</script>",
            render("<script>var n = {{ n }}, d = {{ d }}, b = {{ b }}, z = {{ z }}, l = {{ l }}, m = {{ m }};</script>", model),
        )
    }

    @Test
    fun `NaN in script code fails the render`() {
        renderError("<script>var n = {{ n }};</script>", mapOf("n" to Double.NaN)).assertMessageContains("NaN")
    }

    @Test
    fun `object that is not printable is rejected in script code`() {
        renderError("<script>var o = {{ o }};</script>", mapOf("o" to ScriptOpaque())).assertMessageContains("cannot be printed")
    }

    @Test
    fun `SafeHTML in script code is encoded like text`() {
        assertEquals(
            "<script>var a = \"\\u003C/script\\u003E\";</script>",
            render("<script>var a = {{ h }};</script>", mapOf("h" to "</script>".asSafeHTML())),
        )
    }

    @Test
    fun `json filter in script code prints the same literal`() {
        assertEquals(
            "<script>var a = {\"a\":\"\\u003C\"};</script>",
            render("<script>var a = {{ m | json }};</script>", mapOf("m" to mapOf("a" to "<"))),
        )
    }

    @Test
    fun `rawHTML in script code prints the value as it is`() {
        assertEquals("<script>var a = f();</script>", render("<script>var a = {{ c | rawHTML }};</script>", mapOf("c" to "f()")))
    }

    @Test
    fun `type of the script does not matter`() {
        assertEquals(
            "<script type=\"text/plain\">var a = \"y\";</script>",
            render("<script type=\"text/plain\">var a = {{ x }};</script>", attack),
        )
    }

    @Test
    fun `script inside SVG is JavaScript too`() {
        assertEquals(
            "<svg><script>var a = \"\\u003C/script\\u003E\\u0026amp;\";</script></svg>",
            render("<svg><script>var a = {{ x }};</script></svg>", mapOf("x" to "</script>&amp;")),
        )
    }

    // ============================================================================================
    // JavaScript strings and template literals: escaped without quotes
    // ============================================================================================

    @Test
    fun `print inside double quoted strings cannot end them`() {
        assertEquals(
            "<script>var a = \"\\u005C\", b = \";alert(1)//\";</script>",
            render(
                "<script>var a = \"{{ first }}\", b = \"{{ second }}\";</script>",
                mapOf("first" to "\\", "second" to ";alert(1)//"),
            ),
        )
    }

    @Test
    fun `print inside a single quoted string cannot end it`() {
        assertEquals("<script>var a = '\\u0027);alert(1)//';</script>", render("<script>var a = '{{ q }}';</script>", attack))
    }

    @Test
    fun `print inside a template literal cannot start a substitution or end it`() {
        assertEquals(
            "<script>let g = `Hello \\u0024{alert(1)}\\u0060`;</script>",
            render("<script>let g = `Hello {{ name }}`;</script>", mapOf("name" to "\${alert(1)}`")),
        )
    }

    @Test
    fun `print inside a substitution of a template literal is code`() {
        assertEquals("<script>let g = `a\${ \"y\" }b`;</script>", render("<script>let g = `a\${ {{ x }} }b`;</script>", attack))
    }

    @Test
    fun `template literal continues after its substitution`() {
        assertEquals(
            "<script>let g = `a\${ f({ k: \"}\" }) }\\u003C`;</script>",
            render("<script>let g = `a\${ f({ k: \"}\" }) }{{ x }}`;</script>", mapOf("x" to "<")),
        )
    }

    @Test
    fun `escaped quote does not end a string`() {
        assertEquals(
            "<script>var a = \"b\\\"\\u0022\";</script>",
            render("<script>var a = \"b\\\"{{ x }}\";</script>", mapOf("x" to "\"")),
        )
    }

    @Test
    fun `escaped backslash ends a string`() {
        assertEquals(
            "<script>var a = \"b\\\\\"; var c = \"y\";</script>",
            render("<script>var a = \"b\\\\\"; var c = {{ x }};</script>", attack),
        )
    }

    @Test
    fun `null inside a string prints nothing`() {
        assertEquals("<script>var a = \"\";</script>", render("<script>var a = \"{{ z }}\";</script>", mapOf("z" to null)))
    }

    @Test
    fun `JSON-LD with prints inside strings keeps working and is safe`() {
        assertEquals(
            "<script type=\"application/ld+json\">{\"name\": \"\\u0022}\\u003C/script\\u003E\\u003Cscript\\u003Ealert(1)//\"}</script>",
            render(
                "<script type=\"application/ld+json\">{\"name\": \"{{ name }}\"}</script>",
                mapOf("name" to "\"}</script><script>alert(1)//"),
            ),
        )
    }

    @Test
    fun `json filter inside a string fails when the view loads`() {
        assertValidationError("<script>var a = \"{{ x | json }}\";</script>", "'json'", "JavaScript string")
        assertValidationError("<script>var a = '{{ x | json }}';</script>", "'json'", "JavaScript string")
        assertValidationError("<script>var a = `{{ x | json }}`;</script>", "'json'", "JavaScript string")
    }

    @Test
    fun `rawHTML inside a string prints the value as it is`() {
        assertEquals("<script>var a = \"a\\nb\";</script>", render("<script>var a = \"{{ x | rawHTML }}\";</script>", mapOf("x" to "a\\nb")))
    }

    @Test
    fun `string state ends with the script`() {
        assertEquals(
            "<script>var s = \"</script><script>var a = \"y\";</script>",
            render("<script>var s = \"</script><script>var a = {{ x }};</script>", attack),
        )
    }

    // ============================================================================================
    // JavaScript regular expressions and comments: the view fails to load
    // ============================================================================================

    @Test
    fun `print in a regular expression fails when the view loads`() {
        listOf(
            "<script>var r = /a{{ x }}/;</script>",
            "<script>if (/{{ x }}/.test(s)) {}</script>",
            "<script>function f() { return /{{ x }}/; }</script>",
            "<script>var t = typeof /{{ x }}/;</script>",
            "<script>var r = [/{{ x }}/];</script>",
            "<script>var r = a && /[/]{{ x }}/;</script>",
            "<script>var r = /a\\/{{ x }}/;</script>",
        ).forEach { view -> assertLoadError(view, "JavaScript regular expression") }
    }

    @Test
    fun `print in a comment fails when the view loads`() {
        listOf(
            "<script>// {{ x }}\n</script>",
            "<script>/* {{ x }} */</script>",
            "<script>var a = 1; /* a */ // {{ x }}</script>",
            "<script>/* a\n {{ x }} */</script>",
        ).forEach { view -> assertLoadError(view, "JavaScript comment") }
    }

    @Test
    fun `slash after a value is division`() {
        assertEquals(
            "<script>var h = 1 / 2 / 2, w = (h) / 2, v = c[0] / 2, u = 4 / 2, r = returned / 2;</script>",
            render(
                "<script>var h = {{ a }} / {{ b }} / 2, w = (h) / {{ b }}, v = c[0] / {{ b }}, u = 4 / {{ b }}, r = returned / {{ b }};</script>",
                mapOf("a" to 1, "b" to 2),
            ),
        )
    }

    @Test
    fun `code after regular expressions and comments is code again`() {
        assertEquals(
            "<script>var r = /a\\//g, s = /[/]/, t = \"y\"; /* c */ var u = \"y\"; // d\nvar v = \"y\";</script>",
            render("<script>var r = /a\\//g, s = /[/]/, t = {{ x }}; /* c */ var u = {{ x }}; // d\nvar v = {{ x }};</script>", attack),
        )
    }

    @Test
    fun `quotes in regular expressions and comments do not start strings`() {
        assertEquals(
            "<script>var r = /\"/; /* ' */ // `\nvar s = \"y\";</script>",
            render("<script>var r = /\"/; /* ' */ // `\nvar s = {{ x }};</script>", attack),
        )
    }

    @Test
    fun `slash after an increment, a decrement or a property named like a keyword is division`() {
        listOf(
            "<script>var half = i++ / 2; var path = '/' + {{ x }};</script>",
            "<script>var half = i-- / 2; var path = '/' + {{ x }};</script>",
            "<script>var half = r.in / 2; var path = '/' + {{ x }};</script>",
            "<script>var half = r.return / 2; var path = '/' + {{ x }};</script>",
        ).forEach { view ->
            assertEquals(view.replace("{{ x }}", "\"alert(1)\""), render(view, mapOf("x" to "alert(1)")), "Unexpected output of $view")
        }
    }

    @Test
    fun `slash after a keyword still starts a regular expression`() {
        assertLoadError("<script>var a = ++i; function f() { return /{{ x }}/; }</script>", "JavaScript regular expression")
        assertLoadError("<script>var t = typeof /{{ x }}/;</script>", "JavaScript regular expression")
    }

    // ============================================================================================
    // Event handler attributes
    // ============================================================================================

    @Test
    fun `print in event handler code is a literal and the attribute quote is escaped`() {
        assertEquals(
            "<a onclick=\"open(&quot;\\u0027);alert(1)//&quot;)\">x</a>",
            render("<a onclick=\"open({{ q }})\">x</a>", attack),
        )
    }

    @Test
    fun `print in an event handler string cannot end it`() {
        assertEquals("<a onclick=\"open('\\u0027);alert(1)//')\">x</a>", render("<a onclick=\"open('{{ q }}')\">x</a>", attack))
    }

    @Test
    fun `print in a single quoted event handler`() {
        assertEquals("<a onclick='open(\"\\u0027);alert(1)//\")'>x</a>", render("<a onclick='open({{ q }})'>x</a>", attack))
    }

    @Test
    fun `event handler names match in any case and in SVG`() {
        assertEquals("<a ONCLICK=\"f(&quot;y&quot;)\">x</a>", render("<a ONCLICK=\"f({{ x }})\">x</a>", attack))
        assertEquals(
            "<svg><rect onmouseover=\"f(&quot;y&quot;)\"/></svg>",
            render("<svg><rect onmouseover=\"f({{ x }})\"/></svg>", attack),
        )
    }

    @Test
    fun `each event handler starts in code`() {
        assertEquals(
            "<a title=\"'\" onclick=\"'\" onmouseover=\"f(&quot;y&quot;)\">x</a>",
            render("<a title=\"'\" onclick=\"'\" onmouseover=\"f({{ x }})\">x</a>", attack),
        )
    }

    @Test
    fun `comment, regular expression and json inside a string fail in event handlers`() {
        assertLoadError("<a onclick=\"f() // {{ x }}\">x</a>", "JavaScript comment")
        assertLoadError("<a onclick=\"f(/{{ x }}/)\">x</a>", "JavaScript regular expression")
        assertValidationError("<a onclick=\"f('{{ x | json }}')\">x</a>", "'json'", "JavaScript string")
    }

    @Test
    fun `add to cart button from the quick start keeps working`() {
        assertEquals(
            "<button onclick=\"addToCart('p-1')\">x</button>",
            render("<button onclick=\"addToCart('{{ id }}')\">x</button>", mapOf("id" to "p-1")),
        )
    }

    // ============================================================================================
    // Character references next to prints, where the browser decodes them before running the code
    // ============================================================================================

    @Test
    fun `character references and prints in the same event handler fail when the view loads`() {
        assertLoadError("<a onclick=\"f(&quot;{{ x }}&quot;)\">x</a>", "Character references")
        assertLoadError("<a onclick=\"f(&#34;{{ x }}&#34;)\">x</a>", "Character references")
        assertLoadError("<a onclick='f(&apos;{{ x }}&apos;)'>x</a>", "Character references")
    }

    @Test
    fun `character reference after a print in an event handler fails when the view loads`() {
        loadError("@if(false) { <a onclick=\"f({{ x }}) &amp;&amp; g()\">x</a> }").assertMessageContains("Character references")
    }

    @Test
    fun `character references and prints fail in style attributes and in SVG scripts and styles`() {
        assertLoadError("<div style=\"content: &quot;{{ x }}&quot;\"></div>", "Character references")
        assertLoadError("<svg><script>f(&quot;{{ x }}&quot;)</script></svg>", "Character references")
        assertLoadError("<svg><style>.a::after { content: &quot;{{ x }}&quot; }</style></svg>", "Character references")
    }

    @Test
    fun `character references without prints and ampersands that are not references keep working`() {
        assertEquals("<a onclick=\"a &amp;&amp; b()\">x</a>", render("<a onclick=\"a &amp;&amp; b()\">x</a>"))
        assertEquals("<a onclick=\"a && f(&quot;y&quot;)\">x</a>", render("<a onclick=\"a && f({{ x }})\">x</a>", attack))
    }

    @Test
    fun `character references in an HTML script are plain text`() {
        assertEquals("<script>var a = \"&quot;\" + \"y\";</script>", render("<script>var a = \"&quot;\" + {{ x }};</script>", attack))
    }

    // ============================================================================================
    // CSS values
    // ============================================================================================

    private val allowedCssValues = listOf(
        "#fff", "#FFF0", "#ff0000", "#ff000080",
        "red", "transparent", "sans-serif", "Zażółć",
        "12px", "-1.5rem", "+2", ".5em", "50%", "0",
        "rgb(0, 0, 0)", "rgba(0,0,0,0.5)", "hsl(120 50% 50% / 0.5)", "hsla(120, 50%, 50%, 0.5)",
        "var(--brand)", "var(--brand-2, #fff)",
        "1px solid #333", "Open Sans, sans-serif", "bold 12px/1.5 Open Sans",
    )

    private val rejectedCssValues = listOf(
        "red; background: url(//evil.example/x)", "red}", "red{", "a:b", "a&b", "a<b", "</style>",
        "url(x)", "expression(alert(1))", "calc(1px + 2px)", "image-set(x)",
        "\"a\"", "'a'", "a\\62", "!important", "@import",
        "/* x */", "x*", "x /", "/ x", "a//b",
        "rgb(0,0,0", "rgb(0,0,0))", "#ff", "#fffff",
    )

    @Test
    fun `allowed CSS values print as they are in style elements and attributes`() {
        allowedCssValues.forEach { value ->
            val model = mapOf("c" to value)

            assertEquals("<style>.a { color: $value; }</style>", render("<style>.a { color: {{ c }}; }</style>", model))
            assertEquals("<div style=\"color: $value\"></div>", render("<div style=\"color: {{ c }}\"></div>", model))
        }
    }

    @Test
    fun `other CSS values fail the render`() {
        rejectedCssValues.forEach { value ->
            val model = mapOf("c" to value)

            renderError("<style>.a { color: {{ c }}; }</style>", model).assertMessageContains("CSS value")
            renderError("<div style=\"color: {{ c }}\"></div>", model).assertMessageContains("CSS value")
        }
    }

    @Test
    fun `numbers print in CSS`() {
        assertEquals(
            "<section style=\"grid-template-columns: repeat(3, 1fr);\"></section>",
            render("<section style=\"grid-template-columns: repeat({{ n }}, 1fr);\"></section>", mapOf("n" to 3)),
        )
    }

    @Test
    fun `null prints nothing in CSS`() {
        assertEquals("<style>.a { color: ; }</style>", render("<style>.a { color: {{ z }}; }</style>", mapOf("z" to null)))
    }

    @Test
    fun `SafeHTML in CSS is checked like text`() {
        assertEquals("<style>.a { color: red; }</style>", render("<style>.a { color: {{ c }}; }</style>", mapOf("c" to "red".asSafeHTML())))
        renderError("<style>.a { color: {{ c }}; }</style>", mapOf("c" to "red}".asSafeHTML())).assertMessageContains("CSS value")
    }

    @Test
    fun `CSS values in SVG style`() {
        assertEquals("<svg><style>.a { fill: #fff }</style></svg>", render("<svg><style>.a { fill: {{ c }} }</style></svg>", attack))
        renderError("<svg><style>.a { fill: {{ c }} }</style></svg>", mapOf("c" to "red}")).assertMessageContains("CSS value")
    }

    @Test
    fun `json in CSS fails when the view loads`() {
        assertValidationError("<style>.a { color: {{ c | json }} }</style>", "'json'", "CSS")
        assertValidationError("<div style=\"color: {{ c | json }}\"></div>", "'json'", "CSS")
        assertValidationError("<style>.a::after { content: \"{{ c | json }}\" }</style>", "'json'", "CSS")
    }

    @Test
    fun `rawHTML in CSS prints the value as it is`() {
        assertEquals(
            "<style>.a { color: red; background: blue }</style>",
            render("<style>.a { color: {{ c | rawHTML }} }</style>", mapOf("c" to "red; background: blue")),
        )
    }

    // ============================================================================================
    // CSS strings
    // ============================================================================================

    @Test
    fun `print inside a CSS string is escaped`() {
        assertEquals(
            "<style>.a::after { content: \"a\\22 b\\5C c\\3C \\2F style\\3E \\2F \\2A \\27 \\A Łódź\"; }</style>",
            render("<style>.a::after { content: \"{{ x }}\"; }</style>", mapOf("x" to "a\"b\\c</style>/*'\nŁódź")),
        )
    }

    @Test
    fun `print inside a single quoted CSS string in a style attribute cannot end the string or the attribute`() {
        assertEquals(
            "<div style=\"content: '\\22 \\27  onmouseover\\3D alert\\28 1\\29 '\"></div>",
            render("<div style=\"content: '{{ x }}'\"></div>", mapOf("x" to "\"' onmouseover=alert(1)")),
        )
    }

    @Test
    fun `font name in a CSS string`() {
        assertEquals(
            "<style>.a { font-family: \"Open Sans\", sans-serif }</style>",
            render("<style>.a { font-family: \"{{ f }}\", sans-serif }</style>", mapOf("f" to "Open Sans")),
        )
    }

    @Test
    fun `escaped quote does not end a CSS string`() {
        assertEquals(
            "<style>.a::after { content: \"a\\\"\\23 fff\" }</style>",
            render("<style>.a::after { content: \"a\\\"{{ c }}\" }</style>", attack),
        )
    }

    // ============================================================================================
    // CSS comments and url(): the view fails to load
    // ============================================================================================

    @Test
    fun `print in a CSS comment fails when the view loads`() {
        listOf(
            "<style>/* {{ x }} */</style>",
            "<div style=\"/* {{ x }} */\"></div>",
            "<svg><style>/* {{ x }} */</style></svg>",
        ).forEach { view -> assertLoadError(view, "CSS comment") }
    }

    @Test
    fun `print in url fails when the view loads`() {
        listOf(
            "<style>.a { background: url({{ x }}) }</style>",
            "<style>.a { background: url(\"{{ x }}\") }</style>",
            "<style>.a { background: URL( {{ x }} ) }</style>",
            "<div style=\"background: url({{ x }})\"></div>",
        ).forEach { view -> assertLoadError(view, "url()") }
    }

    @Test
    fun `print in a CSS string that is a URL fails when the view loads`() {
        listOf(
            "<style>@import \"{{ x }}\";</style>",
            "<style>@IMPORT '{{ x }}';</style>",
            "<div style=\"background-image: image-set('{{ x }}' 1x)\"></div>",
            "<style>.a { background-image: -webkit-image-set(\"{{ x }}\" 1x) }</style>",
        ).forEach { view -> assertLoadError(view, "url()") }
    }

    @Test
    fun `CSS strings after @import and image-set are ordinary strings again`() {
        assertEquals(
            "<style>@import \"a.css\"; .a::after { content: \"\\3C \" }</style>",
            render("<style>@import \"a.css\"; .a::after { content: \"{{ x }}\" }</style>", mapOf("x" to "<")),
        )
        assertEquals(
            "<div style=\"background-image: image-set('a.png' 1x); content: '\\3C '\"></div>",
            render("<div style=\"background-image: image-set('a.png' 1x); content: '{{ x }}'\"></div>", mapOf("x" to "<")),
        )
    }

    @Test
    fun `style attribute name matches in any case`() {
        renderError(
            "<div style=\"content: 'a\"></div><div STYLE=\"color: {{ c }}\">x</div>",
            mapOf("c" to "red; background: blue"),
        ).assertMessageContains("CSS value")
    }

    @Test
    fun `CSS after comments and url is a value again`() {
        assertEquals(
            "<style>/* a ' */ .b { background: url(a.png); color: #fff }</style>",
            render("<style>/* a ' */ .b { background: url(a.png); color: {{ c }} }</style>", attack),
        )
    }

    @Test
    fun `string state ends with the style element`() {
        assertEquals(
            "<style>.a { content: \"</style><style>.b { color: #fff }</style>",
            render("<style>.a { content: \"</style><style>.b { color: {{ c }} }</style>", attack),
        )
    }

    // ============================================================================================
    // srcdoc
    // ============================================================================================

    @Test
    fun `print in srcdoc fails when the view loads`() {
        listOf(
            "<iframe srcdoc=\"{{ x }}\"></iframe>",
            "<iframe SRCDOC=\"{{ x }}\"></iframe>",
            "<iframe srcdoc='<p>{{ x }}</p>'></iframe>",
        ).forEach { view -> assertValidationError(view, "srcdoc") }
    }

    @Test
    fun `rawHTML in srcdoc prints the value as it is`() {
        assertEquals(
            "<iframe srcdoc=\"&lt;p&gt;y&lt;/p&gt;\"></iframe>",
            render("<iframe srcdoc=\"{{ x | rawHTML }}\"></iframe>", mapOf("x" to "&lt;p&gt;y&lt;/p&gt;")),
        )
    }
}
