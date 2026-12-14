package dev.siluet

import dev.siluet.exception.SiluetSecurityException
import dev.siluet.exception.SiluetViewException
import dev.siluet.html.asSafeHTML
import dev.siluet.security.annotation.SiluetModel
import dev.siluet.support.InMemorySiluetAssetLoader
import dev.siluet.theme.SiluetTheme
import org.junit.jupiter.api.Test
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@SiluetModel
data class AttributeField(val label: String)

enum class AttributeMode { COMPACT }

/**
 * Printing values in tags and attribute values:
 * - a print in an attribute value without quotes fails when the view loads,
 * - in a quoted value the delimiting quote is always escaped, also for `SafeHTML`,
 * - a print inside a tag renders attributes: names from text, `name="value"` pairs from a map, `SafeHTML` as it is.
 *   The attributes get a leading space unless the print already follows whitespace in the view.
 */
class SiluetAttributePrintingTest {

    private fun theme(
        layout: String,
        components: Map<String, String> = emptyMap(),
        configure: SiluetConfig.() -> Unit = {},
    ): SiluetTheme =
        Siluet {
            defaultLocale = Locale.ENGLISH
            configure()
        }.theme {
            assetLoader = InMemorySiluetAssetLoader(
                components + mapOf(
                    "locales/en.json" to """{ "tooltip": "Click {name}" }""",
                    "templates/home.json" to """{ "layout": "main" }""",
                    "layouts/main.html" to layout,
                )
            )
        }

    private fun render(
        layout: String,
        model: Map<String, Any?> = emptyMap(),
        components: Map<String, String> = emptyMap(),
        configure: SiluetConfig.() -> Unit = {},
    ): String = theme(layout, components, configure).render("home", model)

    private fun strict(layout: String, model: Map<String, Any?> = emptyMap()): String =
        render(layout, model) { strictMode = true }

    private fun loadError(layout: String, model: Map<String, Any?> = emptyMap()): SiluetViewException =
        assertFailsWith<SiluetViewException> { render(layout, model) }

    private fun SiluetViewException.assertAt(line: Int, column: Int) {
        assertEquals("memory:layouts/main.html", sourceLocation.filePath)
        assertEquals(line to column, sourceLocation.line to sourceLocation.column, "Unexpected location: $message")
    }

    // --- unquoted attribute values ---------------------------------------------------------------

    @Test
    fun `print as a whole unquoted attribute value fails when the view loads`() {
        val exception = loadError("<div class={{ label }}>x</div>", mapOf("label" to "btn"))

        assertTrue(exception.message.orEmpty().contains("must be quoted"), "Unexpected message: ${exception.message}")
        exception.assertAt(1, 12)
    }

    @Test
    fun `print at the end of an unquoted attribute value fails when the view loads`() {
        loadError("<div class=btn-{{ variant }}>x</div>", mapOf("variant" to "primary")).assertAt(1, 16)
    }

    @Test
    fun `print in the middle of an unquoted attribute value fails when the view loads`() {
        loadError("<div class=btn-{{ variant }}-lg>x</div>", mapOf("variant" to "primary")).assertAt(1, 16)
    }

    @Test
    fun `print after whitespace following the equals sign fails when the view loads`() {
        loadError("<div class= {{ label }}>x</div>", mapOf("label" to "btn")).assertAt(1, 13)
    }

    @Test
    fun `unquoted value is rejected even when the print is never rendered`() {
        loadError("@if(false) { <div class={{ label }}>x</div> }").assertAt(1, 25)
    }

    @Test
    fun `unquoted value is rejected on a later line with its location`() {
        loadError("<p>ok</p>\n<p>\n  <a href=/x/{{ id }}>x</a>\n</p>", mapOf("id" to 1)).assertAt(3, 14)
    }

    @Test
    fun `static unquoted attribute values keep working`() {
        assertEquals("""<input type=text name=q value="x">""", render("""<input type=text name=q value="{{ v }}">""", mapOf("v" to "x")))
    }

    // --- quoted attribute values -----------------------------------------------------------------

    @Test
    fun `text in a double-quoted value is escaped`() {
        val rendered = render("""<p title="{{ v }}">x</p>""", mapOf("v" to """say "hi" & 'bye' <b>"""))

        assertEquals("""<p title="say &quot;hi&quot; &amp; &#39;bye&#39; &lt;b&gt;">x</p>""", rendered)
    }

    @Test
    fun `text in a single-quoted value is escaped`() {
        val rendered = render("""<p title='{{ v }}'>x</p>""", mapOf("v" to """say "hi" & 'bye'"""))

        assertEquals("""<p title='say &quot;hi&quot; &amp; &#39;bye&#39;'>x</p>""", rendered)
    }

