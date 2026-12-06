package dev.siluet.filter.declaration

import dev.siluet.Siluet
import dev.siluet.SiluetConfig
import dev.siluet.support.declaredError
import dev.siluet.support.renderDeclared
import org.junit.jupiter.api.Test
import kotlin.reflect.typeOf
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/**
 * `namedRest<T>` lets a filter take named arguments it doesn't declare, such as the parameters of a translation:
 * they arrive as a map in template order, each converted to `T` like a parameter, next to the declared parameters.
 */
class FilterNamedRestTest {

    private val replaceFilter: SiluetConfig.() -> Unit = {
        filter<String>("replaceNamed") {
            val open = named("open", default = "{")
            val values = namedRest<Any?>("values") { description = "Replacements by name." }
            apply { value, _ ->
                args[values].entries.fold(value) { text, (name, replacement) ->
                    text.replace("${args[open]}$name}", replacement.toString())
                }
            }
        }
    }

    @Test
    fun `undeclared named arguments arrive in the rest`() {
        val html = renderDeclared(
            """{{ "Hi {name}, you have {count} items" | replaceNamed(name = user, count = 3) }}""",
            mapOf("user" to "Ann"),
            configure = replaceFilter,
        )

        assertEquals("Hi Ann, you have 3 items", html)
    }

    @Test
    fun `rest of Any? keeps template order and values as they are`() {
        val html = renderDeclared("""{{ "x" | probe(b = 2, a = "1", c = nothing) }}""", mapOf("nothing" to null)) {
            filter<String>("probe") {
                val rest = namedRest<Any?>("rest")
                apply { _, _ -> args[rest].entries.joinToString { "${it.key}=${it.value?.let { v -> v::class.simpleName }}" } }
            }
        }

        assertEquals("b=Int, a=String, c=null", html)
    }

    @Test
    fun `declared named parameters are not in the rest`() {
        val html = renderDeclared("""{{ "x" | probe(open = "[", name = "n") }}""") {
            filter<String>("probe") {
                val open = named("open", default = "{")
                val rest = namedRest<Any?>("rest")
                apply { _, _ -> "${args[open]}|${args[rest]}" }
            }
        }

        assertEquals("[|{name=n}", html)
    }

    @Test
    fun `declared named parameters are still converted`() {
        assertEquals(
            "Filter 'probe' failed: open must be a String, got Int",
            declaredError("""{{ "x" | probe(open = 1, name = "n") }}""") {
                filter<String>("probe") {
                    val open = named("open", default = "{")
                    val rest = namedRest<Any?>("rest")
                    apply { _, _ -> "${args[open]}|${args[rest]}" }
                }
            }.substringBefore(" at memory:")
        )
    }

    @Test
    fun `rest is empty without undeclared named arguments`() {
        val html = renderDeclared("""{{ "x" | probe }}""") {
            filter<String>("probe") {
                val rest = namedRest<Any?>("rest")
                apply { _, _ -> args[rest].size }
            }
        }

        assertEquals("0", html)
    }

    @Test
    fun `undeclared names don't fail when the view is loaded`() {
        val html = renderDeclared("""@if(false) {<b>{{ "x" | replaceNamed(anything = 1) }}</b>}ok""", configure = replaceFilter)

        assertEquals("ok", html)
    }

    @Test
    fun `positional arguments are still checked`() {
        assertEquals(
            "Filter 'replaceNamed': too many arguments: expected at most 0, got 1",
            declaredError("""{{ "x" | replaceNamed(1) }}""", configure = replaceFilter).substringBefore(" at memory:")
        )
    }

    @Test
    fun `rest declared twice fails at registration`() {
        val exception = assertFailsWith<IllegalArgumentException> {
            Siluet {
                filter<String>("twice") {
                    namedRest<Any?>("first")
                    namedRest<Any?>("second")
                    apply { value, _ -> value }
                }
            }
        }

        assertEquals("Filter 'twice': namedRest is declared twice", exception.message)
    }

    @Test
    fun `signature describes the rest`() {
        val signature = Siluet(replaceFilter).filters.getValue("replaceNamed")
        val rest = signature.namedRest!!

        assertEquals(listOf("open"), signature.named.map { it.name })
        assertEquals("values", rest.name)
        assertEquals(typeOf<Any?>(), rest.type)
        assertEquals("Replacements by name.", rest.description)
    }

    @Test
    fun `signature type of the rest is the type of each value`() {
        val signature = Siluet {
            filter<String>("sum") {
                namedRest<Int>("parts")
                apply { value, _ -> value }
            }
        }.filters.getValue("sum")

        assertEquals(typeOf<Int>(), signature.namedRest!!.type)
    }

    // --- conversion of the values -----------------------------------------------------------------

    private val sumFilter: SiluetConfig.() -> Unit = {
        filter<String>("sum") {
            val parts = namedRest<Long>("parts")
            apply { value, _ -> "$value=" + args[parts].values.sum() + ":" + args[parts].values.map { it::class.simpleName }.distinct() }
        }
    }

    @Test
    fun `values of the rest are converted to its type`() {
        assertEquals("total=6:[Long]", renderDeclared("""{{ "total" | sum(a = 1, b = 2, c = 3) }}""", configure = sumFilter))
    }

    @Test
    fun `value of the rest of a wrong type fails with the name of the argument`() {
        assertEquals(
            "Filter 'sum' failed: b must be a Long, got String",
            declaredError("""{{ "total" | sum(a = 1, b = "2") }}""", configure = sumFilter).substringBefore(" at memory:")
        )
    }

    @Test
    fun `null in the rest needs a nullable type`() {
        assertEquals(
            "Filter 'sum' failed: a must be a Long, got null",
            declaredError("""{{ "total" | sum(a = nothing) }}""", mapOf("nothing" to null), configure = sumFilter)
                .substringBefore(" at memory:")
        )
    }

    @Test
    fun `rest with a type argument fails at registration`() {
        val exception = assertFailsWith<IllegalArgumentException> {
            Siluet {
                filter<String>("lists") {
                    namedRest<List<String>>("lists")
                    apply { value, _ -> value }
                }
            }
        }

        assertEquals(
            "Filter 'lists': type arguments are not supported yet, declare namedRest 'lists' as List<*> and check the elements in the filter",
            exception.message
        )
    }

    @Test
    fun `filter without a rest has none in its signature`() {
        val signature = Siluet { filter<String>("plain") { apply { value, _ -> value } } }.filters.getValue("plain")

        assertNull(signature.namedRest)
    }
}
