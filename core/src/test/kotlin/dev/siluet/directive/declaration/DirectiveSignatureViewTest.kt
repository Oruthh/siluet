package dev.siluet.directive.declaration

import dev.siluet.Siluet
import dev.siluet.SiluetConfig
import dev.siluet.declaration.Args
import dev.siluet.declaration.Signature
import dev.siluet.directive.DirectiveBodyUsage
import dev.siluet.directive.SiluetDirective
import dev.siluet.plugin.SiluetPlugin
import dev.siluet.render.RenderContext
import org.junit.jupiter.api.Test
import kotlin.reflect.typeOf
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

private enum class Tone { NEUTRAL, VERY_LOUD }

/** Class form with a description and no block. */
private class DividerDirective : SiluetDirective(body = DirectiveBodyUsage.NONE) {
    override val description = "A horizontal rule."

    override fun apply(args: Args, body: (() -> String)?, renderContext: RenderContext, out: Appendable) {
        out.append("<hr>")
    }
}

private object ToolsPlugin : SiluetPlugin<Unit> {
    override fun install(builder: SiluetConfig, configure: Unit.() -> Unit) {
        builder.directive("badge") { apply { _, _, _ -> } }
    }
}

/**
 * The signatures of registered custom directives are readable from the engine and from the configuration, for docs
 * and editor tooling. Built-in directives are language constructs and are not listed.
 */
class DirectiveSignatureViewTest {

    private val siluet = Siluet {
        directive("alert") {
            description = "A highlighted message box."
            body = DirectiveBodyUsage.REQUIRED
            positional<String>("title") { description = "Shown in bold." }
            positional("icon", default = "info")
            named("tone", default = Tone.NEUTRAL) { description = "How loud." }
            named<Int?>("timeout", default = null)
            apply { _, _, _ -> }
        }
        directive("divider", DividerDirective())
        install(ToolsPlugin)
    }

    private val alert = siluet.directives.getValue("alert")

    @Test
    fun `engine lists registered directives by name`() {
        assertEquals(setOf("alert", "divider", "badge"), siluet.directives.keys)
        assertEquals("alert", alert.name)
    }

    @Test
    fun `built-in directives are not listed`() {
        assertTrue(listOf("if", "else", "for", "component", "sections", "paginate", "schema").none { it in Siluet { }.directives })
        assertEquals(emptyMap(), Siluet { }.directives)
    }

    @Test
    fun `configuration lists the same signatures`() {
        val config = SiluetConfig().apply { directive("divider", DividerDirective()) }

        assertEquals(siluet.directives.getValue("divider"), config.directives.getValue("divider"))
    }

    @Test
    fun `directive signature is a signature`() {
        assertIs<Signature>(alert)
    }

    @Test
    fun `descriptions of the directive`() {
        assertEquals("A highlighted message box.", alert.description)
        assertEquals("A horizontal rule.", siluet.directives.getValue("divider").description)
        assertNull(siluet.directives.getValue("badge").description)
    }

    @Test
    fun `block usage`() {
        assertEquals(DirectiveBodyUsage.REQUIRED, alert.body)
        assertEquals(DirectiveBodyUsage.NONE, siluet.directives.getValue("divider").body)
        assertEquals(DirectiveBodyUsage.OPTIONAL, siluet.directives.getValue("badge").body)
    }

    @Test
    fun `owner is the plugin or null for the application`() {
        assertNull(alert.owner)
        assertEquals("ToolsPlugin", siluet.directives.getValue("badge").owner)
    }

    @Test
    fun `positional and named parameters in declaration order`() {
        assertEquals(listOf("title", "icon"), alert.positional.map { it.name })
        assertEquals(listOf("tone", "timeout"), alert.named.map { it.name })
        assertNull(alert.namedRest)
    }

    @Test
    fun `parameters are described like parameters of filters`() {
        val title = alert.positional[0]
        assertEquals(typeOf<String>(), title.type)
        assertTrue(title.required)
        assertEquals("Shown in bold.", title.description)

        val icon = alert.positional[1]
        assertEquals(false, icon.required)
        assertEquals("info", icon.default)
        assertEquals("\"info\"", icon.defaultText)

        val tone = alert.named[0]
        assertEquals(Tone.NEUTRAL, tone.default)
        assertEquals(listOf("neutral", "veryLoud"), tone.allowedValues)
        assertEquals("\"neutral\"", tone.defaultText)

        val timeout = alert.named[1]
        assertEquals(typeOf<Int?>(), timeout.type)
        assertEquals("null", timeout.defaultText)
    }

    @Test
    fun `directive without parameters has empty lists`() {
        val divider = siluet.directives.getValue("divider")

        assertEquals(emptyList(), divider.positional)
        assertEquals(emptyList(), divider.named)
        assertNull(divider.namedRest)
    }
}
