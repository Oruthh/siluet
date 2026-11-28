package dev.siluet.parser

import dev.siluet.exception.internal.ParseException
import dev.siluet.lexer.SiluetLexer
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs

/**
 * Filter arguments: positional ones first, then named ones (`name = expression`).
 */
class SiluetFilterNamedArgumentsTest {

    private fun parse(source: String): List<SiluetNode> =
        SiluetParser(SiluetLexer(source, "views/test.html").tokenize()).parseAsNodeList()

    private fun filters(source: String): List<FilterCallNode> = assertIs<PrintNode>(parse(source).single()).filters

    private fun filter(source: String): FilterCallNode = filters(source).single()

    private fun literal(node: ExpressionNode?): Any? = assertIs<LiteralNode>(node).value

    private fun parseError(source: String): ParseException = assertFailsWith<ParseException>("No error for:\n$source") {
        parse(source)
    }

    private fun assertError(source: String, message: String, line: Int, column: Int) {
        val exception = parseError(source)

        assertEquals(message, exception.message)
        assertEquals(line to column, exception.sourceLocation.line to exception.sourceLocation.column, "Location for:\n$source")
    }

    // --- valid input -----------------------------------------------------------------------------

    @Test
    fun `named argument only`() {
        val money = filter("""{{ price | money(currency = "EUR") }}""")

        assertEquals("money", money.name)
        assertEquals(emptyList(), money.arguments)
        assertEquals(listOf("currency"), money.namedArguments.keys.toList())
        assertEquals("EUR", literal(money.namedArguments["currency"]))
    }

    @Test
    fun `several named arguments keep their source order`() {
        val money = filter("""{{ price | money(display = "code", currency = order.currency, compact = false) }}""")

        assertEquals(listOf("display", "currency", "compact"), money.namedArguments.keys.toList())
        assertEquals("code", literal(money.namedArguments["display"]))
        assertEquals(false, literal(money.namedArguments["compact"]))

        val currency = assertIs<PropertyAccessNode>(money.namedArguments["currency"])
        assertEquals("currency", currency.propertyName)
        assertEquals("order", assertIs<VariableNode>(currency.receiver).name)
    }

    @Test
    fun `positional argument followed by a named argument`() {
        val excerpt = filter("""{{ text | excerpt(80, suffix = "…") }}""")

        assertEquals(listOf<Any?>(80), excerpt.arguments.map { literal(it) })
        assertEquals(listOf("suffix"), excerpt.namedArguments.keys.toList())
        assertEquals("…", literal(excerpt.namedArguments["suffix"]))
    }

    @Test
    fun `filter chain where only some filters use named arguments`() {
        val chain = filters("""{{ value | a(1) | b(mode = "x") | c }}""")

        assertEquals(listOf("a", "b", "c"), chain.map { it.name })

        assertEquals(listOf<Any?>(1), chain[0].arguments.map { literal(it) })
        assertEquals(emptyMap(), chain[0].namedArguments)

        assertEquals(emptyList(), chain[1].arguments)
        assertEquals("x", literal(chain[1].namedArguments["mode"]))

        assertEquals(emptyList(), chain[2].arguments)
        assertEquals(emptyMap(), chain[2].namedArguments)
    }

    @Test
    fun `filter without arguments has no named arguments`() {
        assertEquals(emptyMap(), filter("{{ value | uppercase }}").namedArguments)
        assertEquals(emptyMap(), filter("{{ value | uppercase() }}").namedArguments)
        assertEquals(emptyMap(), filter("""{{ value | truncate(5, "…") }}""").namedArguments)
    }

    @Test
    fun `named argument value can be a comparison`() {
        val named = filter("""{{ x | f(flag = a == b) }}""").namedArguments

        val comparison = assertIs<BinaryOpNode>(named["flag"])
        assertEquals(BinaryOperator.EQUALS, comparison.operator)
    }

    @Test
    fun `named argument value can be a grouped logical expression`() {
        val named = filter("""{{ x | f(visible = (a || b) && !c) }}""").namedArguments

        val and = assertIs<BinaryOpNode>(named["visible"])
        assertEquals(BinaryOperator.AND, and.operator)
        assertEquals(BinaryOperator.OR, assertIs<BinaryOpNode>(and.left).operator)
        assertIs<UnaryOpNode>(and.right)
    }