    @Test
    fun `SafeHTML in a double-quoted value has its double quotes escaped`() {
        val rendered = render("""<p title="{{ v }}">x</p>""", mapOf("v" to """Click "Save" <b>now</b> it's""".asSafeHTML()))

        assertEquals("""<p title="Click &quot;Save&quot; <b>now</b> it's">x</p>""", rendered)
    }

    @Test
    fun `SafeHTML in a single-quoted value has its single quotes escaped`() {
        val rendered = render("""<p title='{{ v }}'>x</p>""", mapOf("v" to """Click "Save" it's""".asSafeHTML()))

        assertEquals("""<p title='Click "Save" it&#39;s'>x</p>""", rendered)
    }

    @Test
    fun `rawHTML cannot break a quoted value`() {
        val rendered = render("""<p title="{{ v | rawHTML }}">x</p>""", mapOf("v" to """a" onmouseover="alert(1)"""))

        assertEquals("""<p title="a&quot; onmouseover=&quot;alert(1)">x</p>""", rendered)
    }

    @Test
    fun `translation returning SafeHTML cannot break a quoted value`() {
        val rendered = render(
            """<button title="{{ "tooltip" | t(name = name) }}">x</button>""",
            mapOf("name" to """<b>"Save"</b>""".asSafeHTML()),
        )

        assertEquals("""<button title="Click <b>&quot;Save&quot;</b>">x</button>""", rendered)
    }

    @Test
    fun `print among static text in a quoted value is escaped the same way`() {
        assertEquals("""<a href="/p/a&quot;b?x=1">x</a>""", render("""<a href="/p/{{ v }}?x=1">x</a>""", mapOf("v" to "a\"b")))
    }

    @Test
    fun `SafeHTML in content keeps its quotes`() {
        assertEquals("""<p>Say "hi" it's</p>""", render("<p>{{ v }}</p>", mapOf("v" to """Say "hi" it's""".asSafeHTML())))
    }

    // --- prints inside a tag: names ----------------------------------------------------------------

    @Test
    fun `text inside a tag prints an attribute name`() {
        assertEquals("<input required>", render("<input {{ flags }}>", mapOf("flags" to "required")))
    }

    @Test
    fun `text inside a tag prints several attribute names`() {
        assertEquals("<input required disabled>", render("<input {{ flags }}>", mapOf("flags" to "  required \n disabled ")))
    }

    @Test
    fun `whitespace before the print is kept and not doubled`() {
        assertEquals("<input   required>", render("<input   {{ flags }}>", mapOf("flags" to "required")))
        assertEquals("<input\nrequired>", render("<input\n{{ flags }}>", mapOf("flags" to "required")))
    }

    @Test
    fun `print right after the tag name gets a leading space`() {
        assertEquals("<input required>", render("<input{{ flags }}>", mapOf("flags" to "required")))
    }

    @Test
    fun `print right after a quoted value gets a leading space`() {
        assertEquals("""<a href="/x" download>x</a>""", render("""<a href="/x"{{ flags }}>x</a>""", mapOf("flags" to "download")))
    }

    @Test
    fun `print before a self-closing end keeps it`() {
        assertEquals("<input required/>", render("<input {{ flags }}/>", mapOf("flags" to "required")))
    }

    @Test
    fun `attribute names with dashes, colons, dots and underscores are valid`() {
        val names = "data-id aria-hidden xml:lang v.model _private x1"

        assertEquals("<div $names>", strict("<div {{ names }}>", mapOf("names" to names)))
    }

    @Test
    fun `null, empty and blank text inside a tag print nothing`() {
        assertEquals("<input>", render("<input{{ a }}>", mapOf("a" to null)))
        assertEquals("<input>", render("<input{{ a }}>", mapOf("a" to "")))
        assertEquals("<input>", render("<input{{ a }}>", mapOf("a" to "   ")))
    }

    @Test
    fun `invalid attribute name fails in strict mode`() {
        val exception = assertFailsWith<SiluetViewException> {
            strict("<input {{ flags }}>", mapOf("flags" to "required onmouseover=alert(1)"))
        }

        assertTrue(exception.message.orEmpty().contains("Invalid attribute name"), "Unexpected message: ${exception.message}")
        assertNotNull(exception.sourceLocation)
    }

    @Test
    fun `invalid attribute name is skipped without strict mode`() {
        val rendered = render("<input {{ flags }}>", mapOf("flags" to """required onmouseover=alert(1) x"y 1st disabled"""))

        assertEquals("<input required disabled>", rendered)
    }

    @Test
    fun `text that only has invalid names prints nothing without strict mode`() {
        assertEquals("<input>", render("<input{{ flags }}>", mapOf("flags" to "a=b")))
    }

