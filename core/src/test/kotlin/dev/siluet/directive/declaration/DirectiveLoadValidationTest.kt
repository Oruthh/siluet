package dev.siluet.directive.declaration

import dev.siluet.SiluetConfig
import dev.siluet.support.declaredError
import dev.siluet.support.renderDeclared
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

/**
 * Names and numbers of directive arguments are checked when a view is loaded, against the declared signature: unknown
 * directives, unknown named arguments (with a hint for a close name), missing required arguments and too many
 * positional arguments fail even in parts of the view that are never rendered.
 */
class DirectiveLoadValidationTest {

    private enum class AlertType { INFO, WARNING, ERROR }

    private val directives: SiluetConfig.() -> Unit = {
        directive("alert") {
            val type = named("type", default = AlertType.INFO)
            val dismissible = named("dismissible", default = false)
            apply { body, _, out -> out.append("[${args[type]}/${args[dismissible]}:${body?.invoke() ?: ""}]") }
        }
        directive("excerpt") {
            val text = positional<String>("text")
            val length = positional("length", default = 10)
            apply { _, _, out -> out.append(args[text].take(args[length])) }
        }
        directive("link") {
            val href = named<String>("href")
            apply { _, _, out -> out.append("<a href=\"${args[href]}\"></a>") }
        }
    }

    private fun error(layout: String, components: Map<String, String> = emptyMap()) =
        declaredError(layout, mapOf("text" to "abc", "empty" to emptyList<Int>()), components, directives)

    // --- unknown names ---------------------------------------------------------------------------

    @Test
    fun `unknown named argument suggests a close declared name`() {
        assertEquals(
            "Directive 'alert': unknown argument 'tpye', did you mean 'type'? at memory:layouts/main.html:1:5",
            error("""<p>@alert(tpye = "error")</p>""")
        )
    }

    @Test
    fun `unknown named argument without a close name`() {
        assertEquals(
            "Directive 'alert': unknown argument 'color' at memory:layouts/main.html:1:2",
            error("""@alert(color = "red")""")
        )
    }

    @Test
    fun `positional parameter cannot be passed by name`() {
        assertEquals(
            "Directive 'excerpt': unknown argument 'text' at memory:layouts/main.html:1:2",
            error("@excerpt(text = text)")
        )
    }

    @Test
    fun `unknown directive fails when the view is loaded`() {
        assertEquals(
            "Directive 'alret' is not registered at memory:layouts/main.html:1:17",
            error("@if(false) {<b>@alret()</b>}")
        )
    }

    @Test
    fun `unknown directive inside the block of another directive`() {
        assertEquals(
            "Directive 'missing' is not registered at memory:layouts/main.html:2:4",
            error("@alert() {\n  @missing()\n}")
        )
    }

    // --- counts ----------------------------------------------------------------------------------

    @Test
    fun `missing required positional argument`() {
        assertEquals("Directive 'excerpt': missing argument 'text' at memory:layouts/main.html:1:2", error("@excerpt()"))
    }

    @Test
    fun `missing required named argument`() {
        assertEquals("Directive 'link': missing argument 'href' at memory:layouts/main.html:1:2", error("@link()"))
    }

    @Test
    fun `too many positional arguments`() {
        assertEquals(
            "Directive 'excerpt': too many arguments: expected at most 2, got 3 at memory:layouts/main.html:1:2",
            error("@excerpt(text, 2, 3)")
        )
    }

    @Test
    fun `directive without positional parameters takes no positional arguments`() {
        assertEquals(
            "Directive 'alert': too many arguments: expected at most 0, got 1 at memory:layouts/main.html:1:2",
            error("""@alert("warning")""")
        )
    }

    // --- where it is checked ---------------------------------------------------------------------

    @Test
    fun `call in an else branch that is never rendered is checked`() {
        assertEquals(
            "Directive 'link': missing argument 'href' at memory:layouts/main.html:1:24",
            error("@if(true) {ok} @else {@link()}")
        )
    }

    @Test
    fun `call in a loop over an empty list is checked`() {
        assertEquals(
            "Directive 'link': missing argument 'href' at memory:layouts/main.html:1:23",
            error("@for(item in empty) {@link()}")
        )
    }

    @Test
    fun `call in a component is checked`() {
        assertEquals(
            "Directive 'excerpt': missing argument 'text' at memory:components/teaser.html:1:5",
            error("""@component("teaser")""", components = mapOf("teaser" to "<p>@excerpt()</p>"))
        )
    }

    @Test
    fun `valid calls render`() {
        assertEquals(
            "[WARNING/true:x]ab<a href=\"/\"></a>",
            renderDeclared(
                """@alert(type = "warning", dismissible = true) {x}@excerpt(text, 2)@link(href = "/")""",
                mapOf("text" to "abc"),
                configure = directives,
            )
        )
    }
}
