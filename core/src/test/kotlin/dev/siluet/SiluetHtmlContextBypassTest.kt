package dev.siluet

import dev.siluet.exception.SiluetSecurityException
import dev.siluet.exception.SiluetViewException
import dev.siluet.lexer.HtmlContext
import dev.siluet.lexer.SiluetLexer
import dev.siluet.lexer.TokenType
import dev.siluet.support.InMemorySiluetAssetLoader
import org.junit.jupiter.api.Test
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * Places where the browser reads the page differently than a naive tracker would: a print must not be able to
 * reach a tag name, and comments end where the browser ends them, so a print after such a comment is checked in
 * its real context.
 */
class SiluetHtmlContextBypassTest {

    private fun render(
        layout: String,
        model: Map<String, Any?> = emptyMap(),
        components: Map<String, String> = emptyMap(),
    ): String =
        Siluet { defaultLocale = Locale.ENGLISH }.theme {
            assetLoader = InMemorySiluetAssetLoader(
                components + mapOf("templates/home.json" to """{ "layout": "main" }""", "layouts/main.html" to layout)
            )
        }.render("home", model)

    private fun loadError(
        layout: String,
        model: Map<String, Any?> = emptyMap(),
        components: Map<String, String> = emptyMap(),
    ): SiluetViewException =
        assertFailsWith<SiluetViewException> { render(layout, model, components) }

    private fun SiluetViewException.assertAt(line: Int, column: Int) {
        assertEquals(line to column, sourceLocation.line to sourceLocation.column, "Unexpected location: $message")
    }

    private val attack = mapOf(
        "t" to "img src=x onerror=alert(1)",
        "x" to "a onmouseover=alert(1)//",
        "attributes" to mapOf("data-a" to "a onmouseover=alert(1)//"),
        "y" to "onmouseover=alert(1)//",
        "c" to true,
        "j" to "\nalert(1)//",
    )

    private val printComponent = mapOf("components/c.html" to "{{ t }}")

    // --- tag names cannot be printed -------------------------------------------------------------

    @Test
    fun `print as a tag name fails when the view loads`() {
        val exception = loadError("""<{{ t }} class="a">x</div>""", attack)

        assertTrue(exception.message.orEmpty().contains("tag name", ignoreCase = true), "Unexpected message: ${exception.message}")
        exception.assertAt(1, 2)
    }

    @Test
    fun `print as an end tag name fails when the view loads`() {
        loadError("<div>x</{{ t }}>", attack).assertAt(1, 9)
    }

    @Test
    fun `print right after a tag name adds attributes, not a part of the name`() {
        assertEquals("<h onclick>x</h>", render("<h{{ level }}>x</h>", mapOf("level" to "onclick")))
    }

    @Test
    fun `text that only looks like a tag start keeps working`() {
        assertEquals("a < b", render("a < {{ b }}", mapOf("b" to "b")))
    }

    // --- comments end where the browser ends them --------------------------------------------------

    @Test
    fun `comment closed with --!gt is closed`() {
        loadError("<!-- a --!><div class={{ x }}>y</div><!-- b -->", attack)
    }

    @Test
    fun `abruptly closed empty comments are closed`() {
        loadError("<!--><div class={{ x }}>y</div><!-- b -->", attack)
        loadError("<!---><div class={{ x }}>y</div><!-- b -->", attack)
    }

    @Test
    fun `print after an abruptly closed comment is in content`() {
        assertEquals("<!-->a &lt;b&gt;", render("<!-->a {{ x }}", mapOf("x" to "<b>")))
    }

    @Test
    fun `print inside a regular comment stays in the comment`() {
        assertEquals("<!-- &lt;b&gt; -->", render("<!-- {{ x }} -->", mapOf("x" to "<b>")))
    }

    // --- SVG animation can set any attribute --------------------------------------------------------

    @Test
    fun `SVG animation that sets href to a javascript URL is rejected in maps`() {
        val animation = mapOf("attributeName" to "href", "to" to "javascript:alert(1)", "begin" to "0s", "fill" to "freeze")

        assertFailsWith<SiluetSecurityException> {
            render("""<svg><a><animate {{ a }}/><text>click</text></a></svg>""", mapOf("a" to animation))
        }
    }

