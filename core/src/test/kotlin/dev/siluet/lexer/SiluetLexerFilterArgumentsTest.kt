package dev.siluet.lexer

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

/**
 * Inside `{{ }}`, a single `=` is an [TokenType.ASSIGN] (named filter argument) and `==` is an
 * [TokenType.EQUALS] (comparison), in every HTML context where prints are active.
 */
class SiluetLexerFilterArgumentsTest {

    private fun lex(source: String): List<Token> = SiluetLexer(source, "views/test.html").tokenize()

    /** Tokens between `{{` and `}}` of the only print in [source], as `type to value`. */
    private fun printTokens(source: String): List<Pair<TokenType, String>> {
        val tokens = lex(source)
        val open = tokens.indexOfFirst { it.type == TokenType.OPEN_EXPR }
        val close = tokens.indexOfFirst { it.type == TokenType.CLOSE_EXPR }
        return tokens.subList(open + 1, close).map { it.type to it.value }
    }

    private val print = """{{ price | money(currency = "EUR", rounded == true) }}"""

    private val expected = listOf(
        TokenType.IDENTIFIER to "price",
        TokenType.PIPE to "|",
        TokenType.IDENTIFIER to "money",
        TokenType.LPAREN to "(",
        TokenType.IDENTIFIER to "currency",
        TokenType.ASSIGN to "=",
        TokenType.STRING_LITERAL to "EUR",
        TokenType.COMMA to ",",
        TokenType.IDENTIFIER to "rounded",
        TokenType.EQUALS to "==",
        TokenType.BOOLEAN_LITERAL to "true",
        TokenType.RPAREN to ")",
    )

    @Test
    fun `assign and equals in content`() {
        assertEquals(expected, printTokens("<p>$print</p>"))
    }

    @Test
    fun `assign and equals inside a tag`() {
        assertEquals(expected, printTokens("<div $print>x</div>"))
    }

    @Test
    fun `assign and equals in a double quoted attribute value`() {
        val source = """<a title="{{ price | money(currency = 'EUR', rounded == true) }}">x</a>"""

        assertEquals(expected, printTokens(source))
    }

    @Test
    fun `assign and equals in a single quoted attribute value`() {
        assertEquals(expected, printTokens("<a title='$print'>x</a>"))
    }

    @Test
    fun `assign and equals in a script`() {
        assertEquals(expected, printTokens("<script>const label = $print;</script>"))
    }

    @Test
    fun `assign and equals in a style`() {
        assertEquals(expected, printTokens("<style>.price::after { content: \"$print\"; }</style>"))
    }

    @Test
    fun `assign and equals in an html comment`() {
        assertEquals(expected, printTokens("<!-- $print -->"))
    }

    @Test
    fun `assign without surrounding whitespace`() {
        assertEquals(
            listOf(
                TokenType.IDENTIFIER to "x",
                TokenType.PIPE to "|",
                TokenType.IDENTIFIER to "f",
                TokenType.LPAREN to "(",
                TokenType.IDENTIFIER to "a",
                TokenType.ASSIGN to "=",
                TokenType.IDENTIFIER to "b",
                TokenType.EQUALS to "==",
                TokenType.IDENTIFIER to "c",
                TokenType.RPAREN to ")",
            ),
            printTokens("{{x|f(a=b==c)}}")
        )
    }

    @Test
    fun `equals sign outside a print stays text`() {
        val tokens = lex("""<script>const a = 1;</script><p title="a = b">x = y</p>""")

        assertEquals(listOf(TokenType.TEXT, TokenType.EOF), tokens.map { it.type }.distinct())
    }
}
