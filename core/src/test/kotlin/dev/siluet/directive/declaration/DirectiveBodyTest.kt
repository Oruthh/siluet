package dev.siluet.directive.declaration

import dev.siluet.SiluetConfig
import dev.siluet.directive.DirectiveBodyUsage
import dev.siluet.support.declaredError
import dev.siluet.support.renderDeclared
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

/**
 * A directive declares whether it takes a block with [DirectiveBodyUsage]; a call that doesn't match fails when the view is
 * loaded, even in parts of the view that are never rendered.
 */
class DirectiveBodyTest {

    private val directives: SiluetConfig.() -> Unit = {
        directive("card") {
            body = DirectiveBodyUsage.REQUIRED
            apply { body, _, out -> out.append("<div>${body!!()}</div>") }
        }
        directive("divider") {
            body = DirectiveBodyUsage.NONE
            apply { body, _, out -> out.append(if (body == null) "<hr>" else "body!") }
        }
        directive("note") {
            apply { body, _, out -> out.append(body?.invoke() ?: "-") }
        }
    }

    private fun render(layout: String) = renderDeclared(layout, configure = directives)

    private fun error(layout: String) = declaredError(layout, configure = directives)

    @Test
    fun `required block is passed`() {
        assertEquals("<div><p>Hi</p></div>", render("@card() {<p>Hi</p>}"))
    }

    @Test
    fun `missing required block fails when the view is loaded`() {
        assertEquals("Directive 'card': requires a block at memory:layouts/main.html:1:5", error("<p>@card()</p>"))
    }

    @Test
    fun `empty block counts as a block`() {
        assertEquals("<div></div>", render("@card() {}"))
    }

    @Test
    fun `directive without a block`() {
        assertEquals("<hr>", render("@divider()"))
    }

    @Test
    fun `block given to a directive that takes none fails when the view is loaded`() {
        assertEquals("Directive 'divider': takes no block at memory:layouts/main.html:1:2", error("@divider() {<p>x</p>}"))
    }

    @Test
    fun `optional block is the default`() {
        assertEquals("<b>x</b>|-", render("@note() {<b>x</b>}|@note()"))
    }

    @Test
    fun `block is checked in a branch that is never rendered`() {
        assertEquals(
            "Directive 'card': requires a block at memory:layouts/main.html:1:17",
            error("@if(false) {<i>@card()</i>}")
        )
    }

    @Test
    fun `block is checked inside the block of another directive`() {
        assertEquals(
            "Directive 'divider': takes no block at memory:layouts/main.html:2:4",
            error("@note() {\n  @divider() { x }\n}")
        )
    }

    @Test
    fun `block is checked in a component`() {
        val exception = declaredError(
            "@component(\"box\")",
            components = mapOf("box" to "<div>@card()</div>"),
            configure = directives,
        )

        assertEquals("Directive 'card': requires a block at memory:components/box.html:1:7", exception)
    }

    @Test
    fun `argument errors are reported before block errors`() {
        val exception = declaredError("@card(1)") {
            directive("card") {
                body = DirectiveBodyUsage.REQUIRED
                apply { _, _, _ -> }
            }
        }

        assertEquals("Directive 'card': too many arguments: expected at most 0, got 1 at memory:layouts/main.html:1:2", exception)
    }
}