    @Test
    fun `each SVG animation attribute is rejected in maps whatever its value`() {
        val attributes = mapOf(
            "attributeName" to "href",
            "to" to "javascript:alert(1)",
            "from" to "javascript:alert(1)",
            "by" to "1",
            "values" to "#;javascript:alert(1)",
        )
        attributes.forEach { (name, value) ->
            val exception = assertFailsWith<SiluetSecurityException>("Expected '$name' to be rejected") {
                render("<svg><a><set {{ a }}/></a></svg>", mapOf("a" to mapOf(name to value)))
            }
            assertTrue(exception.message.orEmpty().contains("'$name'"), "Unexpected message: ${exception.message}")
        }
    }

    @Test
    fun `SVG animation attributes written in the template keep working`() {
        assertEquals(
            """<svg><animate attributeName="opacity" to="0"/></svg>""",
            render("""<svg><animate attributeName="opacity" to="0"/></svg>"""),
        )
    }

    @Test
    fun `imagesrcset is rejected in maps like srcset`() {
        assertFailsWith<SiluetSecurityException> {
            render("<link {{ a }}>", mapOf("a" to mapOf("imagesrcset" to "https://evil.example/x 1x")))
        }
    }

    // --- a print cannot end a comment ---------------------------------------------------------------

    @Test
    fun `dashes printed in a comment are escaped`() {
        assertEquals("<!--&#45;-> -->", render("<!--{{ d }}-> -->", mapOf("d" to "-")))
        assertEquals("<!--&#45;> -->", render("<!--{{ d }}> -->", mapOf("d" to "-")))
        assertEquals("<!-- &#45;&#45;!> -->", render("<!-- {{ d }}!> -->", mapOf("d" to "--")))
    }

    @Test
    fun `dashes in SafeHTML printed in a comment are escaped`() {
        assertEquals("<!-- &#45;&#45;><b>x</b> -->", render("<!-- {{ d | rawHTML }} -->", mapOf("d" to "--><b>x</b>")))
    }

    @Test
    fun `dashes printed outside comments are not escaped`() {
        assertEquals("""<p title="a-b">a-b</p>""", render("""<p title="{{ d }}">{{ d }}</p>""", mapOf("d" to "a-b")))
    }

    // --- bogus comments end at the first '>' --------------------------------------------------------

    @Test
    fun `markup declaration that is not a comment ends at the first gt`() {
        loadError("""<!x title="><div class={{ x }}>">""", attack)
    }

    @Test
    fun `processing instruction ends at the first gt`() {
        loadError("""<?x <a title="> <div class={{ x }}>">""", attack)
    }

    @Test
    fun `end tag that does not start with a letter ends at the first gt`() {
        loadError("""</ x title="><div class={{ x }}>">""", attack)
        loadError("""</3 title="><div class={{ x }}>">""", attack)
    }

    @Test
    fun `doctype keeps working`() {
        assertEquals(
            """<!DOCTYPE html><p title="v">x</p>""",
            render("""<!DOCTYPE html><p title="{{ v }}">x</p>""", mapOf("v" to "v")),
        )
    }

    @Test
    fun `CDATA sections fail when the view loads`() {
        loadError("""<svg><![CDATA[<a title="]]><div class={{ x }}>">]]></svg>""", attack)
        loadError("<svg><![CDATA[ x ]]></svg>")
    }

    // --- an equals sign only starts a value after an attribute name ----------------------------------

    @Test
    fun `equals sign before any attribute name does not start a value`() {
        loadError("""<a ="x><div class={{ x }}>">y</a>""", attack)
    }

    @Test
    fun `equals sign after a slash does not start a value`() {
        loadError("""<a x/="><div class={{ x }}>">y</a>""", attack)
    }

    @Test
    fun `equals sign right after a quoted value does not start a value`() {
        loadError("""<a x="1"="><div class={{ x }}>">y</a>""", attack)
    }

    // --- only HTML whitespace separates ---------------------------------------------------------------

    @Test
    fun `non-HTML whitespace does not end an unquoted attribute value`() {
        listOf('\u00A0', '\u000B', '\u2003', '\u3000').forEach { space ->
            val exception = assertFailsWith<SiluetViewException>("Expected U+%04X to stay in the value".format(space.code)) {
                render("<a title=x$space{{ attributes }}>z</a>", attack)
            }
            assertTrue(exception.message.orEmpty().contains("must be quoted"), "Unexpected message: ${exception.message}")
        }
    }

