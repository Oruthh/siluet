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

/**
 * Values printed in URL attributes (`href`, `src`, `action`, `srcset`…) and in quoted CSS `url("…")` are encoded by the
 * place they take in the URL, worked out when the view loads from the template text before them:
 * - **start**: the value is the whole URL or its beginning. Its scheme must be relative, `http`, `https`, `mailto`,
 *   `tel` or `sms` (or one of `allowedUrlSchemes`), otherwise it is replaced with `about:invalid#siluet`, or the render
 *   fails in strict mode. Characters that are not valid in URLs are percent-encoded; reserved characters and `%XX`
 *   are kept.
 * - **path**: everything except `A-Z a-z 0-9 - . _ ~` and `/` is percent-encoded.
 * - **query or fragment**: everything except `A-Z a-z 0-9 - . _ ~` is percent-encoded.
 *
 * A value printed at the start of a URL can't be followed by ':' or by a character reference other than `&amp;`.
 * Values can't be printed in `to`, `from`, `by` and `values` of SVG `<animate>` and `<set>`.
 *
 * `rawHTML` prints a value as it is. The `url` and `urlComponent` filters encode a value for use outside URL
 * attributes. URL attributes don't encode the result of `urlComponent` again; the result of `url` is printed as it is
 * only at the start of a URL and encoded again anywhere else.
 */
class SiluetUrlPrintingTest {

    private fun render(layout: String, model: Map<String, Any?> = emptyMap(), configure: SiluetConfig.() -> Unit = {}): String =
        Siluet {
            defaultLocale = Locale.ENGLISH
            configure()
        }.theme {
            assetLoader = InMemorySiluetAssetLoader(
                mapOf("templates/home.json" to """{ "layout": "main" }""", "layouts/main.html" to layout)
            )
        }.render("home", model)

    private fun renderStrict(layout: String, model: Map<String, Any?>): String = render(layout, model) { strictMode = true }

    private fun href(url: Any?): String = render("<a href=\"{{ u }}\">x</a>", mapOf("u" to url))

    private fun renderError(layout: String, model: Map<String, Any?>, configure: SiluetConfig.() -> Unit = {}): SiluetException =
        assertFailsWith<SiluetException> { render(layout, model, configure) }

    private fun SiluetException.assertMessageContains(vararg parts: String) {
        parts.forEach { assertTrue(message.orEmpty().contains(it), "Unexpected message: $message") }
    }

    private val tab = Char(9).toString()

    // ============================================================================================
    // Start: scheme check
    // ============================================================================================

    @Test
    fun `relative URLs and allowed schemes are printed`() {
        listOf(
            "/products/1", "products/1", "?page=2", "#reviews", "//cdn.example/a.png",
            "http://shop.example", "HTTPS://shop.example/a", "mailto:hello@shop.example", "tel:+48123456789", "sms:+48123456789",
        ).forEach { url ->
            assertEquals("<a href=\"$url\">x</a>", href(url), "Unexpected output of $url")
        }
    }

    @Test
    fun `other schemes are replaced, also written in any case or hidden by whitespace and control characters`() {
        listOf(
            "javascript:alert(1)", "JaVaScRiPt:alert(1)", "  javascript:alert(1)", Char(1) + "javascript:alert(1)",
            "java" + tab + "script:alert(1)", "java\nscript:alert(1)", "javascript\r:alert(1)",
            "vbscript:msgbox(1)", "data:text/html,<script>alert(1)</script>", "whatsapp://send?phone=48123",
            "file:///etc/passwd", "foo:bar",
        ).forEach { url ->
            assertEquals("<a href=\"about:invalid#siluet\">x</a>", href(url), "Unexpected output of $url")
        }
    }