    // --- prints inside a tag: maps -----------------------------------------------------------------

    @Test
    fun `map inside a tag prints name and value pairs in order`() {
        val attributes = linkedMapOf("target" to "_blank", "rel" to "noopener", "title" to "Shop")

        assertEquals(
            """<a target="_blank" rel="noopener" title="Shop">x</a>""",
            render("<a {{ attributes }}>x</a>", mapOf("attributes" to attributes)),
        )
    }

    @Test
    fun `map values are escaped`() {
        val rendered = render("<p {{ a }}>x</p>", mapOf("a" to mapOf("title" to """a" onclick="x' <b> &""")))

        assertEquals("""<p title="a&quot; onclick=&quot;x&#39; &lt;b&gt; &amp;">x</p>""", rendered)
    }

    @Test
    fun `boolean map values print the bare name or nothing`() {
        val attributes = linkedMapOf("download" to true, "hidden" to false, "data-x" to "1")

        assertEquals("""<a download data-x="1">x</a>""", render("<a {{ a }}>x</a>", mapOf("a" to attributes)))
    }

    @Test
    fun `null map values are omitted`() {
        assertEquals("""<p data-y="2">x</p>""", render("<p {{ a }}>x</p>", mapOf("a" to linkedMapOf("data-x" to null, "data-y" to 2))))
    }

    @Test
    fun `numbers and enums in map values print their text`() {
        val attributes = linkedMapOf("maxlength" to 30, "step" to 0.5, "data-mode" to AttributeMode.COMPACT)

        assertEquals(
            """<input maxlength="30" step="0.5" data-mode="COMPACT">""",
            render("<input {{ a }}>", mapOf("a" to attributes)),
        )
    }

    @Test
    fun `SafeHTML map value is not escaped except for double quotes`() {
        val attributes = mapOf("title" to """<b>"x"</b> it's""".asSafeHTML())

        assertEquals("""<p title="<b>&quot;x&quot;</b> it's">x</p>""", render("<p {{ a }}>x</p>", mapOf("a" to attributes)))
    }

    @Test
    fun `object map value is not printed`() {
        val exception = assertFailsWith<SiluetSecurityException> {
            render("<p {{ a }}>x</p>", mapOf("a" to mapOf("title" to AttributeField("secret"))))
        }

        val message = exception.message.orEmpty()
        assertTrue(message.contains(AttributeField::class.java.name), "Message should name the value's class: $message")
        assertFalse(message.contains("secret"), "Message must not contain the value: $message")
    }

    @Test
    fun `empty map prints nothing`() {
        assertEquals("<input>", render("<input{{ a }}>", mapOf("a" to emptyMap<String, Any?>())))
    }

    @Test
    fun `map with only false and null values prints nothing`() {
        assertEquals("<input>", render("<input{{ a }}>", mapOf("a" to mapOf("hidden" to false, "data-x" to null))))
    }

    @Test
    fun `invalid map key fails in strict mode`() {
        val exception = assertFailsWith<SiluetViewException> {
            strict("<p {{ a }}>x</p>", mapOf("a" to mapOf("x onmouseover" to "1")))
        }

        assertTrue(exception.message.orEmpty().contains("Invalid attribute name"), "Unexpected message: ${exception.message}")
    }

    @Test
    fun `invalid map key is skipped without strict mode`() {
        val attributes = linkedMapOf("x onmouseover" to "1", "a=b" to "2", "" to "3", "data-ok" to "4")

        assertEquals("""<p data-ok="4">x</p>""", render("<p {{ a }}>x</p>", mapOf("a" to attributes)))
    }

    @Test
    fun `map key that is not text is an invalid name`() {
        assertEquals("""<p data-ok="1">x</p>""", render("<p {{ a }}>x</p>", mapOf("a" to linkedMapOf(1 to "x", "data-ok" to "1"))))
        assertFailsWith<SiluetViewException> { strict("<p {{ a }}>x</p>", mapOf("a" to mapOf(1 to "x"))) }
    }

    // --- prints inside a tag: attributes with their own rules --------------------------------------

    /** Renders [attributes] inside a tag and returns the message of the rejection, which names the attribute. */
    private fun rejected(attributes: Map<String, Any?>, configure: SiluetConfig.() -> Unit = {}): String {
        val name = attributes.keys.first()
        val exception = assertFailsWith<SiluetSecurityException>("Expected '$name' to be rejected") {
            render("<a {{ a }}>x</a>", mapOf("a" to attributes), configure = configure)
        }
        val message = exception.message.orEmpty()
        assertTrue(message.contains("'$name'"), "Message should name the attribute: $message")
        return message
    }

