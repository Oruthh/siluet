package dev.siluet.filter.declaration

import dev.siluet.Siluet
import dev.siluet.SiluetConfig
import dev.siluet.filter.SiluetFilter
import dev.siluet.plugin.SiluetPlugin
import dev.siluet.render.RenderContext
import dev.siluet.declaration.Args
import dev.siluet.declaration.type
import dev.siluet.support.renderDeclared
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** Initials of a text, joined with a separator; declared in the class form. */
private class InitialsFilter : SiluetFilter<String>(type<String>()) {
    private val separator = named("separator", default = "")
    private val limit = positional("limit", default = 10)

    override fun apply(value: String, args: Args, context: RenderContext): Any? =
        value.split(" ").take(args[limit]).joinToString(args[separator]) { it.take(1) }
}

private object ShoutPlugin : SiluetPlugin<Unit> {
    override fun install(builder: SiluetConfig, configure: Unit.() -> Unit) {
        builder.filter<String>("shout") {
            val mark = named("mark", default = "!")
            apply { value, _ -> value.uppercase() + args[mark] }
        }
    }
}

/**
 * Filters are declared in the short form (`filter<T>(name) { ... }`) or in the class form ([SiluetFilter]); both
 * declare the accepted value type and typed parameters, read in the filter with `args[param]`.
 */
class FilterDeclarationTest {

    // --- short form ------------------------------------------------------------------------------

    @Test
    fun `short form without parameters`() {
        val html = renderDeclared("{{ name | reverse }}", mapOf("name" to "abc")) {
            filter<String>("reverse") {
                apply { value, _ -> value.reversed() }
            }
        }

        assertEquals("cba", html)
    }

    @Test
    fun `short form with a required positional and an optional named parameter`() {
        val configure: SiluetConfig.() -> Unit = {
            filter<String>("truncate2") {
                val length = positional<Int>("length")
                val suffix = named("suffix", default = "…")
                apply { value, _ -> if (value.length <= args[length]) value else value.take(args[length]) + args[suffix] }
            }
        }
        val model = mapOf("text" to "Hello world")

        assertEquals("Hello…", renderDeclared("{{ text | truncate2(5) }}", model, configure = configure))
        assertEquals("Hello...", renderDeclared("""{{ text | truncate2(5, suffix = "...") }}""", model, configure = configure))
    }

    @Test
    fun `optional positional parameter takes its default when omitted`() {
        val configure: SiluetConfig.() -> Unit = {
            filter<String>("repeat") {
                val times = positional("times", default = 2)
                apply { value, _ -> value.repeat(args[times]) }
            }
        }

        assertEquals("abab", renderDeclared("{{ 'ab' | repeat }}", configure = configure))
        assertEquals("ababab", renderDeclared("{{ 'ab' | repeat(3) }}", configure = configure))
    }

    @Test
    fun `required named parameter`() {
        val html = renderDeclared("""{{ 'x' | wrap(tag = "b") }}""") {
            filter<String>("wrap") {
                val tag = named<String>("tag")
                apply { value, _ -> "[${args[tag]}]$value[/${args[tag]}]" }
            }
        }

        assertEquals("[b]x[/b]", html)
    }

    @Test
    fun `string default can be passed without the parameter name`() {
        val html = renderDeclared("""{{ 'a b' | join2 }}""") {
            filter<String>("join2") {
                val separator = named("separator", ", ")
                apply { value, _ -> value.split(" ").joinToString(args[separator]) }
            }
        }

        assertEquals("a, b", html)
    }

    @Test
    fun `apply receives the render context`() {
        val html = renderDeclared("{{ 'x' | localeTag }}") {
            filter<String>("localeTag") {
                apply { _, context -> context.locale.toLanguageTag() }
            }
        }

        assertEquals("en", html)
    }

    @Test
    fun `short form can be registered by a plugin`() {
        assertEquals("HI?", renderDeclared("""{{ 'hi' | shout(mark = "?") }}""") { install(ShoutPlugin) })
    }

    // --- class form ------------------------------------------------------------------------------