    @Test
    fun `other schemes fail the render in strict mode`() {
        assertFailsWith<SiluetException> { renderStrict("<a href=\"{{ u }}\">x</a>", mapOf("u" to "javascript:alert(1)")) }
            .assertMessageContains("URL scheme 'javascript' is not allowed in 'href'")
        assertFailsWith<SiluetException> { renderStrict("<a href=\"{{ u }}\">x</a>", mapOf("u" to "java" + tab + "script:alert(1)")) }
            .assertMessageContains("URL scheme 'javascript' is not allowed in 'href'")
        assertFailsWith<SiluetException> { renderStrict("<img src=\"{{ u }}\">", mapOf("u" to "data:image/png;base64,AAAA")) }
            .assertMessageContains("URL scheme 'data' is not allowed in 'src'")
    }

    @Test
    fun `allowed URLs render in strict mode`() {
        assertEquals("<a href=\"https://shop.example\">x</a>", renderStrict("<a href=\"{{ u }}\">x</a>", mapOf("u" to "https://shop.example")))
    }

    @Test
    fun `every URL attribute checks the scheme`() {
        listOf(
            "<a href=\"{{ u }}\">x</a>",
            "<a HREF=\"{{ u }}\">x</a>",
            "<img src=\"{{ u }}\">",
            "<form action=\"{{ u }}\"></form>",
            "<button formaction=\"{{ u }}\">x</button>",
            "<video poster=\"{{ u }}\"></video>",
            "<blockquote cite=\"{{ u }}\"></blockquote>",
            "<object data=\"{{ u }}\"></object>",
            "<object codebase=\"{{ u }}\"></object>",
            "<table background=\"{{ u }}\"></table>",
            "<svg><a xlink:href=\"{{ u }}\">x</a></svg>",
            "<svg><a href=\"{{ u }}\">x</a></svg>",
            "<html manifest=\"{{ u }}\"></html>",
            "<img longdesc=\"{{ u }}\">",
            "<img usemap=\"{{ u }}\">",
            "<a ping=\"{{ u }}\">x</a>",
            "<img srcset=\"{{ u }}\">",
            "<link rel=\"preload\" as=\"image\" imagesrcset=\"{{ u }}\">",
            "<iframe src=\"{{ u }}\"></iframe>",
        ).forEach { view ->
            assertEquals(
                view.replace("{{ u }}", "about:invalid#siluet"),
                render(view, mapOf("u" to "javascript:alert(1)")),
                "Unexpected output of $view",
            )
        }
    }

    @Test
    fun `whitespace before the print is still the start of the URL`() {
        assertEquals("<a href=\" about:invalid#siluet\">x</a>", render("<a href=\" {{ u }}\">x</a>", mapOf("u" to "javascript:alert(1)")))
        assertEquals("<a href=\"\n  about:invalid#siluet\">x</a>", render("<a href=\"\n  {{ u }}\">x</a>", mapOf("u" to "javascript:alert(1)")))
    }

    // ============================================================================================
    // Start: normalization
    // ============================================================================================

    @Test
    fun `characters that are not valid in URLs are percent-encoded and reserved characters are kept`() {
        assertEquals(
            "<a href=\"https://shop.example/a%20b/%C5%82?q=%22x%22&amp;y=%3C1%3E#f\">x</a>",
            href("https://shop.example/a b/ł?q=\"x\"&y=<1>#f"),
        )
        assertEquals("<a href=\"/%7Ba%7D%7C%5E%60%5C%27\">x</a>", href("/{a}|^`\\'"))
    }

    @Test
    fun `existing percent escapes are kept and a lone percent sign is encoded`() {
        assertEquals("<a href=\"https://x.example/a%20b/%25zz/100%25\">x</a>", href("https://x.example/a%20b/%zz/100%"))
    }

    @Test
    fun `surrounding whitespace is removed and tabs and line breaks inside are dropped`() {
        assertEquals("<a href=\"/products/1\">x</a>", href("  /products/1 \n"))
        assertEquals("<a href=\"/products/1\">x</a>", href("/pro" + tab + "duc\nts/1"))
    }

    // ============================================================================================
    // Path
    // ============================================================================================

    @Test
    fun `value in the path cannot start a query or a fragment`() {
        assertEquals(
            "<a href=\"/products/a%20b%3Fc%23d%26e%3Df/g\">x</a>",
            render("<a href=\"/products/{{ slug }}\">x</a>", mapOf("slug" to "a b?c#d&e=f/g")),
        )
    }

