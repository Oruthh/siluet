package dev.siluet.filter.declaration

import dev.siluet.SiluetConfig
import dev.siluet.exception.SiluetViewException
import dev.siluet.support.renderDeclared
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.math.BigInteger
import java.util.Currency
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

private enum class Display { SYMBOL, CODE }

private enum class Rounding { HALF_UP, HALF_EVEN, DOWN }

private open class Shape(val name: String) {
    override fun toString() = name
}

private class Circle : Shape("circle")

/**
 * Arguments are converted to the declared parameter types when the filter runs: matched by class, with lossless
 * numeric widening only, `true`/`false` for `Boolean`, and template values (`"halfUp"`) for enum constants (`HALF_UP`).
 */
class FilterArgumentTypesTest {

    private fun describe(value: Any?) = if (value == null) "null" else "${value::class.simpleName}:$value"

    /** Registers `probe(p)` with a required positional parameter of type [T] that prints the converted argument. */
    private inline fun <reified T> probe(): SiluetConfig.() -> Unit = {
        filter<Any?>("probe") {
            val p = positional<T>("p")
            apply { _, _ -> describe(args[p]) }
        }
    }

    private inline fun <reified T> converted(argument: Any?): String =
        renderDeclared("{{ x | probe(arg) }}", mapOf("x" to 1, "arg" to argument), configure = probe<T>())

    private inline fun <reified T> convertedLiteral(literal: String): String =
        renderDeclared("{{ x | probe($literal) }}", mapOf("x" to 1), configure = probe<T>())

    private inline fun <reified T> failure(argument: Any?): String =
        assertFailsWith<SiluetViewException> { converted<T>(argument) }.message!!.substringBefore(" at memory:")

    private inline fun <reified T> literalFailure(literal: String): String =
        assertFailsWith<SiluetViewException> { convertedLiteral<T>(literal) }.message!!.substringBefore(" at memory:")

    // --- Int -------------------------------------------------------------------------------------

    @Test
    fun `Int accepts Byte, Short and Int`() {
        assertEquals("Int:7", converted<Int>(7.toByte()))
        assertEquals("Int:7", converted<Int>(7.toShort()))
        assertEquals("Int:7", converted<Int>(7))
        assertEquals("Int:7", convertedLiteral<Int>("7"))
    }

    @Test
    fun `Int does not accept Long`() {
        assertEquals("Filter 'probe' failed: p must be an Int, got Long", failure<Int>(7L))
        assertEquals("Filter 'probe' failed: p must be an Int, got Long", literalFailure<Int>("3000000000"))
    }

    @Test
    fun `Int does not accept a decimal number`() {
        assertEquals("Filter 'probe' failed: p must be a whole number, got '2.5'", literalFailure<Int>("2.5"))
        assertEquals("Filter 'probe' failed: p must be a whole number, got '2.0'", failure<Int>(2.0))
        assertEquals("Filter 'probe' failed: p must be a whole number, got '2'", failure<Int>(BigDecimal("2")))
    }

    @Test
    fun `Int does not parse strings`() {
        assertEquals("Filter 'probe' failed: p must be an Int, got String", literalFailure<Int>("'5'"))
    }

    // --- Long ------------------------------------------------------------------------------------

    @Test
    fun `Long accepts Byte, Short, Int and Long`() {
        assertEquals("Long:7", converted<Long>(7.toByte()))
        assertEquals("Long:7", converted<Long>(7.toShort()))
        assertEquals("Long:7", convertedLiteral<Long>("7"))
        assertEquals("Long:3000000000", convertedLiteral<Long>("3000000000"))
    }

    @Test
    fun `Long does not accept a decimal number`() {
        assertEquals("Filter 'probe' failed: p must be a whole number, got '1.5'", literalFailure<Long>("1.5"))
    }

    @Test
    fun `Long does not accept BigInteger`() {
        assertEquals("Filter 'probe' failed: p must be a Long, got BigInteger", failure<Long>(BigInteger.TEN))
    }

    // --- Double ----------------------------------------------------------------------------------

    @Test
    fun `Double accepts Float, Double, Byte, Short and Int`() {
        assertEquals("Double:2.5", convertedLiteral<Double>("2.5"))
        assertEquals("Double:1.5", converted<Double>(1.5f))
        assertEquals("Double:3.0", converted<Double>(3.toByte()))
        assertEquals("Double:3.0", converted<Double>(3.toShort()))
        assertEquals("Double:3.0", convertedLiteral<Double>("3"))
    }

    @Test
    fun `Double does not accept Long or BigDecimal`() {
        assertEquals("Filter 'probe' failed: p must be a Double, got Long", literalFailure<Double>("3000000000"))
        assertEquals("Filter 'probe' failed: p must be a Double, got BigDecimal", failure<Double>(BigDecimal("1.5")))
    }

    // --- BigDecimal and Number -------------------------------------------------------------------

    @Test
    fun `BigDecimal accepts every number`() {
        assertEquals("BigDecimal:7", convertedLiteral<BigDecimal>("7"))
        assertEquals("BigDecimal:3000000000", convertedLiteral<BigDecimal>("3000000000"))
        assertEquals("BigDecimal:0.1", convertedLiteral<BigDecimal>("0.1"))
        assertEquals("BigDecimal:1.5", converted<BigDecimal>(1.5f))
        assertEquals("BigDecimal:12345678901234567890", converted<BigDecimal>(BigInteger("12345678901234567890")))
        assertEquals("BigDecimal:1.10", converted<BigDecimal>(BigDecimal("1.10")))
    }

