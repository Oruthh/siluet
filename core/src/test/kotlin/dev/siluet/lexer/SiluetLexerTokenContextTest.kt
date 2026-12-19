package dev.siluet.lexer

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/**
 * Every token carries the HTML context of the place where it starts and whether whitespace comes right before it.
 * Tokens inside an expression or directive arguments carry the context of the expression.
 */
class SiluetLexerTokenContextTest {

    private fun lex(source: String): List<Token> = SiluetLexer(source, "views/test.html").tokenize()

    private fun contextOf(source: String, type: TokenType, value: String, occurrence: Int = 0): HtmlContext =
        lex(source).filter { it.type == type && it.value == value }[occurrence].htmlContext

    private fun printContext(source: String, occurrence: Int = 0): HtmlContext =
        contextOf(source, TokenType.OPEN_EXPR, "{{", occurrence)

    private fun afterWhitespace(source: String, type: TokenType, value: String, occurrence: Int = 0): Boolean =
        lex(source).filter { it.type == type && it.value == value }[occurrence].afterWhitespace

    // --- content and comments ----------------------------------------------------------------------

    @Test
    fun `print in content is in content`() {
        assertEquals(HtmlContext.Content, printContext("Hello {{ name }}!"))
    }

    @Test
    fun `print after a closed tag is in content`() {
        assertEquals(HtmlContext.Content, printContext("""<p class="a">{{ name }}</p>"""))
    }

    @Test
    fun `print in a comment is in a comment`() {
        assertEquals(HtmlContext.Comment, printContext("<!-- {{ name }} -->"))
    }

    @Test
    fun `text token carries the context where it starts`() {
        assertEquals(HtmlContext.Content, contextOf("""<div class="a">x {{ y }}""", TokenType.TEXT, """<div class="a">x """))
    }

    @Test
    fun `text token that starts in content and ends inside a tag carries the content context`() {
        assertEquals(HtmlContext.Content, contextOf("x <input {{ attrs }}>", TokenType.TEXT, "x <input "))
    }

    @Test
    fun `text token that starts inside a tag carries the tag context`() {
        val context = contextOf("<input {{ attrs }} required>", TokenType.TEXT, " required>")

        assertIs<HtmlContext.Tag>(context)
        assertEquals("input", context.tagName)
    }

    // --- inside a tag ------------------------------------------------------------------------------

    @Test
    fun `print inside a tag is in the tag`() {
        assertEquals(HtmlContext.Tag(tagName = "input", isEndTag = false), printContext("<input {{ attrs }}>"))
    }

    @Test
    fun `print inside a directive block inside a tag is in the tag`() {
        assertEquals(HtmlContext.Tag(tagName = "a", isEndTag = false), printContext("<a @if(x) { {{ attrs }} }>"))
    }

    @Test
    fun `directive inside a tag is in the tag`() {
        val context = contextOf("<input @if(checked) { checked }>", TokenType.AT, "@")

        assertIs<HtmlContext.Tag>(context)
        assertEquals("input", context.tagName)
    }

    @Test
    fun `tag name keeps its case`() {
        val context = printContext("<MyWidget {{ attrs }}>")

        assertIs<HtmlContext.Tag>(context)
        assertEquals("MyWidget", context.tagName)
    }

    // --- attribute values --------------------------------------------------------------------------

    @Test
    fun `print in a double-quoted value knows the tag, the attribute and the quote`() {
        assertEquals(
            HtmlContext.AttributeValue(tagName = "a", attributeName = "title", quote = '"'),
            printContext("""<a title="{{ t }}">x</a>"""),
        )
    }

    @Test
    fun `print in a single-quoted value knows the quote`() {
        assertEquals(
            HtmlContext.AttributeValue(tagName = "a", attributeName = "title", quote = '\''),
            printContext("<a title='{{ t }}'>x</a>"),
        )
    }

    @Test
    fun `attribute name is read across whitespace around the equals sign`() {
        assertEquals(
            HtmlContext.AttributeValue(tagName = "div", attributeName = "data-id", quote = '"'),
            printContext("""<div class="a" data-id = "{{ id }}">x</div>"""),
        )
    }

    @Test
    fun `print among static text in a value is in the value`() {
        assertEquals(
            HtmlContext.AttributeValue(tagName = "a", attributeName = "href", quote = '"', embedded = EmbeddedPosition.URL_PATH),
            printContext("""<a href="/p/{{ id }}?x=1">x</a>"""),
        )
    }

    @Test
    fun `second attribute value has its own name`() {
        val source = """<a title="{{ t }}" href="/{{ id }}">x</a>"""

        assertEquals(HtmlContext.AttributeValue(tagName = "a", attributeName = "href", quote = '"', embedded = EmbeddedPosition.URL_PATH_AFTER_SLASH), printContext(source, occurrence = 1))
    }

    @Test
    fun `tokens inside an expression carry the context of the expression`() {
        val context = contextOf("""<a title="{{ product.name }}">x</a>""", TokenType.IDENTIFIER, "product")

        assertEquals(HtmlContext.AttributeValue(tagName = "a", attributeName = "title", quote = '"'), context)
    }

    // --- raw text ----------------------------------------------------------------------------------

    @Test
    fun `print in a script is raw text of the script`() {
        assertEquals(HtmlContext.RawText(tagName = "script", embedded = EmbeddedPosition.JS_CODE), printContext("<script>var a = {{ x }};</script>"))
    }