    @Test
    fun `value in the path keeps unreserved characters and slashes and encodes the rest as UTF-8`() {
        assertEquals(
            "<a href=\"/products/a-b_c.d~e/%C5%82%C3%B3d%C5%BA/javascript%3Aalert%281%29\">x</a>",
            render("<a href=\"/products/{{ a }}/{{ b }}/{{ c }}\">x</a>", mapOf("a" to "a-b_c.d~e", "b" to "łódź", "c" to "javascript:alert(1)")),
        )
        assertEquals("<a href=\"/products/shoes\">x</a>", render("<a href=\"/{{ p }}\">x</a>", mapOf("p" to "products/shoes")))
    }

    @Test
    fun `value after a single slash cannot make the URL point to another host`() {
        assertEquals("<a href=\"/%2Fevil.example/x\">x</a>", render("<a href=\"/{{ p }}\">x</a>", mapOf("p" to "/evil.example/x")))
        assertEquals("<a href=\"/%5Cevil.example/x\">x</a>", render("<a href=\"/{{ p }}\">x</a>", mapOf("p" to "\\evil.example/x")))
        assertEquals("<a href=\"/shop//x\">x</a>", render("<a href=\"/shop/{{ p }}\">x</a>", mapOf("p" to "/x")))
    }

    @Test
    fun `value printed right after another value is not the start of the URL`() {
        assertEquals(
            "<a href=\"javascript%3Aalert%281%29\">x</a>",
            render("<a href=\"{{ a }}{{ b }}\">x</a>", mapOf("a" to "javascript", "b" to ":alert(1)")),
        )
    }

    @Test
    fun `value at the start of the URL followed by a colon fails when the view loads`() {
        assertFailsWith<SiluetViewException> {
            render("@if(false) { <a href=\"{{ proto }}://{{ host }}\">x</a> }", mapOf("proto" to "https", "host" to "shop.example"))
        }.assertMessageContains("followed by ':'")
    }

    @Test
    fun `value at the start of the URL followed by a colon after a line break fails when the view loads`() {
        assertFailsWith<SiluetViewException> {
            render("<a href=\"{{ proto }}\n:alert(1)\">x</a>", mapOf("proto" to "javascript"))
        }.assertMessageContains("followed by ':'")
    }

    @Test
    fun `value at the start of the URL followed by a character reference fails when the view loads`() {
        listOf(
            "<a href=\"{{ proto }}&#58;alert(1)\">x</a>",
            "<a href=\"{{ proto }}&colon;alert(1)\">x</a>",
            "<a href=\"{{ proto }}&#x3A;alert(1)\">x</a>",
            "<a href=\"{{ proto }}&Tab;:alert(1)\">x</a>",
            "<a href=\"{{ proto }}" + tab + "&#58;alert(1)\">x</a>",
        ).forEach { view ->
            assertFailsWith<SiluetViewException>(view) { render(view, mapOf("proto" to "javascript")) }
                .assertMessageContains("Only &amp; can follow")
        }
    }

    @Test
    fun `value at the start of the URL can be followed by an ampersand`() {
        assertEquals(
            "<a href=\"/search?q=a&amp;page=2\">x</a>",
            render("<a href=\"{{ base }}&amp;page=2\">x</a>", mapOf("base" to "/search?q=a")),
        )
    }

    // ============================================================================================
    // Query and fragment
    // ============================================================================================

    @Test
    fun `value in the query cannot add parameters or end the query`() {
        assertEquals(
            "<a href=\"/search?q=shoes%26admin%3D1\">x</a>",
            render("<a href=\"/search?q={{ q }}\">x</a>", mapOf("q" to "shoes&admin=1")),
        )
        assertEquals(
            "<a href=\"/search?q=buty%20torby%20%C5%82%2F%23%3F%2B\">x</a>",
            render("<a href=\"/search?q={{ q }}\">x</a>", mapOf("q" to "buty torby ł/#?+")),
        )
    }

