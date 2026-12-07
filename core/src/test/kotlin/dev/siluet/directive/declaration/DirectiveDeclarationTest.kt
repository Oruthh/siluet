package dev.siluet.directive.declaration

import dev.siluet.Siluet
import dev.siluet.SiluetConfig
import dev.siluet.declaration.Args
import dev.siluet.directive.DirectiveBodyUsage
import dev.siluet.directive.SiluetDirective
import dev.siluet.plugin.SiluetPlugin
import dev.siluet.render.RenderContext
import dev.siluet.render.attribute.RenderAttributeKey
import dev.siluet.support.InMemorySiluetAssetLoader
import dev.siluet.support.renderDeclared
import org.junit.jupiter.api.Test
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

private enum class AlertType { INFO, WARNING, ERROR }

/** Class form: a positional and a named parameter, a required block. */
private class AlertDirective : SiluetDirective(body = DirectiveBodyUsage.REQUIRED) {
    override val description = "A highlighted message box."
    private val type = positional("type", default = AlertType.INFO)
    private val title = named<String?>("title", default = null)

    override fun apply(args: Args, body: (() -> String)?, renderContext: RenderContext, out: Appendable) {
        out.append("""<div class="alert alert-${args[type].name.lowercase()}">""")
        args[title]?.let { out.append("<b>$it</b>") }
        out.append(body!!())
        out.append("</div>")
    }
}

private object BadgePlugin : SiluetPlugin<Unit> {
    override fun install(builder: SiluetConfig, configure: Unit.() -> Unit) {
        builder.directive("badge") {
            val label = positional<String>("label")
            apply { _, _, out -> out.append("[${args[label]}]") }
        }
    }
}

private val Tenant = RenderAttributeKey<String>("tenant")

/**
 * Custom directives declare their parameters and whether they take a block, in the short form
 * (`directive(name) { ... }`) or as a [SiluetDirective] subclass, and receive typed arguments.
 */
class DirectiveDeclarationTest {

    @Test
    fun `short form without parameters`() {
        val html = renderDeclared("<hr>@divider()<hr>") {
            directive("divider") {
                apply { _, _, out -> out.append("<span>-</span>") }
            }
        }

        assertEquals("<hr><span>-</span><hr>", html)
    }

    @Test
    fun `short form with a required positional and an optional named parameter`() {
        val html = renderDeclared("""@price(amount, currency = "EUR")|@price(amount)""", mapOf("amount" to 12)) {
            directive("price") {
                val amount = positional<Int>("amount")
                val currency = named("currency", default = "PLN")
                apply { _, _, out -> out.append("${args[amount] * 2} ${args[currency]}") }
            }
        }

        assertEquals("24 EUR|24 PLN", html)
    }

    @Test
    fun `optional positional parameter takes its default when omitted`() {
        val html = renderDeclared("@stars(3) @stars()") {
            directive("stars") {
                val count = positional("count", default = 1)
                apply { _, _, out -> out.append("*".repeat(args[count])) }
            }
        }

        assertEquals("*** *", html)
    }

    @Test
    fun `required named parameter`() {
        val html = renderDeclared("""@icon(name = "home")""") {
            directive("icon") {
                val name = named<String>("name")
                apply { _, _, out -> out.append("<i class=\"icon-${args[name]}\"></i>") }
            }
        }

        assertEquals("""<i class="icon-home"></i>""", html)
    }

    @Test
    fun `apply receives the rendered body`() {
        val html = renderDeclared("@upper() {<p>{{ name }}</p>}", mapOf("name" to "Jane")) {
            directive("upper") {
                apply { body, _, out -> out.append(body?.invoke()?.uppercase() ?: "-") }
            }
        }

        assertEquals("<P>JANE</P>", html)
    }

    @Test
    fun `body is null without a block`() {
        val html = renderDeclared("@upper()") {
            directive("upper") {
                apply { body, _, out -> out.append(body?.invoke() ?: "no block") }
            }
        }

        assertEquals("no block", html)
    }

    @Test
    fun `apply receives the render context`() {
        val siluet = Siluet {
            directive("tenant") {
                apply { _, context, out -> out.append(context.attributes[Tenant] ?: "-") }
            }
        }
        val html = siluet.theme {
            assetLoader = InMemorySiluetAssetLoader(
                mapOf("templates/home.json" to """{ "layout": "main" }""", "layouts/main.html" to "@tenant()")
            )
            defaultLocale = Locale.ENGLISH
        }.render("home") { attributes { this[Tenant] = "acme" } }

        assertEquals("acme", html)
    }