    @Test
    fun `print in a style is raw text of the style`() {
        assertEquals(HtmlContext.RawText(tagName = "style", embedded = EmbeddedPosition.CSS_VALUE), printContext("<style>.a { color: {{ c }}; }</style>"))
    }

    @Test
    fun `print after a closed script is in content`() {
        assertEquals(HtmlContext.Content, printContext("<script>var a = 1;</script>{{ x }}"))
    }

    // --- afterWhitespace -----------------------------------------------------------------------------

    @Test
    fun `print after a space inside a tag is after whitespace`() {
        assertEquals(true, afterWhitespace("<input {{ attrs }}>", TokenType.OPEN_EXPR, "{{"))
    }

    @Test
    fun `print after a newline or a tab is after whitespace`() {
        assertEquals(true, afterWhitespace("<input\n{{ attrs }}>", TokenType.OPEN_EXPR, "{{"))
        assertEquals(true, afterWhitespace("<input\t{{ attrs }}>", TokenType.OPEN_EXPR, "{{"))
    }

    @Test
    fun `print right after the tag name is not after whitespace`() {
        assertEquals(false, afterWhitespace("<input{{ attrs }}>", TokenType.OPEN_EXPR, "{{"))
    }

    @Test
    fun `print right after a quoted value is not after whitespace`() {
        assertEquals(false, afterWhitespace("""<a href="/x"{{ attrs }}>""", TokenType.OPEN_EXPR, "{{"))
    }

    @Test
    fun `print inside a directive block inside a tag is after whitespace`() {
        assertEquals(true, afterWhitespace("<a @if(x) { {{ attrs }} }>", TokenType.OPEN_EXPR, "{{"))
    }

    @Test
    fun `print glued to text is not after whitespace`() {
        assertEquals(false, afterWhitespace("Hello{{ name }}", TokenType.OPEN_EXPR, "{{"))
        assertEquals(true, afterWhitespace("Hello {{ name }}", TokenType.OPEN_EXPR, "{{"))
    }

    @Test
    fun `first token of the view is not after whitespace`() {
        assertEquals(false, afterWhitespace("{{ name }}", TokenType.OPEN_EXPR, "{{"))
        assertEquals(false, afterWhitespace("Hello", TokenType.TEXT, "Hello"))
    }

    @Test
    fun `text token looks at the character before its start, not before its end`() {
        assertEquals(false, afterWhitespace("{{ a }}x y {{ b }}", TokenType.TEXT, "x y "))
        assertEquals(true, afterWhitespace("a {{ b }}", TokenType.OPEN_EXPR, "{{"))
        assertEquals(false, afterWhitespace("a {{ b }}", TokenType.TEXT, "a "))
    }

    @Test
    fun `tokens inside an expression know whether whitespace comes before them`() {
        assertEquals(true, afterWhitespace("{{ user.name }}", TokenType.IDENTIFIER, "user"))
        assertEquals(false, afterWhitespace("{{user.name}}", TokenType.IDENTIFIER, "user"))
        assertEquals(false, afterWhitespace("{{ user.name }}", TokenType.IDENTIFIER, "name"))
        assertEquals(false, afterWhitespace("{{ user.name }}", TokenType.DOT, "."))
    }

    @Test
    fun `closing braces of a print know whether whitespace comes before them`() {
        assertEquals(true, afterWhitespace("{{ name }}", TokenType.CLOSE_EXPR, "}}"))
        assertEquals(false, afterWhitespace("{{ name}}", TokenType.CLOSE_EXPR, "}}"))
    }

    @Test
    fun `filter tokens know whether whitespace comes before them`() {
        assertEquals(true, afterWhitespace("{{ name | upper }}", TokenType.PIPE, "|"))
        assertEquals(true, afterWhitespace("{{ name | upper }}", TokenType.IDENTIFIER, "upper"))
        assertEquals(false, afterWhitespace("{{ name|upper }}", TokenType.IDENTIFIER, "upper"))
    }

    @Test
    fun `directive start knows whether whitespace comes before it`() {
        assertEquals(true, afterWhitespace("<input @if(x) { checked }>", TokenType.AT, "@"))
        assertEquals(false, afterWhitespace("x@if(a) { b }", TokenType.AT, "@"))
    }

    @Test
    fun `directive arguments and block braces know whether whitespace comes before them`() {
        val source = "@if( a ) { b }"

        assertEquals(true, afterWhitespace(source, TokenType.IDENTIFIER, "a"))
        assertEquals(false, afterWhitespace(source, TokenType.LPAREN, "("))
        assertEquals(true, afterWhitespace(source, TokenType.RPAREN, ")"))
        assertEquals(true, afterWhitespace(source, TokenType.LBRACE, "{"))
        assertEquals(true, afterWhitespace(source, TokenType.RBRACE, "}"))
    }

    @Test
    fun `string and number literals know whether whitespace comes before them`() {
        assertEquals(true, afterWhitespace("""{{ "a" }}""", TokenType.STRING_LITERAL, "a"))
        assertEquals(false, afterWhitespace("""{{"a"}}""", TokenType.STRING_LITERAL, "a"))
        assertEquals(true, afterWhitespace("{{ 42 }}", TokenType.NUMBER_LITERAL, "42"))
    }

    @Test
    fun `end of the view knows whether whitespace comes before it`() {
        assertEquals(true, afterWhitespace("a ", TokenType.EOF, ""))
        assertEquals(false, afterWhitespace("a", TokenType.EOF, ""))
    }
}