    @Test
    fun `value in the fragment is encoded like the query`() {
        assertEquals("<a href=\"/p#a%20b%2Fc\">x</a>", render("<a href=\"/p#{{ f }}\">x</a>", mapOf("f" to "a b/c")))
        assertEquals("<a href=\"#x%20y\">x</a>", render("<a href=\"#{{ id }}\">x</a>", mapOf("id" to "x y")))
    }

    @Test
    fun `start and query in one URL`() {
        val view = "<a href=\"{{ base }}?q={{ q }}\">x</a>"

        assertEquals("<a href=\"https://shop.example/search?q=a%26b\">x</a>", render(view, mapOf("base" to "https://shop.example/search", "q" to "a&b")))
        assertEquals("<a href=\"about:invalid#siluet?q=a%26b\">x</a>", render(view, mapOf("base" to "javascript:alert(1)", "q" to "a&b")))
    }

    // ============================================================================================
    // Values
    // ============================================================================================

    @Test
    fun `null prints nothing and numbers print as text`() {
        assertEquals("<a href=\"\">x</a>", href(null))
        assertEquals("<a href=\"/p/\">x</a>", render("<a href=\"/p/{{ z }}\">x</a>", mapOf("z" to null)))
        assertEquals("<a href=\"/p/42?page=2\">x</a>", render("<a href=\"/p/{{ id }}?page={{ page }}\">x</a>", mapOf("id" to 42, "page" to 2)))
    }

    @Test
    fun `lists and maps cannot be printed in a URL`() {
        renderError("<a href=\"/p/{{ l }}\">x</a>", mapOf("l" to listOf("a"))).assertMessageContains("cannot be printed")
    }

    @Test
    fun `SafeHTML is checked and encoded like text`() {
        assertEquals("<a href=\"about:invalid#siluet\">x</a>", href("javascript:alert(1)".asSafeHTML()))
        assertEquals("<a href=\"/p/a%20b\">x</a>", render("<a href=\"/p/{{ s }}\">x</a>", mapOf("s" to "a b".asSafeHTML())))
    }

    @Test
    fun `rawHTML prints the URL as it is, only the attribute quote is escaped`() {
        assertEquals(
            "<a href=\"javascript:void(0)\">x</a>",
            render("<a href=\"{{ u | rawHTML }}\">x</a>", mapOf("u" to "javascript:void(0)")),
        )
        assertEquals("<a href=\"/a&quot;b c\">x</a>", render("<a href=\"{{ u | rawHTML }}\">x</a>", mapOf("u" to "/a\"b c")))
    }

    // ============================================================================================
    // srcset, imagesrcset and ping
    // ============================================================================================

    @Test
    fun `whole srcset from a value is checked candidate by candidate`() {
        val view = "<img srcset=\"{{ s }}\">"

        assertEquals("<img srcset=\"a.jpg 1x, b.jpg 2x\">", render(view, mapOf("s" to "a.jpg 1x, b.jpg 2x")))
        assertEquals("<img srcset=\"a.jpg 1x, b.jpg 2x\">", render(view, mapOf("s" to "a.jpg 1x,b.jpg 2x")))
        assertEquals("<img srcset=\"https://cdn.example/x,y.jpg 640w, /z.jpg 1.5x\">", render(view, mapOf("s" to "https://cdn.example/x,y.jpg 640w, /z.jpg 1.5x")))
        assertEquals("<img srcset=\"about:invalid#siluet, b.jpg 2x\">", render(view, mapOf("s" to "javascript:alert(1) 1x, b.jpg 2x")))
        assertEquals("<img srcset=\"about:invalid#siluet, b.jpg 2x\">", render(view, mapOf("s" to "a.jpg 1x onerror, b.jpg 2x")))
    }

    @Test
    fun `invalid srcset candidate fails the render in strict mode`() {
        assertFailsWith<SiluetException> { renderStrict("<img srcset=\"{{ s }}\">", mapOf("s" to "javascript:alert(1) 1x")) }
            .assertMessageContains("URL scheme 'javascript' is not allowed in 'srcset'")
    }