    @Test
    fun `BigDecimal does not parse strings`() {
        assertEquals("Filter 'probe' failed: p must be a BigDecimal, got String", literalFailure<BigDecimal>("'1.5'"))
    }

    @Test
    fun `Number receives any number unchanged`() {
        assertEquals("Int:7", convertedLiteral<Number>("7"))
        assertEquals("Double:2.5", convertedLiteral<Number>("2.5"))
        assertEquals("Float:1.5", converted<Number>(1.5f))
        assertEquals("BigDecimal:1.10", converted<Number>(BigDecimal("1.10")))
    }

    @Test
    fun `Number does not accept a string`() {
        assertEquals("Filter 'probe' failed: p must be a Number, got String", literalFailure<Number>("'7'"))
    }

    // --- Boolean and String ----------------------------------------------------------------------

    @Test
    fun `Boolean accepts true and false`() {
        assertEquals("Boolean:true", convertedLiteral<Boolean>("true"))
        assertEquals("Boolean:false", convertedLiteral<Boolean>("false"))
    }

    @Test
    fun `Boolean does not accept strings or numbers`() {
        assertEquals("Filter 'probe' failed: p must be true or false, got 'yes'", literalFailure<Boolean>("'yes'"))
        assertEquals("Filter 'probe' failed: p must be true or false, got 'true'", literalFailure<Boolean>("'true'"))
        assertEquals("Filter 'probe' failed: p must be true or false, got '1'", literalFailure<Boolean>("1"))
    }

    @Test
    fun `String does not accept a number`() {
        assertEquals("Filter 'probe' failed: p must be a String, got Int", literalFailure<String>("5"))
    }

    // --- other classes ---------------------------------------------------------------------------

    @Test
    fun `application class accepts its instances and subclasses`() {
        assertEquals("Currency:PLN", converted<Currency>(Currency.getInstance("PLN")))
        assertEquals("Circle:circle", converted<Shape>(Circle()))
    }

    @Test
    fun `application class does not accept other values`() {
        assertEquals("Filter 'probe' failed: p must be a Currency, got String", literalFailure<Currency>("'PLN'"))
    }

    // --- enums -----------------------------------------------------------------------------------

    @Test
    fun `enum parameter takes the template value of a constant`() {
        assertEquals("Display:CODE", convertedLiteral<Display>("'code'"))
        assertEquals("Display:SYMBOL", convertedLiteral<Display>("\"symbol\""))
    }

    @Test
    fun `template values of constants with several words are camelCase`() {
        assertEquals("Rounding:HALF_EVEN", convertedLiteral<Rounding>("'halfEven'"))
        assertEquals("Rounding:DOWN", convertedLiteral<Rounding>("'down'"))
    }

    @Test
    fun `enum template values are case-sensitive`() {
        assertEquals(
            """Filter 'probe' failed: p must be "symbol" or "code", got 'CODE'""",
            literalFailure<Display>("'CODE'")
        )
        assertEquals(
            """Filter 'probe' failed: p must be "halfUp", "halfEven" or "down", got 'half_even'""",
            literalFailure<Rounding>("'half_even'")
        )
    }

    @Test
    fun `enum parameter does not accept other values`() {
        assertEquals("""Filter 'probe' failed: p must be "symbol" or "code", got 'name'""", literalFailure<Display>("'name'"))
        assertEquals("""Filter 'probe' failed: p must be "symbol" or "code", got '1'""", literalFailure<Display>("1"))
    }

    @Test
    fun `enum parameter accepts a constant from the model`() {
        assertEquals("Display:CODE", converted<Display>(Display.CODE))
    }

    // --- null ------------------------------------------------------------------------------------

    @Test
    fun `null argument fails for a non-nullable parameter`() {
        assertEquals("Filter 'probe' failed: p must be an Int, got null", failure<Int>(null))
        assertEquals("Filter 'probe' failed: p must be true or false, got null", failure<Boolean>(null))
    }

    @Test
    fun `nullable parameter receives null`() {
        assertEquals("null", converted<Int?>(null))
        assertEquals("Int:3", converted<Int?>(3))
        assertEquals("Long:3", converted<Long?>(3))
    }

    @Test
    fun `explicit null does not fall back to the default`() {
        val html = renderDeclared("{{ x | pick(choice = nothing) }}", mapOf("x" to 1, "nothing" to null)) {
            filter<Any>("pick") {
                val choice = named<String?>("choice", default = "default")
                apply { _, _ -> args[choice] ?: "null" }
            }
        }

        assertEquals("null", html)
    }

    // --- named arguments and null values ---------------------------------------------------------

    @Test
    fun `named arguments are converted too`() {
        val html = renderDeclared("{{ x | scale(factor = 2) }}", mapOf("x" to 1.5)) {
            filter<Double>("scale") {
                val factor = named<BigDecimal>("factor")
                apply { value, _ -> BigDecimal.valueOf(value) * args[factor] }
            }
        }

        assertEquals("3.0", html)
    }

    @Test
    fun `invalid argument fails even when the value is null`() {
        val exception = assertFailsWith<SiluetViewException> {
            renderDeclared("{{ x | flag(on = 'yes') }}", mapOf("x" to null)) {
                filter<String>("flag") {
                    val on = named("on", default = false)
                    apply { value, _ -> "$value:${args[on]}" }
                }
            }
        }

        assertEquals("Filter 'flag' failed: on must be true or false, got 'yes' at memory:layouts/main.html:1:8", exception.message)
    }
}