    @Test
    fun `named argument value can be a nested property path`() {
        val path = assertIs<PropertyAccessNode>(filter("""{{ x | f(city = user.address.city) }}""").namedArguments["city"])

        assertEquals("city", path.propertyName)
        assertEquals("address", assertIs<PropertyAccessNode>(path.receiver).propertyName)
    }

    @Test
    fun `string literals with an equals sign or a parenthesis stay literals`() {
        val f = filter("""{{ x | f("a = b", label = "x = y)", other = ')') }}""")

        assertEquals(listOf<Any?>("a = b"), f.arguments.map { literal(it) })
        assertEquals(listOf("label", "other"), f.namedArguments.keys.toList())
        assertEquals("x = y)", literal(f.namedArguments["label"]))
        assertEquals(")", literal(f.namedArguments["other"]))
    }

    @Test
    fun `comparison is a positional argument, not a named one`() {
        val money = filter("""{{ price | money(currency == "EUR") }}""")

        assertEquals(emptyMap(), money.namedArguments)
        val comparison = assertIs<BinaryOpNode>(money.arguments.single())
        assertEquals(BinaryOperator.EQUALS, comparison.operator)
        assertEquals("currency", assertIs<VariableNode>(comparison.left).name)
    }

    @Test
    fun `named arguments in an attribute value`() {
        val node = parse("""<a title="{{ price | money(currency = 'EUR') }}">x</a>""").filterIsInstance<PrintNode>().single()

        assertEquals("EUR", literal(node.filters.single().namedArguments["currency"]))
    }

    @Test
    fun `named arguments in a script`() {
        val node = parse("""<script>const p = "{{ price | money(currency = "EUR") }}";</script>""").filterIsInstance<PrintNode>().single()

        assertEquals("EUR", literal(node.filters.single().namedArguments["currency"]))
    }

    // --- errors ----------------------------------------------------------------------------------

    @Test
    fun `positional argument after a named argument points at the positional argument`() {
        assertError(
            """{{ x | money(currency = "EUR", "code") }}""",
            "Parse error: Positional arguments must come before named arguments in filter 'money'.",
            line = 1, column = 32
        )
    }

    @Test
    fun `duplicate named argument points at the second name`() {
        assertError(
            """{{ x | money(currency = "EUR", currency = "USD") }}""",
            "Parse error: Duplicate named argument 'currency' in filter 'money'.",
            line = 1, column = 32
        )
    }

    @Test
    fun `duplicate named argument on a later line`() {
        assertError(
            "<p>\n  {{ x | money(currency = \"EUR\", currency = \"USD\") }}\n</p>",
            "Parse error: Duplicate named argument 'currency' in filter 'money'.",
            line = 2, column = 34
        )
    }

    @Test
    fun `duplicate named argument in a later filter of the chain`() {
        assertError(
            """{{ x | a(k = 1) | b(k = 1, k = 2) }}""",
            "Parse error: Duplicate named argument 'k' in filter 'b'.",
            line = 1, column = 28
        )
    }

    @Test
    fun `same name in different filters of a chain is allowed`() {
        val chain = filters("""{{ x | a(k = 1) | b(k = 2) }}""")

        assertEquals(1, literal(chain[0].namedArguments["k"]))
        assertEquals(2, literal(chain[1].namedArguments["k"]))
    }

    @Test
    fun `missing value of a named argument`() {
        assertError(
            """{{ x | money(currency = ) }}""",
            "Parse error: Unexpected ')' in expression.",
            line = 1, column = 25
        )
    }

    @Test
    fun `missing name of a named argument`() {
        assertError(
            """{{ x | money(= "EUR") }}""",
            "Parse error: Unexpected '=' in expression.",
            line = 1, column = 14
        )
    }

    @Test
    fun `assignment after a positional expression is rejected`() {
        assertFailsWith<ParseException> { parse("""{{ x | money(a.b = "EUR") }}""") }
    }
}