    @Test
    fun `prints in srcset candidates`() {
        assertEquals(
            "<img srcset=\"about:invalid#siluet 1x, /img/a%20b.jpg 2x\">",
            render("<img srcset=\"{{ a }} 1x, /img/{{ b }}.jpg 2x\">", mapOf("a" to "javascript:alert(1)", "b" to "a b")),
        )
    }

    @Test
    fun `print in a srcset descriptor cannot add a candidate`() {
        assertEquals(
            "<img srcset=\"/a.jpg 1x%2C%20javascript%3Aalert%281%29\">",
            render("<img srcset=\"/a.jpg {{ d }}\">", mapOf("d" to "1x, javascript:alert(1)")),
        )
    }

    @Test
    fun `ping checks every URL`() {
        assertEquals(
            "<a ping=\"/track https://t.example/x about:invalid#siluet\">x</a>",
            render("<a ping=\"{{ p }}\">x</a>", mapOf("p" to "/track  https://t.example/x javascript:alert(1)")),
        )
    }

    // ============================================================================================
    // CSS url() and image-set()
    // ============================================================================================

    @Test
    fun `quoted CSS url checks the scheme and encodes the value`() {
        assertEquals(
            "<div style=\"background-image: url('https://cdn.example/a%20b.jpg')\"></div>",
            render("<div style=\"background-image: url('{{ img }}')\"></div>", mapOf("img" to "https://cdn.example/a b.jpg")),
        )
        assertEquals(
            "<div style=\"background-image: url('about:invalid#siluet')\"></div>",
            render("<div style=\"background-image: url('{{ img }}')\"></div>", mapOf("img" to "javascript:alert(1)")),
        )
        assertEquals(
            "<style>.a { background: url(\"x%27)%20;%20background:%20red%22\") }</style>",
            render("<style>.a { background: url(\"{{ img }}\") }</style>", mapOf("img" to "x') ; background: red\"")),
        )
    }

    @Test
    fun `quoted CSS url has path and query like an attribute`() {
        assertEquals(
            "<style>.a { background: url(\"/img/a%20b%3F.jpg?v=1%262\") }</style>",
            render("<style>.a { background: url(\"/img/{{ name }}.jpg?v={{ v }}\") }</style>", mapOf("name" to "a b?", "v" to "1&2")),
        )
    }

    @Test
    fun `quoted image-set strings are URLs too`() {
        assertEquals(
            "<style>.a { background-image: image-set(\"/a.png\" 1x, \"about:invalid#siluet\" 2x) }</style>",
            render(
                "<style>.a { background-image: image-set(\"{{ a }}\" 1x, \"{{ b }}\" 2x) }</style>",
                mapOf("a" to "/a.png", "b" to "javascript:alert(1)"),
            ),
        )
    }

    // ============================================================================================
    // url and urlComponent filters
    // ============================================================================================

    @Test
    fun `url filter checks and normalizes a URL for JavaScript and data attributes`() {
        assertEquals(
            "<script>location.href = \"about:invalid#siluet\";</script>",
            render("<script>location.href = \"{{ next | url }}\";</script>", mapOf("next" to "javascript:alert(1)")),
        )
        assertEquals("<script>var u = \"/a%20b\";</script>", render("<script>var u = {{ next | url }};</script>", mapOf("next" to "/a b")))
        assertEquals("<div data-url=\"/a%20b\"></div>", render("<div data-url=\"{{ next | url }}\"></div>", mapOf("next" to "/a b")))
    }

    @Test
    fun `url filter fails the render in strict mode for other schemes`() {
        assertFailsWith<SiluetException> { renderStrict("<div data-url=\"{{ next | url }}\"></div>", mapOf("next" to "javascript:alert(1)")) }
            .assertMessageContains("javascript")
    }

    @Test
    fun `urlComponent filter encodes like the query of a URL attribute`() {
        assertEquals(
            "<script>var u = \"/search?q=a%26b%20c%2F%C5%82\";</script>",
            render("<script>var u = \"/search?q={{ q | urlComponent }}\";</script>", mapOf("q" to "a&b c/ł")),
        )
    }