    @Test
    fun `non-HTML whitespace is part of a tag name`() {
        loadError("<script\u00A0><div class={{ x }}></script>", attack)
    }

    @Test
    fun `print after non-HTML whitespace inside a tag gets a leading space`() {
        assertEquals("<a title=\"t\"\u00A0 download>z</a>", render("<a title=\"t\"\u00A0{{ f }}>z</a>", mapOf("f" to "download")))
    }

    @Test
    fun `form feed and carriage return are HTML whitespace`() {
        assertEquals("<input\u000Crequired>", render("<input\u000C{{ f }}>", mapOf("f" to "required")))
        assertEquals("<input\rrequired>", render("<input\r{{ f }}>", mapOf("f" to "required")))
    }

    // --- style and script inside SVG and MathML are markup ---------------------------------------------

    @Test
    fun `style and script inside SVG and MathML are not raw text`() {
        loadError("<svg><style><div class={{ x }}>y</div></style></svg>", attack)
        loadError("<svg><script><div class={{ x }}>y</div></script></svg>", attack)
        loadError("<math><style><div class={{ x }}>y</div></style></math>", attack)
    }

    @Test
    fun `style after a closed SVG is raw text again`() {
        assertEquals(
            "<svg></svg><style>.a { color: red } @media x {}</style>",
            render("<svg></svg><style>.a { color: red } @media x {}</style>"),
        )
    }

    @Test
    fun `style inside SVG keeps working`() {
        assertEquals("<svg><style>.a { fill: red }</style></svg>", render("<svg><style>.a { fill: red }</style></svg>"))
    }

    // --- components render content, so they can only be used in content ----------------------------------

    @Test
    fun `component inside a tag fails when the view loads`() {
        loadError("""<a @component("c", t = x)>y</a>""", attack, printComponent)
        loadError("""<a title="1" @if(true) { @component("c", t = x) }>y</a>""", attack, printComponent)
    }

    @Test
    fun `component as a tag name fails when the view loads`() {
        loadError("""<@component("c", t = t)>x""", attack, printComponent)
        loadError("""<p>x</@component("c", t = t)>""", attack, printComponent)
    }

    @Test
    fun `component inside a comment fails when the view loads`() {
        loadError("""<!-- @component("c", t = d) -> <div class={{ x }}> -->""", attack + ("d" to "-"), printComponent)
    }

    @Test
    fun `component in content keeps working`() {
        assertEquals("<p>a onmouseover=alert(1)//</p>", render("""<p>@component("c", t = x)</p>""", attack, printComponent))
    }

    @Test
    fun `if inside a tag keeps working`() {
        assertEquals("<input  checked >", render("<input @if(true) { checked }>"))
    }

    // --- elements whose content the browser reads as text ----------------------------------------------

    @Test
    fun `tags and comments inside text-only elements are text`() {
        listOf("textarea", "title", "xmp", "iframe", "noembed", "noframes", "noscript").forEach { element ->
            assertFailsWith<SiluetViewException>("Expected <$element> to hide the <style>") {
                render("<$element><style></$element><div class={{ x }}>y</div></style>", attack)
            }
            assertFailsWith<SiluetViewException>("Expected <$element> to hide the comment") {
                render("<$element><!--</$element><div class={{ x }}>y</div>-->", attack)
            }
        }
    }

    @Test
    fun `values printed in text-only elements are escaped`() {
        assertEquals("<title>a &lt;b&gt;</title>", render("<title>{{ v }}</title>", mapOf("v" to "a <b>")))
        assertEquals("<textarea>&lt;/textarea&gt;</textarea>", render("<textarea>{{ v }}</textarea>", mapOf("v" to "</textarea>")))
    }

    @Test
    fun `directives keep working in title and textarea`() {
        assertEquals("<title>A</title>", render("<title>@if(c){A}@else{B}</title>", mapOf("c" to true)))
        assertEquals("<textarea>x</textarea>", render("<textarea>@if(c){x}</textarea>", mapOf("c" to true)))
    }

    @Test
    fun `end tag of a text-only element ignores case`() {
        loadError("<TEXTAREA><style></TextArea><div class={{ x }}>y</div></style>", attack)
    }

    // --- an end tag the browser ignores does not leave SVG ----------------------------------------------

