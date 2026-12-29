package dev.siluet.view

import dev.siluet.directive.DeclaredDirective
import dev.siluet.exception.internal.ViewValidationException
import dev.siluet.filter.BuiltInFilter
import dev.siluet.filter.DeclaredFilter
import dev.siluet.lexer.EmbeddedPosition
import dev.siluet.lexer.HtmlContext
import dev.siluet.lexer.asciiLowercase
import dev.siluet.SourceLocation
import dev.siluet.parser.BinaryOpNode
import dev.siluet.parser.ComponentNode
import dev.siluet.parser.DirectiveNode
import dev.siluet.parser.ExpressionNode
import dev.siluet.parser.FilterCallNode
import dev.siluet.parser.FilteredExpressionNode
import dev.siluet.parser.ForNode
import dev.siluet.parser.GlobalVariableNode
import dev.siluet.parser.IfNode
import dev.siluet.parser.LiteralNode
import dev.siluet.parser.PaginateNode
import dev.siluet.parser.PrintNode
import dev.siluet.parser.PropertyAccessNode
import dev.siluet.parser.SectionsNode
import dev.siluet.parser.SiluetNode
import dev.siluet.parser.TextNode
import dev.siluet.parser.UnaryOpNode
import dev.siluet.parser.VariableNode

internal class ViewValidator(
    private val filters: Map<String, DeclaredFilter>,
    private val directives: Map<String, DeclaredDirective>,
    private val allowedUrlSchemes: Set<String>
) {
    fun validate(nodes: List<SiluetNode>) {
        nodes.forEach(::validate)
    }

    private fun validate(node: SiluetNode) {
        when(node) {
            is PrintNode -> {
                validateExpression(node.expression)
                node.filters.forEach(::validateFilter)
                validatePrint(node)
            }
            is IfNode -> {
                validateExpression(node.condition)
                validate(node.thenBody)
                node.elseBody?.let(::validate)
            }
            is ForNode -> {
                validateExpression(node.collectionExpression)
                validate(node.body)
            }
            is PaginateNode -> {
                validateExpression(node.collectionExpression)
                validateExpression(node.pageSizeExpression)
                node.pageNumberExpression?.let(::validateExpression)
                node.pageParamNameExpression?.let(::validateExpression)
                validate(node.body)
            }
            is ComponentNode -> {
                validateExpression(node.componentName)
                node.properties.values.forEach(::validateExpression)
            }
            is SectionsNode -> node.sectionsGroupName?.let(::validateExpression)
            is DirectiveNode -> {
                validateDirective(node)
                node.arguments.forEach(::validateExpression)
                node.namedArguments.values.forEach(::validateExpression)
                node.body?.let(::validate)
            }
            is TextNode -> Unit
        }
    }

    private fun validateExpression(expression: ExpressionNode) {
        when(expression) {
            is FilteredExpressionNode -> {
                validateExpression(expression.expression)
                expression.filters.forEach(::validateFilter)
                validateTranslationChain(filterChain(expression.expression, expression.filters), expression.sourceLocation)
            }
            is BinaryOpNode -> {
                validateExpression(expression.left)
                validateExpression(expression.right)
            }
            is UnaryOpNode -> validateExpression(expression.operand)
            is PropertyAccessNode -> validateExpression(expression.receiver)
            is LiteralNode, is VariableNode, is GlobalVariableNode -> Unit
        }
    }

    private fun filterChain(head: ExpressionNode, filters: List<FilterCallNode>): List<FilterCallNode> {
        val headFilters = if(head is FilteredExpressionNode) {
            filterChain(head.expression, head.filters)
        } else {
            emptyList()
        }
        return headFilters + filters
    }

    private fun validateTranslationChain(chain: List<FilterCallNode>, location: SourceLocation) {
        val translationFilterIndex = chain.indexOfFirst {
            it.name == BuiltInFilter.TRANSLATE.filterName && (it.arguments.isNotEmpty() || it.namedArguments.isNotEmpty())
        }

        if (translationFilterIndex > -1) {
            val filtersAfterTranslation = chain.subList(translationFilterIndex + 1, chain.size)
            if(filtersAfterTranslation.any { it.name == BuiltInFilter.RAW_HTML.filterName }) {
                throw ViewValidationException(
                    "rawHTML can't follow 't' with parameters: their values would not be escaped. Pass markup as a SafeHTML parameter or use a translation tag.",
                    location,
                )
            }
        }
    }

    private fun validateFilter(call: FilterCallNode) {
        val filter = filters[call.name]
            ?: throw ViewValidationException("Filter '${call.name}' is not registered", call.sourceLocation)

        filter.validateCall(call.arguments.size, call.namedArguments.keys)?.let {
            throw ViewValidationException(it, call.sourceLocation)
        }

        call.arguments.forEach(::validateExpression)
        call.namedArguments.values.forEach(::validateExpression)
    }

    private fun validateDirective(node: DirectiveNode) {
        val directive = directives[node.name]
            ?: throw ViewValidationException("Directive '${node.name}' is not registered", node.sourceLocation)

        directive.validateCall(node.arguments.size, node.namedArguments.keys, node.body != null)?.let {
            throw ViewValidationException(it, node.sourceLocation)
        }
    }

    private fun validatePrint(node: PrintNode) {
        val context = node.htmlContext
        val usesJson = node.filters.any {
            it.name == BuiltInFilter.JSON.filterName
        }

        if(usesJson && context.embedded == EmbeddedPosition.JS_STRING) {
            throw ViewValidationException(
                "The 'json' filter can't be used inside a JavaScript string: values are already escaped there, " +
                        "e.g. \"Hello {{ name }}\".",
                node.sourceLocation,
            )
        }

        if(usesJson && context.isCss) {
            throw ViewValidationException("The 'json' filter can't be used in CSS.", node.sourceLocation)
        }

        if(context is HtmlContext.Tag && !node.endsWithFilter(BuiltInFilter.RAW_HTML)) {
            val safeHtml = node.filters.firstOrNull {
                it.name == BuiltInFilter.JSON.filterName || it.name == BuiltInFilter.TRANSLATE.filterName
            }
            if (safeHtml != null) {
                throw ViewValidationException(
                    "The '${safeHtml.name}' filter returns SafeHTML, which would be printed as raw attributes in a tag " +
                            "and bypass attribute checks. Print attribute names as text or a map, or use rawHTML for markup you trust.",
                    node.sourceLocation,
                )
            }
        }

        if(context is HtmlContext.AttributeValue) {
            val scheme = context.urlScheme
            if(scheme != null && scheme !in allowedUrlSchemes) {
                throw ViewValidationException(
                    "URL scheme '$scheme' is not allowed in '${context.attributeName}'. " +
                            "Allowed: ${allowedUrlSchemes.sorted().joinToString(", ")}.",
                    node.sourceLocation,
                )
            }
        }

        if(context is HtmlContext.AttributeValue
            && context.attributeName.asciiLowercase() == "srcdoc"
            && !node.endsWithFilter(BuiltInFilter.RAW_HTML)
        ) {
            throw ViewValidationException("Values can't be printed in 'srcdoc'. Use rawHTML for HTML you trust.", node.sourceLocation)
        }

        if(context is HtmlContext.AttributeValue
            && context.tagName.asciiLowercase() in ANIMATION_TAGS
            && context.attributeName.asciiLowercase() in ANIMATION_VALUE_ATTRIBUTES
            && !node.endsWithFilter(BuiltInFilter.RAW_HTML)
        ) {
            throw ViewValidationException(
                "Values can't be printed in '${context.attributeName}' of <${context.tagName}>. Use rawHTML for values you trust.",
                node.sourceLocation,
            )
        }

        validateTranslationChain(filterChain(node.expression, node.filters), node.sourceLocation)
    }

    private companion object {
        val ANIMATION_TAGS = setOf("animate", "set")
        val ANIMATION_VALUE_ATTRIBUTES = setOf("to", "from", "by", "values")
    }
}