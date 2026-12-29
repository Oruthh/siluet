package dev.siluet.lexer

import dev.siluet.SourceLocation
import dev.siluet.directive.BuiltInDirective
import dev.siluet.exception.internal.InvalidHtmlException
import dev.siluet.exception.internal.LexerException
import dev.siluet.html.isHtmlWhitespace

internal class SiluetLexer(
    private val source: String,
    private val filePath: String = "<inline>"
) {
    private val htmlContextTracker = HtmlContextTracker(source)

    private var cursor: Int = 0
    private var line: Int = 1
    private var column: Int = 1

    private enum class Mode {
        TEXT,
        EXPRESSION,
        DIRECTIVE
    }
    private var mode: Mode = Mode.TEXT
    private var braceDepth: Int = 0
    private var bracketDepth: Int = 0
    private var isExpressionOpen: Boolean = false
    private var openPrint: Pair<HtmlContext, SourceLocation>? = null

    private val blockContexts = ArrayDeque<HtmlContext>()

    private var directiveStartLine: Int = -1
    private var directiveStartColumn: Int = -1

    fun tokenize(): List<Token> {
        val tokens = mutableListOf<Token>()

        while (!isAtEnd()) {
            when (mode) {
                Mode.TEXT -> scanText(tokens)
                Mode.EXPRESSION -> scanExpression(tokens)
                Mode.DIRECTIVE -> scanDirective(tokens)
            }
        }

        if(mode == Mode.DIRECTIVE) {
            val lastToken = tokens.last()
            throw LexerException(
                "'@${lastToken.value}' must be followed by '(' or '{'. Use '\\@' to print a literal '@'.",
                sourceLocation = SourceLocation(
                    filePath = filePath,
                    line = directiveStartLine,
                    column = directiveStartColumn + 1
                )
            )
        }

        if(source.endsWith("<") || source.endsWith("</")) {
            throw LexerException(
                TAG_START_CUT,
                sourceLocation = calculateSourceLocation(source.lastIndexOf('<'))
            )
        }

        val unclosedHtml = htmlContextTracker.unclosed()
        if(unclosedHtml != null){
            throw LexerException(
                unclosedHtml.message,
                sourceLocation = calculateSourceLocation(unclosedHtml.index)
            )
        }

        tokens.add(
            Token(
                type = TokenType.EOF,
                value = "",
                sourceLocation = SourceLocation(
                    filePath = filePath,
                    line = line,
                    column = column
                ),
                htmlContext = htmlContextTracker.context,
                afterWhitespace = isAfterWhitespace(cursor)
            )
        )
        return tokens
    }

    private fun scanText(tokens: MutableList<Token>) {
        val startLine = line
        val startColumn = column
        val startIndex = cursor
        val startContext = htmlContextTracker.context

        val buffer = StringBuilder()

        while (!isAtEnd()) {
            val c = peek()

            val htmlContext = try {
                htmlContextTracker.advance(cursor)
            } catch (e: InvalidHtmlException) {
                throw LexerException(
                    e.message.orEmpty(),
                    sourceLocation = calculateSourceLocation(e.index)
                )
            }

            if(c == '\\' && htmlContext.directives) {
                val next = peek(1)
                if(next == '{' || next == '@' || next == '\\' || next == '}') {
                    advance()
                    buffer.append(advance())
                    continue
                }
            }

            if(c == '{' && peek(1) == '{' && htmlContext.prints) {
                flushTextToken(buffer, startLine, startColumn, startIndex, startContext, tokens)
                val exprLine = line
                val exprColumn = column
                val afterWhitespace = isAfterWhitespace(cursor)

                val context = htmlContextTracker.printContext
                val location = SourceLocation(
                    filePath = filePath,
                    line = exprLine,
                    column = exprColumn
                )

                if(context is HtmlContext.AttributeValue && context.quote == null) {
                    throw LexerException(
                        "Attribute values with printed values must be quoted, e.g. class=\"{{ value }}\".",
                        sourceLocation = location
                    )
                }
                if(context is HtmlContext.Tag && isGluedToAttributeName(cursor)) {
                    throw LexerException(GLUED_PRINT, location)
                }
                if((context is HtmlContext.Content || context is HtmlContext.Tag) && isTagNameStart(cursor)){
                    throw LexerException(TAG_NAME_PRINT, location)
                }

                when (context.embedded) {
                    EmbeddedPosition.JS_COMMENT -> throw LexerException("Values can't be printed inside a JavaScript comment.", location)
                    EmbeddedPosition.JS_REGEX -> throw LexerException("Values can't be printed inside a JavaScript regular expression.", location)
                    EmbeddedPosition.JS_AMBIGUOUS -> throw LexerException(
                        "Values can't be printed after a '/' that may be a division or a regular expression. " +
                                "Put ';' before a regular expression, or parentheses around the value being divided, e.g. ({}) / 2.",
                        location
                    )
                    EmbeddedPosition.CSS_COMMENT -> throw LexerException("Values can't be printed inside a CSS comment.", location)
                    EmbeddedPosition.CSS_URL -> throw LexerException("Values printed in url() must be quoted, e.g. url(\"{{ value }}\").", location)
                    EmbeddedPosition.CSS_IMPORT -> throw LexerException("Values can't be printed in @import.", location)
                    else -> {}
                }

                openPrint = context to location

                advance()
                advance()
                tokens.add(
                    Token(
                        type = TokenType.OPEN_EXPR,
                        value = "{{",
                        sourceLocation = location,
                        htmlContext = context,
                        afterWhitespace = afterWhitespace
                    )
                )
                mode = Mode.EXPRESSION
                isExpressionOpen = true
                return
            }

            if (c == '}' && peek(1) == '}' && isExpressionOpen && htmlContext.prints) {
                val braceLine = line
                val braceColumn = column
                val afterWhitespace = isAfterWhitespace(cursor)

                advance()
                advance()
                tokens.add(
                    Token(
                        type = TokenType.CLOSE_EXPR,
                        value = "}}",
                        sourceLocation = SourceLocation(
                            filePath = filePath,
                            line = braceLine,
                            column = braceColumn
                        ),
                        htmlContext = htmlContextTracker.context,
                        afterWhitespace = afterWhitespace
                    )
                )
                isExpressionOpen = false
                return
            }

            if (c == '}' && braceDepth > 0 && htmlContext.directives) {
                flushTextToken(buffer, startLine, startColumn, startIndex, startContext, tokens)

                checkBlockEnd(blockContexts.removeLast())

                val braceLine = line
                val braceColumn = column
                val afterWhitespace = isAfterWhitespace(cursor)

                advance()
                braceDepth--
                tokens.add(
                    Token(
                        type = TokenType.RBRACE,
                        value = "}",
                        sourceLocation = SourceLocation(
                            filePath = filePath,
                            line = braceLine,
                            column = braceColumn
                        ),
                        htmlContext = htmlContextTracker.context,
                        afterWhitespace = afterWhitespace
                    )
                )
                return
            }

            if(c == '@' && peek(1).isLetter() && htmlContext.directives) {
                if(isTagNameStart(cursor)) {
                    throw LexerException(
                        TAG_NAME_PRINT,
                        sourceLocation = SourceLocation(
                            filePath = filePath,
                            line = line,
                            column = column
                        )
                    )
                }

                if(htmlContext is HtmlContext.Tag && isGluedToAttributeName(cursor)) {
                    throw LexerException(GLUED_BLOCK, SourceLocation(filePath, line, column))
                }

                flushTextToken(buffer, startLine, startColumn, startIndex, startContext, tokens)
                val atLine = line
                val atColumn = column
                val afterWhitespace = isAfterWhitespace(cursor)

                advance()
                tokens.add(
                    Token(
                        type = TokenType.AT,
                        value = "@",
                        sourceLocation = SourceLocation(
                            filePath = filePath,
                            line = atLine,
                            column = atColumn
                        ),
                        htmlContext = htmlContextTracker.context,
                        afterWhitespace = afterWhitespace
                    )
                )
                mode = Mode.DIRECTIVE
                directiveStartLine = atLine
                directiveStartColumn = atColumn
                return
            }

            buffer.append(advance())
        }

        flushTextToken(buffer, startLine, startColumn, startIndex, startContext, tokens)
    }

    private fun flushTextToken(
        buffer: StringBuilder,
        startLine: Int,
        startColumn: Int,
        startIndex: Int,
        startContext: HtmlContext,
        tokens: MutableList<Token>
    ) {
        if(buffer.isNotEmpty()) {
            tokens.add(
                Token(
                    type = TokenType.TEXT,
                    value = buffer.toString(),
                    sourceLocation = SourceLocation(
                        filePath = filePath,
                        line = startLine,
                        column = startColumn
                    ),
                    htmlContext = startContext,
                    afterWhitespace = isAfterWhitespace(startIndex)
                )
            )
            buffer.setLength(0)
        }
    }

    private fun scanExpression(tokens: MutableList<Token>) {
        skipWhitespaces()
        if(isAtEnd()) {
            return
        }

        val tokenLine = line
        val tokenColumn = column
        val afterWhitespace = isAfterWhitespace(cursor)

        val c = advance()

        when(c) {
            '}' -> {
                if(peek() == '}'){
                    val print = openPrint

                    if(print != null && print.first is HtmlContext.Tag){
                        var i = cursor + 1
                        if(i < source.length && joinsAttributeName(source[i])) {
                            throw LexerException(GLUED_PRINT, print.second)
                        }
                        while(i < source.length && source[i].isHtmlWhitespace()) {
                            i++
                        }
                        if(i < source.length && source[i] == '=') {
                            throw LexerException(GLUED_PRINT, print.second)
                        }
                    }

                    advance()
                    tokens.add(
                        Token(
                            type = TokenType.CLOSE_EXPR,
                            value = "}}",
                            sourceLocation = SourceLocation(
                                filePath = filePath,
                                line = tokenLine,
                                column = tokenColumn
                            ),
                            htmlContext = htmlContextTracker.context,
                            afterWhitespace = afterWhitespace
                        )
                    )
                    mode = Mode.TEXT
                    isExpressionOpen = false
                    openPrint = null
                } else {
                    tokens.add(
                        Token(
                            type = TokenType.RBRACE,
                            value = "}",
                            sourceLocation = SourceLocation(
                                filePath = filePath,
                                line = tokenLine,
                                column = tokenColumn
                            ),
                            htmlContext = htmlContextTracker.context,
                            afterWhitespace = afterWhitespace
                        )
                    )
                }
            }
            '{' -> {
                braceDepth++
                blockContexts.addLast(htmlContextTracker.context)
                tokens.add(
                    Token(
                        type = TokenType.LBRACE,
                        value = "{",
                        sourceLocation = SourceLocation(
                            filePath = filePath,
                            line = tokenLine,
                            column = tokenColumn
                        ),
                        htmlContext = htmlContextTracker.context,
                        afterWhitespace = afterWhitespace
                    )
                )
                mode = Mode.TEXT
            }
            '(' -> {
                bracketDepth++
                tokens.add(
                    Token(
                        type = TokenType.LPAREN,
                        value = "(",
                        sourceLocation = SourceLocation(
                            filePath = filePath,
                            line = tokenLine,
                            column = tokenColumn
                        ),
                        htmlContext = htmlContextTracker.context,
                        afterWhitespace = afterWhitespace
                    )
                )
            }
            ')' -> {
                bracketDepth--
                tokens.add(
                    Token(
                        type = TokenType.RPAREN,
                        value = ")",
                        sourceLocation = SourceLocation(
                            filePath = filePath,
                            line = tokenLine,
                            column = tokenColumn
                        ),
                        htmlContext = htmlContextTracker.context,
                        afterWhitespace = afterWhitespace
                    )
                )

                if(!isExpressionOpen && bracketDepth <= 0){
                    peekNonWhitespace()?.let { (nextChar, nextCharOffset) ->
                        if(nextChar != '{' || peek(nextCharOffset + 1) == '{') {
                            mode = Mode.TEXT
                        }
                    } ?: run {
                        mode = Mode.TEXT
                    }
                }
            }
            '|' -> {
                if(peek() == '|') {
                    advance()
                    tokens.add(
                        Token(
                            type = TokenType.OR,
                            value = "||",
                            sourceLocation = SourceLocation(
                                filePath = filePath,
                                line = tokenLine,
                                column = tokenColumn
                            ),
                            htmlContext = htmlContextTracker.context,
                            afterWhitespace = afterWhitespace
                        )
                    )
                } else {
                    tokens.add(
                        Token(
                            type = TokenType.PIPE,
                            value = "|",
                            sourceLocation = SourceLocation(
                                filePath = filePath,
                                line = tokenLine,
                                column = tokenColumn
                            ),
                            htmlContext = htmlContextTracker.context,
                            afterWhitespace = afterWhitespace
                        )
                    )
                }
            }
            '.' -> {
                tokens.add(
                    Token(
                        type = TokenType.DOT,
                        value = ".",
                        sourceLocation = SourceLocation(
                            filePath = filePath,
                            line = tokenLine,
                            column = tokenColumn
                        ),
                        htmlContext = htmlContextTracker.context,
                        afterWhitespace = afterWhitespace
                    )
                )
            }
            ',' -> {
                tokens.add(
                    Token(
                        type = TokenType.COMMA,
                        value = ",",
                        sourceLocation = SourceLocation(
                            filePath = filePath,
                            line = tokenLine,
                            column = tokenColumn
                        ),
                        htmlContext = htmlContextTracker.context,
                        afterWhitespace = afterWhitespace
                    )
                )
            }
            '=' -> {
                if(match('=')){
                    tokens.add(
                        Token(
                            type = TokenType.EQUALS,
                            value = "==",
                            sourceLocation = SourceLocation(
                                filePath = filePath,
                                line = tokenLine,
                                column = tokenColumn
                            ),
                            htmlContext = htmlContextTracker.context,
                            afterWhitespace = afterWhitespace
                        )
                    )
                } else {
                    tokens.add(
                        Token(
                            type = TokenType.ASSIGN,
                            value = "=",
                            sourceLocation = SourceLocation(
                                filePath = filePath,
                                line = tokenLine,
                                column = tokenColumn
                            ),
                            htmlContext = htmlContextTracker.context,
                            afterWhitespace = afterWhitespace
                        )
                    )
                }
            }
            '!' -> {
                if(match('=')){
                    tokens.add(
                        Token(
                            type = TokenType.NOT_EQUALS,
                            value = "!=",
                            sourceLocation = SourceLocation(
                                filePath = filePath,
                                line = tokenLine,
                                column = tokenColumn
                            ),
                            htmlContext = htmlContextTracker.context,
                            afterWhitespace = afterWhitespace
                        )
                    )
                } else {
                    tokens.add(
                        Token(
                            type = TokenType.NOT,
                            value = "!",
                            sourceLocation = SourceLocation(
                                filePath = filePath,
                                line = tokenLine,
                                column = tokenColumn
                            ),
                            htmlContext = htmlContextTracker.context,
                            afterWhitespace = afterWhitespace
                        )
                    )
                }
            }
            '<' -> {
                if(match('=')){
                    tokens.add(
                        Token(
                            type = TokenType.LESS_OR_EQUAL,
                            value = "<=",
                            sourceLocation = SourceLocation(
                                filePath = filePath,
                                line = tokenLine,
                                column = tokenColumn
                            ),
                            htmlContext = htmlContextTracker.context,
                            afterWhitespace = afterWhitespace
                        )
                    )
                } else {
                    tokens.add(
                        Token(
                            type = TokenType.LESS_THAN,
                            value = "<",
                            sourceLocation = SourceLocation(
                                filePath = filePath,
                                line = tokenLine,
                                column = tokenColumn
                            ),
                            htmlContext = htmlContextTracker.context,
                            afterWhitespace = afterWhitespace
                        )
                    )
                }
            }
            '>' -> {
                if(match('=')){
                    tokens.add(
                        Token(
                            type = TokenType.GREATER_OR_EQUAL,
                            value = ">=",
                            sourceLocation = SourceLocation(
                                filePath = filePath,
                                line = tokenLine,
                                column = tokenColumn
                            ),
                            htmlContext = htmlContextTracker.context,
                            afterWhitespace = afterWhitespace
                        )
                    )
                } else {
                    tokens.add(
                        Token(
                            type = TokenType.GREATER_THAN,
                            value = ">",
                            sourceLocation = SourceLocation(
                                filePath = filePath,
                                line = tokenLine,
                                column = tokenColumn
                            ),
                            htmlContext = htmlContextTracker.context,
                            afterWhitespace = afterWhitespace
                        )
                    )
                }
            }
            '&' -> {
                if(match('&')){
                    tokens.add(
                        Token(
                            type = TokenType.AND,
                            value = "&&",
                            sourceLocation = SourceLocation(
                                filePath = filePath,
                                line = tokenLine,
                                column = tokenColumn
                            ),
                            htmlContext = htmlContextTracker.context,
                            afterWhitespace = afterWhitespace
                        )
                    )
                } else {
                    throw LexerException(
                        "Single '&'. Did you mean '&&'?",
                        sourceLocation = SourceLocation(
                            filePath = filePath,
                            line = tokenLine,
                            column = tokenColumn
                        )
                    )
                }
            }
            '"', '\'' -> {
                scanStringLiteral(c, tokenLine, tokenColumn, tokens)
            }
            '$' -> {
                scanGlobalIdentifier(tokenLine, tokenColumn, tokens)
            }
            else -> {
                when {
                    c.isDigit() -> {
                        scanNumberLiteral(c, tokenLine, tokenColumn, tokens)
                    }
                    c.isLetter() -> {
                        scanIdentifierOrKeyword(c, tokenLine, tokenColumn, tokens)
                    }
                    else -> {
                        throw LexerException(
                            "Unexpected character '$c'",
                            sourceLocation = SourceLocation(
                                filePath = filePath,
                                line = tokenLine,
                                column = tokenColumn
                            )
                        )
                    }
                }
            }
        }
    }

    private fun scanDirective(tokens: MutableList<Token>) {
        skipWhitespaces()
        if(isAtEnd()) {
            return
        }

        val tokenLine = line
        val tokenColumn = column
        val currentToken = tokens.last()
        val afterWhitespace = isAfterWhitespace(cursor)

        val c = advance()

        when(c) {
            '{' -> {
                if(peek() == '{'){
                    throw LexerException(
                        "'@${currentToken.value}' must be followed by '(' or '{'. Use '\\@' to print a literal '@'.",
                        sourceLocation = SourceLocation(
                            filePath = filePath,
                            line = directiveStartLine,
                            column = directiveStartColumn + 1
                        )
                    )
                }
                braceDepth++
                blockContexts.addLast(htmlContextTracker.context)
                tokens.add(
                    Token(
                        type = TokenType.LBRACE,
                        value = "{",
                        sourceLocation = SourceLocation(
                            filePath = filePath,
                            line = tokenLine,
                            column = tokenColumn
                        ),
                        htmlContext = htmlContextTracker.context,
                        afterWhitespace = afterWhitespace
                    )
                )
                mode = Mode.TEXT
            }
            '(' -> {
                bracketDepth++
                tokens.add(
                    Token(
                        type = TokenType.LPAREN,
                        value = "(",
                        sourceLocation = SourceLocation(
                            filePath = filePath,
                            line = tokenLine,
                            column = tokenColumn
                        ),
                        htmlContext = htmlContextTracker.context,
                        afterWhitespace = afterWhitespace
                    )
                )
                mode = Mode.EXPRESSION
            }
            else -> {
                when {
                    c.isDigit() && currentToken.type == TokenType.AT -> {
                        scanNumberLiteral(c, tokenLine, tokenColumn, tokens)
                    }
                    c.isLetter() && currentToken.type == TokenType.AT -> {
                        scanIdentifierOrKeyword(c, tokenLine, tokenColumn, tokens)
                        if(tokens.last().value == BuiltInDirective.SCHEMA.keyword){
                            scanSchema(tokens)
                            mode = Mode.TEXT
                        }
                    }
                    else -> {
                        throw LexerException(
                            "'@${currentToken.value}' must be followed by '(' or '{'. Use '\\@' to print a literal '@'.",
                            sourceLocation = SourceLocation(
                                filePath = filePath,
                                line = directiveStartLine,
                                column = directiveStartColumn + 1
                            )
                        )
                    }
                }
            }
        }
    }

    private fun scanSchema(tokens: MutableList<Token>) {
        skipWhitespaces()
        if(isAtEnd()) {
            return
        }

        var depth = 0

        val startLine = line
        val startColumn = column
        val startContext = htmlContextTracker.context
        var textStartIndex = cursor

        val buffer = StringBuilder()

        var inQuotes = false

        while(!isAtEnd()) {
            val tokenLine = line
            val tokenColumn = column
            val tokenStart = cursor

            val c = advance()

            when(c) {
                '{' -> {
                    if(inQuotes) {
                        buffer.append(c)
                        continue
                    }
                    if(depth == 0) {
                        flushTextToken(buffer, startLine, startColumn, textStartIndex, startContext, tokens)
                        tokens.add(Token(
                            type = TokenType.LBRACE,
                            value = "{",
                            sourceLocation = SourceLocation(
                                filePath = filePath,
                                line = tokenLine,
                                column = tokenColumn
                            ),
                            htmlContext = htmlContextTracker.context,
                            afterWhitespace = isAfterWhitespace(tokenStart)
                        ))
                        textStartIndex = cursor
                    } else {
                        buffer.append(c)
                    }
                    depth++
                }
                '}' -> {
                    if(inQuotes) {
                        buffer.append(c)
                        continue
                    }
                    depth--
                    if(depth == 0) {
                        flushTextToken(buffer, startLine, startColumn, textStartIndex, startContext, tokens)
                        tokens.add(Token(
                            type = TokenType.RBRACE,
                            value = "}",
                            sourceLocation = SourceLocation(
                                filePath = filePath,
                                line = tokenLine,
                                column = tokenColumn
                            ),
                            htmlContext = htmlContextTracker.context,
                            afterWhitespace = isAfterWhitespace(tokenStart)
                        ))
                        break
                    } else {
                        buffer.append(c)
                    }
                }
                '\\' -> {
                    buffer.append(c)
                    if(!isAtEnd()) {
                        val nextChar = advance()
                        buffer.append(nextChar)
                    }
                }
                '"' -> {
                    inQuotes = !inQuotes
                    buffer.append(c)
                }
                else -> {
                    buffer.append(c)
                }
            }
        }

        flushTextToken(buffer, startLine, startColumn, textStartIndex, startContext, tokens)
    }

    private fun scanStringLiteral(quote: Char, tokenLine: Int, tokenColumn: Int, tokens: MutableList<Token>){
        val afterWhitespace = isAfterWhitespace(cursor - 1)

        val buffer = StringBuilder()
        while(!isAtEnd() && peek() != quote) {
            val c = advance()
            if(c == '\\' && !isAtEnd()) {
                when(val escaped = advance()) {
                    'n' -> buffer.append('\n')
                    't' -> buffer.append('\t')
                    'r' -> buffer.append('\r')
                    '\\' -> buffer.append('\\')
                    else -> buffer.append(escaped)
                }
            } else {
                buffer.append(c)
            }
        }

        if(isAtEnd()){
            throw LexerException(
                "Unterminated string literal",
                sourceLocation = SourceLocation(
                    filePath = filePath,
                    line = tokenLine,
                    column = tokenColumn
                )
            )
        }

        advance()
        tokens.add(
            Token(
                type = TokenType.STRING_LITERAL,
                value = buffer.toString(),
                sourceLocation = SourceLocation(
                    filePath = filePath,
                    line = tokenLine,
                    column = tokenColumn
                ),
                htmlContext = htmlContextTracker.context,
                afterWhitespace = afterWhitespace
            )
        )
    }

    private fun scanNumberLiteral(firstChar: Char, tokenLine: Int, tokenColumn: Int, tokens: MutableList<Token>){
        val afterWhitespace = isAfterWhitespace(cursor-1)

        val buffer = StringBuilder().append(firstChar)

        while(!isAtEnd() && (peek().isDigit() || peek() == '.')) {
            if(peek() == '.' && peek(1) == '.') {
                break
            }
            buffer.append(advance())
        }
        tokens.add(
            Token(
                type = TokenType.NUMBER_LITERAL,
                value = buffer.toString(),
                sourceLocation = SourceLocation(
                    filePath = filePath,
                    line = tokenLine,
                    column = tokenColumn
                ),
                htmlContext = htmlContextTracker.context,
                afterWhitespace = afterWhitespace
            )
        )
    }

    private fun scanGlobalIdentifier(tokenLine: Int, tokenColumn: Int, tokens: MutableList<Token>){
        if(!peek().isLetter()) {
            throw LexerException(
                "Expected a global object name after '$', e.g. '\$localization'",
                sourceLocation = SourceLocation(
                    filePath = filePath,
                    line = tokenLine,
                    column = tokenColumn
                )
            )
        }

        val afterWhitespace = isAfterWhitespace(cursor)

        val buffer = StringBuilder()
        while(!isAtEnd() && (peek().isLetterOrDigit() || peek() == '_')) {
            buffer.append(advance())
        }

        tokens.add(
            Token(
                type = TokenType.GLOBAL_IDENTIFIER,
                value = buffer.toString(),
                sourceLocation = SourceLocation(
                    filePath = filePath,
                    line = tokenLine,
                    column = tokenColumn
                ),
                htmlContext = htmlContextTracker.context,
                afterWhitespace = afterWhitespace
            )
        )
    }

    private fun scanIdentifierOrKeyword(firstChar: Char, tokenLine: Int, tokenColumn: Int, tokens: MutableList<Token>){
        val afterWhitespace = isAfterWhitespace(cursor - 1)

        val buffer = StringBuilder().append(firstChar)
        while(!isAtEnd() && (peek().isLetterOrDigit() || peek() == '_')) {
            buffer.append(advance())
        }

        val text = buffer.toString()
        val tokenType = when(text) {
            "in" -> TokenType.KEYWORD_IN
            "by" -> TokenType.KEYWORD_BY
            "as" -> TokenType.KEYWORD_AS
            "true", "false" -> TokenType.BOOLEAN_LITERAL
            "null" -> TokenType.NULL_LITERAL
            else -> TokenType.IDENTIFIER
        }

        tokens.add(
            Token(
                type = tokenType,
                value = text,
                sourceLocation = SourceLocation(
                    filePath = filePath,
                    line = tokenLine,
                    column = tokenColumn
                ),
                htmlContext = htmlContextTracker.context,
                afterWhitespace = afterWhitespace
            )
        )
    }

    private fun checkBlockEnd(openedIn: HtmlContext) {
        val context = htmlContextTracker.context
        val location = SourceLocation(
            filePath = filePath,
            line = line,
            column = column
        )

        if(context != openedIn) {
            throw LexerException(
                "A block must end in the same place of the HTML where it starts, e.g. inside the same tag or between tags. Write whole tags in each block.",
                sourceLocation = location
            )
        }
        if(isTagNameStart(cursor)) {
            throw LexerException(
                TAG_START_CUT,
                sourceLocation = location
            )
        }
        if(context is HtmlContext.Tag) {
            val after = source.getOrNull(cursor + 1)
            val nextDirective = after == '@' && !source.startsWith("@else", cursor + 1)
            if(nextDirective || (after != null && joinsAttributeName(after))) {
                throw LexerException(GLUED_BLOCK, location)
            }

            var i = cursor + 1
            while(i < source.length && source[i].isHtmlWhitespace()) {
                i++
            }
            if(i < source.length && source[i] == '=') {
                throw LexerException(
                    "A block inside a tag cannot be followed by '='. Write the attribute name and its value outside the block or both inside it.",
                    sourceLocation = location
                )
            }
        }
    }

    private fun peek(offset: Int = 0): Char {
        val target = cursor + offset
        return if (target >= source.length) {
            '\u0000'
        } else {
            source[target]
        }
    }

    private fun peekNonWhitespace(offset: Int = 0): Pair<Char, Int>? {
        var offset = offset
        while (cursor + offset < source.length) {
            val char = source[cursor + offset]
            if(!char.isWhitespace()) {
                return char to offset
            }
            offset++
        }
        return null
    }

    private fun match(char: Char): Boolean {
        if(isAtEnd() || source[cursor] != char) {
            return false
        }
        advance()
        return true
    }

    private fun advance(): Char {
        val char = source[cursor++]
        if(char == '\n') {
            line++
            column = 1
        } else {
            column++
        }
        return char
    }

    private fun skipWhitespaces() {
        while (!isAtEnd() && peek().isWhitespace()) {
            advance()
        }
    }

    private fun isAtEnd(): Boolean {
        return cursor >= source.length
    }

    private fun isAfterWhitespace(start: Int): Boolean {
        return start > 0 && source[start - 1].isHtmlWhitespace()
    }

    private fun isGluedToAttributeName(index: Int): Boolean {
        val previous = source.getOrNull(index - 1)
            ?: return false

        if(!joinsAttributeName(previous)) {
            return false
        }
        val tagStart = source.lastIndexOf('<', index)
        return (tagStart until index).any {
            source[it].isHtmlWhitespace()
        }
    }

    private fun joinsAttributeName(c: Char): Boolean {
        return c.isLetterOrDigit() || c == '-' || c == '_' || c == ':' || c == '.'
    }

    private fun isTagNameStart(index: Int): Boolean {
        val previous = source.getOrNull(index - 1)
        return previous == '<' || (previous == '/' && source.getOrNull(index - 2) == '<')
    }

    private fun calculateSourceLocation(index: Int): SourceLocation {
        val before = source.substring(0, index)
        val line = before.count { it == '\n' } + 1
        val column = index - before.lastIndexOf('\n')

        return SourceLocation(
            filePath = filePath,
            line = line,
            column = column
        )
    }

    private companion object {
        const val GLUED_PRINT =
            "A value printed inside a tag must be separated from attribute names by whitespace, e.g. <input {{ attributes }}>."
        const val GLUED_BLOCK =
            "A directive inside a tag must be separated by whitespace from the attributes around it."
        const val TAG_NAME_PRINT =
            "Tag names cannot be printed or come from a directive. Write whole tags in the view, e.g. @if(big) { <h2>…</h2> } @else { <h3>…</h3> }."
        const val TAG_START_CUT =
            "A tag start '<' must be followed by the tag name in the same block and the same view."
    }
}