    @Test
    fun `closing svg inside an HTML element in foreignObject fails when the view loads`() {
        loadError("<svg><foreignObject><p></svg></p></foreignObject><style><div class={{ x }}>y</div></style></svg>", attack)
    }

    @Test
    fun `foreignObject with HTML keeps working`() {
        assertEquals(
            """<svg><foreignObject><p title="v">x</p></foreignObject></svg>""",
            render("""<svg><foreignObject><p title="{{ v }}">x</p></foreignObject></svg>""", mapOf("v" to "v")),
        )
    }

    // --- a block ends in the HTML context it starts in ----------------------------------------------------

    @Test
    fun `block that opens a tag without closing it fails when the view loads`() {
        loadError("@if(c) {<a }@else{ > }{{ y }}>z</a>", attack)
        loadError("@for(i in items) {<a }{{ y }}>z</a>", attack + ("items" to listOf(1)))
    }

    @Test
    fun `blocks that open and close whole tags keep working`() {
        val view = """@if(c){<a href="/x">}@else{<span>}z@if(c){</a>}@else{</span>}"""

        assertEquals("""<a href="/x">z</a>""", render(view, mapOf("c" to true)))
        assertEquals("""<span>z</span>""", render(view, mapOf("c" to false)))
    }

    @Test
    fun `block inside a tag followed by an equals sign fails when the view loads`() {
        loadError("""<a @if(c){ checked }="{{ x }}">z</a>""", attack + ("c" to false))
        loadError("""<a @if(c){ checked } = "{{ x }}">z</a>""", attack + ("c" to false))
    }

    @Test
    fun `block inside a tag followed by an attribute keeps working`() {
        assertEquals("""<a  checked  title="t">z</a>""", render("""<a @if(c){ checked } title="{{ v }}">z</a>""", mapOf("c" to true, "v" to "t")))
    }

    // --- a tag start cannot be completed by what comes after it --------------------------------------------

    @Test
    fun `tag start right before the end of a block fails when the view loads`() {
        loadError("@if(c){<}{{ t }}>", attack)
        loadError("@if(c){</}{{ t }}>", attack)
    }

    @Test
    fun `view that ends with a tag start fails when the view loads`() {
        loadError("""@component("lt"){{ t }}>""", attack, mapOf("components/lt.html" to "<"))
        loadError("""@component("lt"){{ t }}>""", attack, mapOf("components/lt.html" to "a </"))
    }

    // --- where the browser may leave SVG or MathML, text elements in them hold no markup -------------------

    @Test
    fun `markup inside style or script that may be SVG fails when the view loads`() {
        loadError("<svg><p><style><!--</style><div class={{ x }}>y</div>--></style>", attack)
        loadError("<svg><path/><div>text</div><style><!--</style><div class={{ x }}>y</div>--></style>", attack)
        loadError("<svg><font color=red><style><!--</style><div class={{ x }}>y</div>--></style>", attack)
        loadError("<math><annotation-xml><style><div class={{ x }}>y</div></style></annotation-xml></math>", attack)
    }

    @Test
    fun `markup inside text-only elements that may be SVG fails when the view loads`() {
        loadError("<svg><p><textarea><!--</textarea><div class={{ x }}>y</div>--></textarea>", attack)
        loadError("<svg><p><title><!--</title><div class={{ x }}>y</div>--></title>", attack)
    }

    @Test
    fun `self-closing svg and math are closed`() {
        loadError("<svg/><style><!--</style><div class={{ x }}>y</div>--></style>", attack)
        loadError("<math/><style><!--</style><div class={{ x }}>y</div>--></style>", attack)
        assertEquals("<svg/><style>@media x { .a { color: red } }</style>", render("<svg/><style>@media x { .a { color: red } }</style>"))
        assertEquals("<svg/><title>A</title>", render("<svg/><title>@if(c){A}</title>", mapOf("c" to true)))
    }

    @Test
    fun `mglyph and malignmark fail when the view loads`() {
        loadError("<math><mi><mglyph><style><div class={{ x }}>y</div></style></mglyph></mi></math>", attack)
        loadError("<math><mi><malignmark/></mi></math>")
    }