    @Test
    fun `short form can be registered by a plugin`() {
        assertEquals("[new]", renderDeclared("""@badge("new")""") { install(BadgePlugin) })
    }

    @Test
    fun `class form with parameters and a block`() {
        val html = renderDeclared("""@alert("warning", title = "Heads up") {<p>Soon</p>}@alert() {x}""") {
            directive("alert", AlertDirective())
        }

        assertEquals(
            """<div class="alert alert-warning"><b>Heads up</b><p>Soon</p></div><div class="alert alert-info">x</div>""",
            html
        )
    }

    @Test
    fun `short and class forms produce equal signatures`() {
        val siluet = Siluet {
            directive("short") {
                description = "A highlighted message box."
                body = DirectiveBodyUsage.REQUIRED
                positional("type", default = AlertType.INFO)
                named<String?>("title", default = null)
                apply { _, _, _ -> }
            }
            directive("long", AlertDirective())
        }

        val short = siluet.directives.getValue("short")
        val long = siluet.directives.getValue("long")
        assertEquals(long.description, short.description)
        assertEquals(long.positional, short.positional)
        assertEquals(long.named, short.named)
        assertEquals(long.body, short.body)
    }

    @Test
    fun `one instance can be registered under two names`() {
        val alert = AlertDirective()
        val html = renderDeclared("@alert() {a}|@notice() {b}") {
            directive("alert", alert)
            directive("notice", alert)
        }

        assertEquals("""<div class="alert alert-info">a</div>|<div class="alert alert-info">b</div>""", html)
    }

    // --- registration errors ---------------------------------------------------------------------

    @Test
    fun `short form without apply fails at registration`() {
        val exception = assertFailsWith<IllegalArgumentException> {
            Siluet {
                directive("nothing") {
                    named("x", default = 1)
                }
            }
        }

        assertEquals("Directive 'nothing' has no apply block", exception.message)
    }

    @Test
    fun `required positional parameter after an optional one fails at registration`() {
        val exception = assertFailsWith<IllegalArgumentException> {
            Siluet {
                directive("range") {
                    positional("from", default = 0)
                    positional<Int>("to")
                    apply { _, _, _ -> }
                }
            }
        }

        assertEquals("Directive 'range': required positional parameter 'to' follows an optional one", exception.message)
    }

    @Test
    fun `parameter declared twice fails at registration`() {
        val exception = assertFailsWith<IllegalArgumentException> {
            Siluet {
                directive("pad") {
                    positional<Int>("width")
                    named("width", default = 10)
                    apply { _, _, _ -> }
                }
            }
        }

        assertEquals("Directive 'pad': parameter 'width' is declared twice", exception.message)
    }

    @Test
    fun `parameter type with a type argument fails at registration`() {
        val exception = assertFailsWith<IllegalArgumentException> {
            Siluet {
                directive("menu") {
                    named<List<String>>("items")
                    apply { _, _, _ -> }
                }
            }
        }

        assertEquals(
            "Directive 'menu': type arguments are not supported yet, declare parameter 'items' as List<*> and check the elements in the directive",
            exception.message
        )
    }

    @Test
    fun `star-projected types are allowed`() {
        val html = renderDeclared("@count(items)", mapOf("items" to listOf(1, 2, 3))) {
            directive("count") {
                val items = positional<List<*>>("items")
                apply { _, _, out -> out.append(args[items].size.toString()) }
            }
        }

        assertEquals("3", html)
    }

    @Test
    fun `registration error comes from the configuration, before any theme`() {
        assertFailsWith<IllegalArgumentException> {
            SiluetConfig().directive("range") {
                positional("from", default = 0)
                positional<Int>("to")
                apply { _, _, _ -> }
            }
        }
    }

    @Test
    fun `built-in directive name is still reserved`() {
        val exception = assertFailsWith<IllegalArgumentException> {
            SiluetConfig().directive("for") { apply { _, _, _ -> } }
        }

        assertEquals("Directive 'for' is built in and cannot be replaced.", exception.message)
    }
}
