package dev.siluet.parser

import dev.siluet.directive.BuiltInDirective
import dev.siluet.SourceLocation
import dev.siluet.exception.internal.ParseException
import dev.siluet.lexer.HtmlContext
import dev.siluet.lexer.Token
import dev.siluet.lexer.TokenType
import dev.siluet.schema.SectionSchema
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.util.IdentityHashMap

internal class SiluetParser(
    private val tokens: List<Token>,
) {
    private var sectionSchema: SectionSchema? = null

    private var current = 0

    private var blockDepth = 0

    private val depths = IdentityHashMap<ExpressionNode, Int>()
    private var nesting = 0

    fun parse(): ParseResult {
        return ParseResult(
            ast = parseAsNodeList(),
            sectionSchema = sectionSchema
        )
    }

    fun parseAsNodeList(): List<SiluetNode> {
        current = 0
        sectionSchema = null

        val nodes = mutableListOf<SiluetNode>()
        while(!isAtEnd()) {
            parseNode()?.let {
                nodes.add(it)
            }
        }

        return nodes
    }

    private fun parseNode(): SiluetNode? {
        return when {
            match(TokenType.TEXT) -> {
                val previous = previous()
                TextNode(
                    text = previous.value,
                    sourceLocation = previous.sourceLocation,
                )
            }
            match(TokenType.OPEN_EXPR) -> parsePrintNode()
            match(TokenType.AT) -> parseDirective()
            else -> {
                if(!isAtEnd()) {
                    advance()
                }
                null
            }
        }
    }

    private fun parsePrintNode(): PrintNode {
        val startToken = previous()
        val expr = parseExpression()
        val filters = mutableListOf<FilterCallNode>()

        while(match(TokenType.PIPE)) {
            filters.add(parseFilterCall())
        }

        consume(TokenType.CLOSE_EXPR, "Expected '}}' to close the print expression.")
        return PrintNode(
            expression = expr,
            filters = filters,
            htmlContext = startToken.htmlContext,
            afterWhitespace = startToken.afterWhitespace,
            sourceLocation = expr.sourceLocation
        )
    }

    private fun parseDirective(): SiluetNode? {
        val atToken = previous()
        val nameToken = consume(TokenType.IDENTIFIER, "Expected a directive name after '@'.")
        val sourceLocation = nameToken.sourceLocation
        val directive = BuiltInDirective.of(nameToken.value)

        if((directive == BuiltInDirective.COMPONENT || directive == BuiltInDirective.SECTIONS) && atToken.htmlContext != HtmlContext.Content) {
            throw ParseException(
                "'@${nameToken.value}' can only be used in text between tags, not inside a tag or a comment.",
                sourceLocation = sourceLocation
            )
        }

        return when (directive) {
            BuiltInDirective.IF -> parseIfDirective(sourceLocation)
            BuiltInDirective.FOR -> parseForDirective(sourceLocation)
            BuiltInDirective.COMPONENT -> parseComponentDirective(sourceLocation)
            BuiltInDirective.SECTIONS -> parseSectionsComponent(sourceLocation)
            BuiltInDirective.PAGINATE -> parsePaginateDirective(sourceLocation)
            BuiltInDirective.SCHEMA -> {
                parseSchemaDirective(sourceLocation)
                null
            }
            BuiltInDirective.ELSE -> throw ParseException(
                "'@else' must directly follow the block of an '@if', e.g. '@if(condition) { ... } @else { ... }'.",
                sourceLocation = sourceLocation
            )
            else -> parseCustomDirective(nameToken.value, sourceLocation)
        }
    }

    private fun parseIfDirective(
        sourceLocation: SourceLocation,
    ): IfNode {
        consume(TokenType.LPAREN, "Directive '@if' requires parentheses, e.g. '@if(...)'.", sourceLocation)
        val condition = parseArgument()
        consume(TokenType.RPAREN, "Expected ')' to close the '@if' condition.")

        consume(TokenType.LBRACE, "Directive '@if' requires a block, e.g. '@if(condition) { ... }'.", sourceLocation)
        val thenBody = parseBlock("if", sourceLocation)

        var elseBody: List<SiluetNode>? = null
        if(checkDirective("else")) {
            advance()
            val elseName = advance()
            consume(TokenType.LBRACE, "Directive '@else' requires a block, e.g. '@else { ... }'.", elseName.sourceLocation)
            elseBody = parseBlock("else", elseName.sourceLocation)
        }

        return IfNode(
            condition = condition,
            thenBody = thenBody,
            elseBody = elseBody,
            sourceLocation = sourceLocation
        )
    }

    private fun parseForDirective(
        sourceLocation: SourceLocation
    ): ForNode {
        consume(TokenType.LPAREN, "Directive '@for' requires parentheses, e.g. '@for(...)'.", sourceLocation)
        val loopVar = consume(TokenType.IDENTIFIER, "Expected a loop variable name in '@for', e.g. '@for(item in items)'.").value
        consume(TokenType.KEYWORD_IN, "Expected 'in' after the loop variable in '@for', e.g. '@for(item in items)'.")
        val collection = parseArgument()
        consume(TokenType.RPAREN, "Expected ')' to close the '@for' loop definition.")

        consume(TokenType.LBRACE, "Directive '@for' requires a block, e.g. '@for(item in items) { ... }'.", sourceLocation)
        val body = parseBlock("for", sourceLocation)

        return ForNode(
            variableName = loopVar,
            collectionExpression = collection,
            body = body,
            sourceLocation = sourceLocation
        )
    }

    private fun parseComponentDirective(
        sourceLocation: SourceLocation
    ): ComponentNode {
        consume(TokenType.LPAREN, "Directive '@component' requires parentheses, e.g. '@component(...)'.", sourceLocation)
        val nameExpression = parseExpression()

        val props = mutableMapOf<String, ExpressionNode>()

        while(match(TokenType.COMMA)){
            if (check(TokenType.IDENTIFIER) && peek(1).type == TokenType.ASSIGN) {
                val keyToken = advance()
                advance() // Consume ASSIGN
                val valueExpr = parseArgument()
                props[keyToken.value] = valueExpr
            } else {
                throw ParseException(
                    "'@component' takes the component name followed by named arguments only, e.g. '@component(\"card\", title = product.name)'.",
                    sourceLocation = peek().sourceLocation,
                )
            }
        }

        consume(TokenType.RPAREN, "Expected ')' to close the '@component' arguments.")

        return ComponentNode(
            componentName = nameExpression,
            properties = props,
            sourceLocation = sourceLocation
        )
    }

    private fun parseSectionsComponent(
        sourceLocation: SourceLocation
    ): SectionsNode {
        consume(TokenType.LPAREN, "Directive '@sections' requires parentheses, e.g. '@sections(...)'.", sourceLocation)

        val nameExpression = try {
            parseExpression()
        } catch (_: ParseException) {
            null
        }

        consume(TokenType.RPAREN, "Expected ')' to close the '@sections' arguments.")
        
        return SectionsNode(
            sectionsGroupName = nameExpression,
            sourceLocation = sourceLocation
        )
    }

    private fun parsePaginateDirective(
        sourceLocation: SourceLocation
    ): PaginateNode {
        consume(TokenType.LPAREN, "Directive '@paginate' requires parentheses, e.g. '@paginate(...)'.", sourceLocation)
        val collectionExpression = parseArgument()
        consume(TokenType.KEYWORD_AS, "Expected 'as' after the collection in '@paginate', e.g. '@paginate(products as page by 10, pageParamName = \"products\")'.")
        val variableName = consume(TokenType.IDENTIFIER, "Expected a variable name after 'as' in '@paginate'.").value
        consume(TokenType.KEYWORD_BY, "Expected 'by' after the variable name in '@paginate', e.g. '@paginate(products as page by 10, pageParamName = \"products\")'.")
        val pageSizeExpression = parseArgument()

        var pageNumberExpression: ExpressionNode? = null
        var pageParamNameExpression: ExpressionNode? = null

        while(match(TokenType.COMMA)){
            if (check(TokenType.IDENTIFIER) && peek(1).type == TokenType.ASSIGN) {
                val keyToken = advance()
                if(keyToken.value == "page"){
                    advance() // Consume ASSIGN
                    pageNumberExpression = parseArgument()
                } else if (keyToken.value == "pageParamName") {
                    advance() // Consume ASSIGN
                    pageParamNameExpression = parseArgument()
                } else {
                    throw ParseException(
                        "Unknown argument '${keyToken.value}' in '@paginate'. The named arguments are 'page' and 'pageParamName'.",
                        sourceLocation = keyToken.sourceLocation
                    )
                }

            } else {
                val currentToken = peek()
                throw ParseException(
                    "'@paginate' accepts only the named arguments 'page' and 'pageParamName' after 'by', e.g. '@paginate(products as page by 10, pageParamName = \"products\")'.",
                    sourceLocation = currentToken.sourceLocation
                )
            }
        }

        consume(TokenType.RPAREN, "Expected ')' to close the '@paginate' arguments.")

        if(pageNumberExpression == null && pageParamNameExpression == null) {
            throw ParseException(
                "Directive '@paginate' requires 'page' or 'pageParamName', e.g. '@paginate(products as page by 10, pageParamName = \"products\")'.",
                sourceLocation = sourceLocation
            )
        }

        if(pageNumberExpression != null && pageParamNameExpression != null) {
            throw ParseException(
                "Directive '@paginate' takes either 'page' or 'pageParamName', not both.",
                sourceLocation = sourceLocation
            )
        }

        consume(TokenType.LBRACE, "Directive '@paginate' requires a block, e.g. '@paginate(products as page by 10, pageParamName = \"products\") { ... }'.", sourceLocation)
        val block = parseBlock("paginate", sourceLocation)

        return PaginateNode(
            collectionExpression = collectionExpression,
            variableName = variableName,
            pageSizeExpression = pageSizeExpression,
            pageNumberExpression = pageNumberExpression,
            pageParamNameExpression = pageParamNameExpression,
            body = block,
            sourceLocation = sourceLocation
        )
    }

    private fun parseSchemaDirective(
        sourceLocation: SourceLocation
    ) {
        consume(TokenType.LBRACE, "Directive '@schema' requires a block, e.g. '@schema { ... }'.", sourceLocation)
        var bracesDepth = 1
        val builder = StringBuilder()
        builder.append('{')

        while(!isAtEnd()){
            val currentToken = advance()
            when(currentToken.type) {
                TokenType.LBRACE -> bracesDepth++
                TokenType.RBRACE -> bracesDepth--
                TokenType.EOF -> break
                else -> {}
            }

            builder.append(currentToken.value)

            if(bracesDepth == 0){
                break
            }
        }

        if(bracesDepth > 0) {
            throw ParseException(
                "Unclosed block of '@schema': missing '}'.",
                sourceLocation = sourceLocation
            )
        }

        sectionSchema = try {
            Json.decodeFromString<SectionSchema>(builder.toString())
        } catch (e: SerializationException) {
            throw ParseException(
                "Invalid JSON in '@schema': ${e.message}",
                sourceLocation = sourceLocation
            )
        }
    }

    private fun parseCustomDirective(
        name: String,
        sourceLocation: SourceLocation,
    ): DirectiveNode {
        val args = mutableListOf<ExpressionNode>()
        val namedArgs = mutableMapOf<String, ExpressionNode>()

        consume(TokenType.LPAREN, "Directive '@$name' requires parentheses, e.g. '@$name(...)'.", sourceLocation)

        if(!check(TokenType.RPAREN)) {
            do {
                if(check(TokenType.IDENTIFIER) && peek(1).type == TokenType.ASSIGN) {
                    val nameToken = advance()
                    advance() // consume ASSIGN
                    val valueExpression = parseArgument()
                    if (namedArgs.containsKey(nameToken.value)) {
                        throw ParseException(
                            "Duplicate named argument '${nameToken.value}' in directive '$name'.",
                            sourceLocation = nameToken.sourceLocation
                        )
                    }
                    namedArgs[nameToken.value] = valueExpression
                } else {
                    if (namedArgs.isNotEmpty()) {
                        val currentToken = peek()
                        throw ParseException(
                            "Positional arguments must come before named arguments in '@$name'.",
                            sourceLocation = currentToken.sourceLocation
                        )
                    }
                    args.add(parseArgument())
                }
            } while (match(TokenType.COMMA))
        }
        consume(TokenType.RPAREN, "Expected ')' to close the arguments of '@$name'.")

        val body = if(match(TokenType.LBRACE)) {
            parseBlock(name, sourceLocation)
        } else {
            null
        }

        return DirectiveNode(
            name = name,
            arguments = args,
            namedArguments = namedArgs,
            body = body,
            sourceLocation = sourceLocation
        )
    }

    private fun parseBlock(
        directiveName: String,
        directiveLocation: SourceLocation
    ): List<SiluetNode> {
        if(++blockDepth > MAX_BLOCK_DEPTH) {
            throw ParseException(
                BLOCKS_TOO_DEEP,
                sourceLocation = directiveLocation
            )
        }

        val body = mutableListOf<SiluetNode>()
        while(!check(TokenType.RBRACE) && !isAtEnd()) {
            parseNode()?.let {
                body.add(it)
            }
        }
        consume(TokenType.RBRACE, "Unclosed block of '@$directiveName': missing '}'.", directiveLocation)

        blockDepth--
        return body
    }

    // --- EXPRESSION LEVEL PARSING ---

    private fun parseExpression(): ExpressionNode = parseLogicalOr()

    private fun parseLogicalOr(): ExpressionNode {
        var expr = parseLogicalAnd()
        while(match(TokenType.OR)) {
            val previous = previous()
            val right = parseLogicalAnd()
            expr = deep(BinaryOpNode(
                left = expr,
                operator = BinaryOperator.OR,
                right = right,
                previous.sourceLocation
            ), expr, right)
        }
        return expr
    }

    private fun parseLogicalAnd(): ExpressionNode {
        var expr = parseEquality()
        while(match(TokenType.AND)) {
            val previous = previous()
            val right = parseEquality()
            expr = deep(BinaryOpNode(
                left = expr,
                operator = BinaryOperator.AND,
                right = right,
                previous.sourceLocation
            ), expr, right)
        }
        return expr
    }

    private fun parseEquality(): ExpressionNode {
        var expr = parseComparison()
        while(match(TokenType.EQUALS, TokenType.NOT_EQUALS)) {
            val previous = previous()
            val op = if (previous.type == TokenType.EQUALS) {
                BinaryOperator.EQUALS
            } else {
                BinaryOperator.NOT_EQUALS
            }
            val right = parseComparison()
            expr = deep(BinaryOpNode(
                left = expr,
                operator = op,
                right = right,
                previous.sourceLocation
            ), expr, right)
        }
        return expr
    }

    private fun parseComparison(): ExpressionNode {
        var expr = parseUnary()
        while (match(TokenType.LESS_THAN, TokenType.LESS_OR_EQUAL, TokenType.GREATER_THAN, TokenType.GREATER_OR_EQUAL)){
            val previous = previous()
            val op = when (previous.type) {
                TokenType.LESS_THAN -> BinaryOperator.LESS_THEN
                TokenType.LESS_OR_EQUAL -> BinaryOperator.LESS_OR_EQUAL
                TokenType.GREATER_THAN -> BinaryOperator.GREATER_THAN
                else -> BinaryOperator.GREATER_OR_EQUAL
            }
            val right = parseUnary()
            expr = deep(BinaryOpNode(
                left = expr,
                operator = op,
                right = right,
                previous.sourceLocation
            ), expr, right)
        }
        return expr
    }

    private fun parseUnary(): ExpressionNode {
        if(match(TokenType.NOT)){
            val previous = previous()
            enterNesting(previous.sourceLocation)
            val right = parseUnary()
            nesting--
            return deep(UnaryOpNode(
                operator = UnaryOperator.NOT,
                operand = right,
                previous.sourceLocation
            ), right)
        }
        return parsePostfix()
    }

    private fun parsePostfix(): ExpressionNode {
        var expr = parsePrimary()

        while(match(TokenType.DOT)) {
            val propToken = consume(TokenType.IDENTIFIER, "Expected a property name after '.'.")
            expr = deep(PropertyAccessNode(
                receiver = expr,
                propertyName = propToken.value,
                sourceLocation = propToken.sourceLocation
            ), expr)
        }

        return expr
    }

    private fun parsePrimary(): ExpressionNode {
        val token = peek()

        return when {
            match(TokenType.NULL_LITERAL) -> LiteralNode(
                value = null,
                sourceLocation = token.sourceLocation
            )
            match(TokenType.BOOLEAN_LITERAL) -> LiteralNode(
                value = token.value.toBoolean(),
                sourceLocation = token.sourceLocation
            )
            match(TokenType.NUMBER_LITERAL) -> {
                val text = token.value

                val num: Number = if(text.contains(".")) {
                    text.toDoubleOrNull()
                } else {
                    text.toIntOrNull() ?: text.toLongOrNull()
                } ?: throw ParseException(
                    "Invalid number literal '$text'.",
                    sourceLocation = token.sourceLocation,
                )

                LiteralNode(
                    value = num,
                    sourceLocation = token.sourceLocation
                )
            }
            match(TokenType.STRING_LITERAL) -> LiteralNode(
                token.value,
                sourceLocation = token.sourceLocation
            )
            match(TokenType.GLOBAL_IDENTIFIER) -> GlobalVariableNode(
                name = token.value,
                sourceLocation = token.sourceLocation
            )
            match(TokenType.IDENTIFIER) -> VariableNode(
                name = token.value,
                sourceLocation = token.sourceLocation
            )
            match(TokenType.LPAREN) -> {
                enterNesting(token.sourceLocation)
                val expr = parseExpression()

                val filters = mutableListOf<FilterCallNode>()
                while (match(TokenType.PIPE)) {
                    filters.add(parseFilterCall())
                }

                nesting--
                consume(TokenType.RPAREN, "Expected ')' to close the grouped expression.")

                val depth = (depths[expr] ?: 0) + 1
                if(depth > MAX_EXPRESSION_DEPTH) {
                    throw ParseException(
                        EXPRESSION_TOO_DEEP,
                        sourceLocation = token.sourceLocation
                    )
                }
                depths[expr] = depth
                if(filters.isNotEmpty()) {
                    deep(
                        FilteredExpressionNode(
                            expression = expr,
                            filters = filters,
                            sourceLocation = token.sourceLocation
                        ),
                        expr,
                        *filters.flatMap { it.arguments + it.namedArguments.values }.toTypedArray()
                    )
                } else {
                    expr
                }
            }
            else -> throw ParseException(
                "Unexpected ${describe(peek())} in expression.",
                sourceLocation = token.sourceLocation
            )
        }
    }

    private fun parseFilterCall(): FilterCallNode {
        val filterNameIdentifier = consume(TokenType.IDENTIFIER, "Expected a filter name after '|'.")

        val args = mutableListOf<ExpressionNode>()
        val namedArgs = mutableMapOf<String, ExpressionNode>()

        if(match(TokenType.LPAREN)){
            if(!check(TokenType.RPAREN)) {
                do {
                    if(check(TokenType.IDENTIFIER) && peek(1).type == TokenType.ASSIGN) {
                        val nameToken = advance()
                        advance() // consume ASSIGN
                        val valueExpression = parseArgument()
                        if(namedArgs.containsKey(nameToken.value)) {
                            throw ParseException(
                                "Duplicate named argument '${nameToken.value}' in filter '${filterNameIdentifier.value}'.",
                                sourceLocation = nameToken.sourceLocation
                            )
                        }
                        namedArgs[nameToken.value] = valueExpression
                    } else {
                        if (namedArgs.isNotEmpty()) {
                            val currentToken = peek()
                            throw ParseException(
                                "Positional arguments must come before named arguments in filter '${filterNameIdentifier.value}'.",
                                sourceLocation = currentToken.sourceLocation
                            )
                        }
                        args.add(parseArgument())
                    }
                } while (match(TokenType.COMMA))
            }
            consume(TokenType.RPAREN, "Expected ')' to close the arguments of filter '${filterNameIdentifier.value}'.")
        }

        return FilterCallNode(
            name = filterNameIdentifier.value,
            arguments = args,
            namedArguments = namedArgs,
            sourceLocation = filterNameIdentifier.sourceLocation
        )
    }

    private fun parseArgument(): ExpressionNode {
        val expr = parseExpression()
        if (check(TokenType.PIPE)) {
            throw ParseException(
                "A filter inside an expression needs parentheses, e.g. '(price | money)'.",
                sourceLocation = peek().sourceLocation,
            )
        }
        return expr
    }

    // --- CURSOR HELPERS ---

    private fun match(vararg types: TokenType): Boolean {
        for (type in types) {
            if (check(type)) {
                advance()
                return true
            }
        }
        return false
    }

    private fun check(type: TokenType): Boolean {
        if(isAtEnd()) {
            return false
        }
        return peek().type == type
    }

    private fun checkDirective(name: String): Boolean {
        val saveIndex = current

        while (!isAtEnd() && peek().type == TokenType.TEXT && peek().value.isBlank()) {
            advance()
        }

        if(peek().type == TokenType.AT && current + 1 < tokens.size) {
            val next = peek(1)
            return next.type == TokenType.IDENTIFIER && next.value == name
        }

        current = saveIndex
        return false
    }

    private fun <T : ExpressionNode> deep(node: T, vararg children: ExpressionNode): T {
        val depth = 1 + (children.maxOfOrNull { depths[it] ?: 0 } ?: 0)
        if(depth > MAX_EXPRESSION_DEPTH) {
            throw ParseException(EXPRESSION_TOO_DEEP, node.sourceLocation)
        }
        depths[node] = depth
        return node
    }

    private fun enterNesting(location: SourceLocation) {
        if(++nesting > MAX_EXPRESSION_DEPTH) {
            throw ParseException(EXPRESSION_TOO_DEEP, location)
        }
    }

    private fun advance(): Token {
        if(!isAtEnd()){
            current++
        }
        return previous()
    }

    private fun isAtEnd(): Boolean {
        return peek().type == TokenType.EOF
    }

    private fun peek(offset: Int = 0): Token {
        return tokens[current + offset]
    }

    private fun previous(): Token {
        return tokens[current - 1]
    }

    private fun describe(token: Token): String = when (token.type) {
        TokenType.EOF -> "end of file"
        TokenType.TEXT -> "text '${token.value.trim().take(20)}'"
        TokenType.GLOBAL_IDENTIFIER -> "'$${token.value}'"
        else -> "'${token.value}'"
    }

    private fun consume(type: TokenType, errorMessage: String, sourceLocation: SourceLocation? = null): Token {
        if(check(type)){
            return advance()
        }
        val currentToken = peek()
        throw ParseException(
            "$errorMessage Found ${describe(currentToken)}.",
            sourceLocation = sourceLocation ?: currentToken.sourceLocation
        )
    }

    internal companion object {
        const val MAX_BLOCK_DEPTH = 128
        const val BLOCKS_TOO_DEEP = "Blocks are nested too deeply (more than 128 levels)."

        const val MAX_EXPRESSION_DEPTH = 64
        const val EXPRESSION_TOO_DEEP = "Expression is nested too deeply (more than 64 levels)."
    }
}