    @Test
    fun `text in SVG and MathML elements keeps working`() {
        assertEquals("<svg><title>Icon v</title><desc>d</desc></svg>", render("<svg><title>Icon {{ v }}</title><desc>d</desc></svg>", mapOf("v" to "v")))
        assertEquals("<svg><style>.a { fill: red }</style></svg>", render("<svg><style>.a { fill: {{ v }} }</style></svg>", mapOf("v" to "red")))
        assertEquals("<math><mi>x</mi></math>", render("<math><mi>{{ v }}</mi></math>", mapOf("v" to "x")))
        assertEquals(
            "<svg><foreignObject><textarea>&lt;b&gt;</textarea></foreignObject></svg>",
            render("<svg><foreignObject><textarea>{{ v }}</textarea></foreignObject></svg>", mapOf("v" to "<b>")),
        )
    }

    // --- integration points belong to their namespace --------------------------------------------------------

    @Test
    fun `SVG integration points inside MathML and MathML ones inside SVG are not HTML`() {
        loadError("<math><desc><style><div class={{ x }}>y</div></style></desc></math>", attack)
        loadError("<svg><mtext><style><div class={{ x }}>y</div></style></mtext></svg>", attack)
    }

    @Test
    fun `svg directly inside math stays MathML`() {
        loadError("<math><svg><foreignObject><style><div class={{ x }}>y</div></style></foreignObject></svg></math>", attack)
    }

    @Test
    fun `integration points keep working in their own namespace`() {
        assertEquals(
            "<math><mtext><textarea>&lt;b&gt;</textarea></mtext></math>",
            render("<math><mtext><textarea>{{ v }}</textarea></mtext></math>", mapOf("v" to "<b>")),
        )
        assertEquals(
            "<math><mi><svg><foreignObject><textarea>x</textarea></foreignObject></svg></mi></math>",
            render("<math><mi><svg><foreignObject><textarea>{{ v }}</textarea></foreignObject></svg></mi></math>", mapOf("v" to "x")),
        )
    }

    @Test
    fun `end tag of the other foreign element does not close SVG or MathML`() {
        loadError("<math></svg><style><div class={{ x }}>y</div></style></math>", attack)
        loadError("<svg></math><style><div class={{ x }}>y</div></style></svg>", attack)
    }

    // --- an HTML comment in a script can hide its end tag ------------------------------------------------------

    @Test
    fun `HTML comment inside a script fails when the view loads`() {
        loadError("<script><!--<script></script>{{ j }}--></script>", attack)
        loadError("<SCRIPT>var a = 1; <!-- x --></SCRIPT>")
    }

    @Test
    fun `comparisons and strings with tags in a script keep working`() {
        assertEquals(
            """<script>if (a < b && "<div>" != c) { d(); }</script>""",
            render("""<script>if (a < b && "<div>" != c) { d(); }</script>"""),
        )
    }

    // --- tag names compare case-insensitively in ASCII only ---------------------------------------------------

    @Test
    fun `end tag with a non-ASCII letter does not end a script`() {
        listOf("<script>//</\u017Fcript>{{ j }}</script>", "<script>//</scr\u0131pt>{{ j }}</script>").forEach { view ->
            val print = SiluetLexer(view, "views/test.html").tokenize().first { it.type == TokenType.OPEN_EXPR }

            assertEquals(HtmlContext.RawText("script"), print.htmlContext, "Unexpected context in $view")
        }
    }

    @Test
    fun `end tag with a non-ASCII letter does not end text-only elements`() {
        loadError("<title><!--</t\u0131tle><div class={{ x }}>y</div>-->", attack)
        loadError("<style></\u017Ftyle><div class={{ x }}>y</div>", attack)
    }

    @Test
    fun `end tags in any ASCII case keep working`() {
        assertEquals("<SCRIPT>a</sCrIpT><p>v</p>", render("<SCRIPT>a</sCrIpT><p>{{ v }}</p>", mapOf("v" to "v")))
    }

    // --- a doctype ends at the first '>' ----------------------------------------------------------------------

    @Test
    fun `doctype ends at the first gt even inside quotes`() {
        loadError("""<!DOCTYPE x="a> <div class={{ x }}>y</div>">""", attack)
    }

    @Test
    fun `doctype in any case keeps working`() {
        assertEquals(
            """<!doctype html PUBLIC "-//W3C//DTD HTML 4.01//EN"><p title="v">x</p>""",
            render("""<!doctype html PUBLIC "-//W3C//DTD HTML 4.01//EN"><p title="{{ v }}">x</p>""", mapOf("v" to "v")),
        )
    }
}
