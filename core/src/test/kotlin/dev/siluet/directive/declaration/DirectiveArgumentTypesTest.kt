package dev.siluet.directive.declaration

import dev.siluet.SiluetConfig
import dev.siluet.exception.SiluetViewException
import dev.siluet.support.renderDeclared
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

private enum class Size { SMALL, EXTRA_LARGE }

/**
 * Arguments of directives are converted to the declared types when the directive runs, with the same rules and
 * messages as arguments of filters; a wrong type is reported as `Directive '<name>' failed: ...`.
 */
class DirectiveArgumentTypesTest {

    private fun describe(value: Any?) = if (value == null) "null" else "${value::class.simpleName}:$value"

    /** Registers `@probe(p)` with a required positional parameter of type [T] that prints the converted argument. */
    private inline fun <reified T> probe(): SiluetConfig.() -> Unit = {
        directive("probe") {
            val p = positional<T>("p")
            apply { _, _, out -> out.append(describe(args[p])) }
        }
    }

    private inline fun <reified T> converted(argument: Any?): String =
        renderDeclared("@probe(arg)", mapOf("arg" to argument), configure = probe<T>())

    private inline fun <reified T> convertedLiteral(literal: String): String =
        renderDeclared("@probe($literal)", configure = probe<T>())

    private inline fun <reified T> failure(argument: Any?): String =
        assertFailsWith<SiluetViewException> { converted<T>(argument) }.message!!

    @Test
    fun `numbers are widened without loss`() {
        assertEquals("Long:3", converted<Long>(3))
        assertEquals("Double:2.0", converted<Double>(2))
        assertEquals("BigDecimal:7", converted<BigDecimal>(7L))
    }

    @Test
    fun `number that would lose precision fails at render`() {
        assertEquals("Directive 'probe' failed: p must be an Int, got Long at memory:layouts/main.html:1:2", failure<Int>(3L))
    }

    @Test
    fun `enum parameter takes the template value of a constant`() {
        assertEquals("Size:EXTRA_LARGE", convertedLiteral<Size>("'extraLarge'"))
        assertEquals("Size:SMALL", converted<Size>(Size.SMALL))
    }

    @Test
    fun `wrong enum value lists the template values`() {
        val exception = assertFailsWith<SiluetViewException> { convertedLiteral<Size>("'huge'") }

        assertEquals(
            """Directive 'probe' failed: p must be "small" or "extraLarge", got 'huge' at memory:layouts/main.html:1:2""",
            exception.message
        )
    }

    @Test
    fun `boolean parameter accepts only true and false`() {
        assertEquals("Boolean:true", convertedLiteral<Boolean>("true"))
        assertEquals(
            "Directive 'probe' failed: p must be true or false, got 'yes' at memory:layouts/main.html:1:2",
            failure<Boolean>("yes")
        )
    }

    @Test
    fun `null needs a nullable parameter`() {
        assertEquals("null", converted<String?>(null))
        assertEquals("Directive 'probe' failed: p must be a String, got null at memory:layouts/main.html:1:2", failure<String>(null))
    }

    @Test
    fun `named arguments are converted too`() {
        val html = renderDeclared("@scale(factor = 2)") {
            directive("scale") {
                val factor = named<BigDecimal>("factor")
                apply { _, _, out -> out.append((BigDecimal("1.5") * args[factor]).toString()) }
            }
        }

        assertEquals("3.0", html)
    }

    @Test
    fun `wrong argument type fails before the block is rendered`() {
        var rendered = false
        val exception = assertFailsWith<SiluetViewException> {
            renderDeclared("@box(size = 'huge') {<b>{{ mark }}</b>}", mapOf("mark" to "x")) {
                directive("box") {
                    val size = named("size", default = Size.SMALL)
                    apply { body, _, out ->
                        rendered = true
                        out.append(args[size].name).append(body?.invoke() ?: "")
                    }
                }
            }
        }

        assertEquals(
            """Directive 'box' failed: size must be "small" or "extraLarge", got 'huge' at memory:layouts/main.html:1:2""",
            exception.message
        )
        assertEquals(false, rendered)
    }
}