    @Test
    fun `result of the url filter is encoded again outside the start of a URL`() {
        assertEquals("<a href=\"/%2Fevil.example\">x</a>", render("<a href=\"/{{ next | url }}\">x</a>", mapOf("next" to "/evil.example")))
        assertEquals("<a href=\"/s?q=a%26admin%3D1\">x</a>", render("<a href=\"/s?q={{ next | url }}\">x</a>", mapOf("next" to "a&admin=1")))
    }

    @Test
    fun `URL attributes don't encode the result of the url and urlComponent filters again`() {
        assertEquals("<a href=\"/a%20b\">x</a>", render("<a href=\"{{ next | url }}\">x</a>", mapOf("next" to "/a b")))
        assertEquals(
            "<a href=\"/search?q=a%26b%20c\">x</a>",
            render("<a href=\"/search?q={{ q | urlComponent }}\">x</a>", mapOf("q" to "a&b c")),
        )
    }

    // ============================================================================================
    // allowedUrlSchemes
    // ============================================================================================

    @Test
    fun `allowedUrlSchemes replaces the allowed schemes, in any case`() {
        val configure: SiluetConfig.() -> Unit = { allowedUrlSchemes = setOf("https", "WhatsApp") }
        val view = "<a href=\"{{ u }}\">x</a>"

        assertEquals("<a href=\"whatsapp://send?phone=48123\">x</a>", render(view, mapOf("u" to "whatsapp://send?phone=48123"), configure))
        assertEquals("<a href=\"https://shop.example\">x</a>", render(view, mapOf("u" to "https://shop.example"), configure))
        assertEquals("<a href=\"/relative\">x</a>", render(view, mapOf("u" to "/relative"), configure))
        assertEquals("<a href=\"about:invalid#siluet\">x</a>", render(view, mapOf("u" to "mailto:a@b.example"), configure))
    }

    @Test
    fun `javascript and vbscript cannot be allowed`() {
        assertFailsWith<IllegalArgumentException> { Siluet { allowedUrlSchemes = setOf("https", "javascript") } }
        assertFailsWith<IllegalArgumentException> { Siluet { allowedUrlSchemes = setOf("VBScript") } }
    }

    // ============================================================================================
    // SVG animations
    // ============================================================================================

    @Test
    fun `print in an SVG animation value fails when the view loads`() {
        listOf(
            "<svg><a><animate attributeName=\"href\" values=\"{{ u }}\"/></a></svg>",
            "<svg><a><set attributeName=\"href\" to=\"{{ u }}\"/></a></svg>",
            "<svg><a><animate attributeName=\"xlink:href\" from=\"/a\" to=\"{{ u }}\"/></a></svg>",
            "<svg><rect><animate attributeName=\"width\" by=\"{{ u }}\"/></rect></svg>",
            "<svg><a><SET attributeName=\"href\" TO=\"{{ u }}\"/></a></svg>",
        ).forEach { view ->
            assertFailsWith<SiluetViewException>(view) { render(view, mapOf("u" to "javascript:alert(1)")) }
                .assertMessageContains("can't be printed in")
        }
    }

    @Test
    fun `rawHTML prints an SVG animation value as it is`() {
        assertEquals(
            "<svg><rect><animate attributeName=\"opacity\" values=\"0;1\"/></rect></svg>",
            render("<svg><rect><animate attributeName=\"opacity\" values=\"{{ v | rawHTML }}\"/></rect></svg>", mapOf("v" to "0;1")),
        )
    }

    @Test
    fun `other attributes of SVG animations print as usual`() {
        assertEquals(
            "<svg><rect><animate attributeName=\"opacity\" dur=\"2s\" to=\"0\"/></rect></svg>",
            render("<svg><rect><animate attributeName=\"opacity\" dur=\"{{ d }}\" to=\"0\"/></rect></svg>", mapOf("d" to "2s")),
        )
    }
}