    @Test
    fun `class form with parameters`() {
        val configure: SiluetConfig.() -> Unit = { filter("initials", InitialsFilter()) }
        val model = mapOf("name" to "Jan Maria Rokita")

        assertEquals("JMR", renderDeclared("{{ name | initials }}", model, configure = configure))
        assertEquals("J.M", renderDeclared("""{{ name | initials(2, separator = ".") }}""", model, configure = configure))
    }

    @Test
    fun `short and class forms produce equal signatures`() {
        val short = Siluet {
            filter<String>("initials") {
                val separator = named("separator", default = "")
                val limit = positional("limit", default = 10)
                apply { value, _ -> value.split(" ").take(args[limit]).joinToString(args[separator]) { it.take(1) } }
            }
        }.filters.getValue("initials")
        val classForm = Siluet { filter("initials", InitialsFilter()) }.filters.getValue("initials")

        assertEquals(classForm, short)
    }

    // --- registration errors ---------------------------------------------------------------------

    @Test
    fun `short form without apply fails at registration`() {
        val exception = assertFailsWith<IllegalArgumentException> {
            Siluet {
                filter<String>("nothing") {
                    named("x", default = 1)
                }
            }
        }

        assertEquals("Filter 'nothing' has no apply block", exception.message)
    }

    @Test
    fun `required positional parameter after an optional one fails at registration`() {
        val exception = assertFailsWith<IllegalArgumentException> {
            Siluet {
                filter<String>("range") {
                    positional("from", default = 0)
                    positional<Int>("to")
                    apply { value, _ -> value }
                }
            }
        }

        assertEquals("Filter 'range': required positional parameter 'to' follows an optional one", exception.message)
    }

    @Test
    fun `parameter declared twice fails at registration`() {
        val exception = assertFailsWith<IllegalArgumentException> {
            Siluet {
                filter<String>("pad") {
                    positional<Int>("width")
                    named("width", default = 10)
                    apply { value, _ -> value }
                }
            }
        }

        assertEquals("Filter 'pad': parameter 'width' is declared twice", exception.message)
    }

    @Test
    fun `accepted type with a type argument fails at registration`() {
        val exception = assertFailsWith<IllegalArgumentException> {
            Siluet {
                filter<List<String>>("join") {
                    apply { value, _ -> value.joinToString() }
                }
            }
        }

        assertEquals(
            "Filter 'join': type arguments are not supported yet, declare List<*> and check the elements in the filter",
            exception.message
        )
    }

    @Test
    fun `parameter type with a type argument fails at registration`() {
        val exception = assertFailsWith<IllegalArgumentException> {
            Siluet {
                filter<Map<*, *>>("pick") {
                    named<List<String>>("keys")
                    apply { value, _ -> value }
                }
            }
        }

        assertEquals(
            "Filter 'pick': type arguments are not supported yet, declare parameter 'keys' as List<*> and check the elements in the filter",
            exception.message
        )
    }

    @Test
    fun `star-projected types are allowed`() {
        val html = renderDeclared("{{ items | count2(extra = more) }}", mapOf("items" to listOf(1, 2), "more" to mapOf("a" to 1))) {
            filter<List<*>>("count2") {
                val extra = named<Map<*, *>>("extra")
                apply { value, _ -> value.size + args[extra].size }
            }
        }

        assertEquals("3", html)
    }

    @Test
    fun `class form without accepted types fails at registration`() {
        val exception = assertFailsWith<IllegalArgumentException> {
            Siluet {
                filter("nothing", object : SiluetFilter<Any>() {
                    override fun apply(value: Any, args: Args, context: RenderContext): Any? = value
                })
            }
        }

        assertEquals("Filter 'nothing' must accept at least one type", exception.message)
    }

    @Test
    fun `registration error comes from the configuration, before any theme`() {
        assertFailsWith<IllegalArgumentException> {
            SiluetConfig().filter<String>("range") {
                positional("from", default = 0)
                positional<Int>("to")
                apply { value, _ -> value }
            }
        }
    }
}
