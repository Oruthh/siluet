package dev.siluet.directive.declaration

import dev.siluet.Siluet
import dev.siluet.exception.SiluetViewException
import dev.siluet.support.declaredError
import dev.siluet.support.renderDeclared
import org.junit.jupiter.api.Test
import kotlin.reflect.typeOf
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/**
 * A directive can take named arguments it doesn't declare one by one with `namedRest`, e.g. HTML attributes.
 */
class DirectiveNamedRestTest {

    private fun render(layout: String) = renderDeclared(layout) {
        directive("tag") {
            val name = positional<String>("name")
            val attributes = namedRest<Any?>("attributes")
            apply { body, _, out ->
                out.append("<${args[name]}")
                args[attributes].forEach { (key, value) -> out.append(" $key=\"$value\"") }
                out.append(">${body?.invoke() ?: ""}</${args[name]}>")
            }
        }
    }

    @Test
    fun `undeclared named arguments arrive in the rest in template order`() {
        assertEquals(
            """<a href="/" title="Home">x</a>""",
            render("""@tag("a", href = "/", title = "Home") {x}""")
        )
    }

    @Test
    fun `rest is empty without undeclared named arguments`() {
        assertEquals("<p></p>", render("""@tag("p")"""))
    }

    @Test
    fun `undeclared names don't fail when the view is loaded but positional arguments are still checked`() {
        val exception = declaredError("""@tag(id = "main")""") {
            directive("tag") {
                positional<String>("name")
                namedRest<Any?>("attributes")
                apply { _, _, _ -> }
            }
        }

        assertEquals("Directive 'tag': missing argument 'name' at memory:layouts/main.html:1:2", exception)
    }

    @Test
    fun `values of the rest are converted to its type`() {
        val exception = assertFailsWith<SiluetViewException> {
            renderDeclared("@sizes(small = 1, large = 'x')") {
                directive("sizes") {
                    val sizes = namedRest<Int>("sizes")
                    apply { _, _, out -> out.append(args[sizes].values.sum().toString()) }
                }
            }
        }

        assertEquals("Directive 'sizes' failed: large must be an Int, got String at memory:layouts/main.html:1:2", exception.message)
    }

    @Test
    fun `rest declared twice fails at registration`() {
        val exception = assertFailsWith<IllegalArgumentException> {
            Siluet {
                directive("tag") {
                    namedRest<Any?>("attributes")
                    namedRest<Any?>("more")
                    apply { _, _, _ -> }
                }
            }
        }

        assertEquals("Directive 'tag': namedRest is declared twice", exception.message)
    }

    @Test
    fun `signature describes the rest`() {
        val siluet = Siluet {
            directive("tag") {
                namedRest<String>("attributes") { description = "HTML attributes." }
                apply { _, _, _ -> }
            }
        }

        val rest = siluet.directives.getValue("tag").namedRest!!
        assertEquals("attributes", rest.name)
        assertEquals(typeOf<String>(), rest.type)
        assertEquals("HTML attributes.", rest.description)
    }
}