    @Test
    fun `event handler attributes are rejected in maps`() {
        rejected(mapOf("onclick" to "alert(1)"))
        rejected(mapOf("ONMOUSEOVER" to "alert(1)"))
    }

    @Test
    fun `style and srcdoc are rejected in maps`() {
        rejected(mapOf("style" to "color:red"))
        rejected(mapOf("srcdoc" to "<p>x</p>"))
    }

    @Test
    fun `URL attributes are rejected in maps`() {
        listOf("href", "src", "action", "formaction", "poster", "srcset", "xlink:href", "HREF").forEach { name ->
            rejected(mapOf(name to "https://example.com"))
        }
    }

    @Test
    fun `rejected attributes fail without strict mode and with SafeHTML values too`() {
        rejected(mapOf("onclick" to "alert(1)".asSafeHTML())) { strictMode = false }
    }

    @Test
    fun `rejected attribute names are allowed as bare names`() {
        assertEquals("<a href download>x</a>", render("<a {{ flags }}>x</a>", mapOf("flags" to "href download")))
    }

    @Test
    fun `rejected attribute error points at the print`() {
        val exception = assertFailsWith<SiluetSecurityException> {
            render("<p>\n  <a {{ a }}>x</a></p>", mapOf("a" to mapOf("href" to "javascript:alert(1)")))
        }

        val location = assertNotNull(exception.sourceLocation)
        assertEquals(2, location.line)
    }

    // --- prints inside a tag: other values ---------------------------------------------------------

    @Test
    fun `SafeHTML inside a tag is printed as it is`() {
        assertEquals("""<input data-x="1" required>""", render("<input {{ a }}>", mapOf("a" to """data-x="1" required""".asSafeHTML())))
    }

    @Test
    fun `other values inside a tag fail the render`() {
        listOf(42, true, AttributeMode.COMPACT, listOf("required"), AttributeField("x")).forEach { value ->
            val exception = assertFailsWith<SiluetViewException>("Expected ${value::class.simpleName} to fail") {
                render("<input {{ a }}>", mapOf("a" to value))
            }
            assertTrue(
                exception.message.orEmpty().contains("Only attribute names, a map of attributes or SafeHTML can be printed inside a tag"),
                "Unexpected message: ${exception.message}",
            )
        }
    }

    @Test
    fun `other values inside a tag fail without strict mode too`() {
        assertFailsWith<SiluetViewException> { render("<input {{ a }}>", mapOf("a" to 42)) { strictMode = false } }
    }

    @Test
    fun `filters apply before the value is printed inside a tag`() {
        assertEquals("<input required>", render("<input {{ flags | lowercase }}>", mapOf("flags" to "REQUIRED")))
    }

    @Test
    fun `print inside a directive block inside a tag follows the tag rules`() {
        val rendered = render("<a @if(external) { {{ a }} }>x</a>", mapOf("external" to true, "a" to mapOf("target" to "_blank")))

        assertEquals("""<a  target="_blank" >x</a>""", rendered)
    }

    @Test
    fun `component passes attributes through to its tag`() {
        val rendered = render(
            """@component("field", name = "email", attributes = attributes)""",
            mapOf("attributes" to linkedMapOf("autocomplete" to "email", "required" to true)),
            components = mapOf("components/field.html" to """<input name="{{ name }}" {{ attributes }}>"""),
        )

        assertEquals("""<input name="email" autocomplete="email" required>""", rendered)
    }

    @Test
    fun `directives inside tags keep working`() {
        assertEquals("<input  checked >", render("<input @if(checked) { checked }>", mapOf("checked" to true)))
    }

    // --- prints inside a tag next to an attribute name: rejected at load ---------------------------

    @Test
    fun `print glued to the end of an attribute name fails when the view loads`() {
        loadError("""<div data-{{ key }}="x">y</div>""", mapOf("key" to "id")).assertAt(1, 11)
    }

    @Test
    fun `print followed by an equals sign fails when the view loads`() {
        loadError("""<div {{ name }}="x">y</div>""", mapOf("name" to "title")).assertAt(1, 6)
        loadError("""<div {{ name }} = "x">y</div>""", mapOf("name" to "title")).assertAt(1, 6)
    }

    @Test
    fun `print glued to the start of an attribute name fails when the view loads`() {
        loadError("""<div {{ name }}x>y</div>""", mapOf("name" to "title")).assertAt(1, 6)
    }

    @Test
    fun `print separated from attributes by whitespace is allowed`() {
        assertEquals("""<div class="a" hidden title="t">y</div>""", render("""<div class="a" {{ f }} title="t">y</div>""", mapOf("f" to "hidden")))
    }
}
