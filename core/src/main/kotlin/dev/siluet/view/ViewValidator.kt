package dev.siluet.view

import dev.siluet.directive.DeclaredDirective
import dev.siluet.exception.internal.ViewValidationException
import dev.siluet.filter.BuiltInFilter
import dev.siluet.filter.DeclaredFilter
import dev.siluet.lexer.EmbeddedPosition
import dev.siluet.lexer.HtmlContext
import dev.siluet.lexer.asciiLowercase
import dev.siluet.parser.ComponentNode
import dev.siluet.parser.DirectiveNode
import dev.siluet.parser.FilterCallNode
import dev.siluet.parser.ForNode
import dev.siluet.parser.IfNode
import dev.siluet.parser.PaginateNode
import dev.siluet.parser.PrintNode
import dev.siluet.parser.SectionsNode
import dev.siluet.parser.SiluetNode
import dev.siluet.parser.TextNode

internal class ViewValidator(
    private val filters: Map<String, DeclaredFilter>,
    private val directives: Map<String, DeclaredDirective>
) {
    fun validate(nodes: List<SiluetNode>) {
        nodes.forEach(::validate)
    }

    private fun validate(node: SiluetNode) {
        when(node) {
            is PrintNode -> {
                node.filters.forEach(::validateFilter)
                validatePrint(node)
            }
            is IfNode -> {
                validate(node.thenBody)
                node.elseBody?.let(::validate)
            }
            is ForNode -> validate(node.body)
            is PaginateNode -> validate(node.body)
            is DirectiveNode -> {
                validateDirective(node)
                node.body?.let(::validate)
            }
            is TextNode, is ComponentNode, is SectionsNode -> Unit
        }
    }

    private fun validateFilter(call: FilterCallNode) {
        val filter = filters[call.name]
            ?: throw ViewValidationException("Filter '${call.name}' is not registered", call.sourceLocation)

        filter.validateCall(call.arguments.size, call.namedArguments.keys)?.let {
            throw ViewValidationException(it, call.sourceLocation)
        }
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

        val translationFilterIndex = node.filters.indexOfFirst {
            it.name == BuiltInFilter.TRANSLATE.filterName && (it.arguments.isNotEmpty() || it.namedArguments.isNotEmpty())
        }

        if (translationFilterIndex > -1) {
            val filtersAfterTranslation = node.filters.subList(translationFilterIndex + 1, node.filters.size)
            if(filtersAfterTranslation.any { it.name == BuiltInFilter.RAW_HTML.filterName }) {
                throw ViewValidationException(
                    "rawHTML can't follow 't' with parameters: their values would not be escaped. Pass markup as a SafeHTML parameter or use a translation tag.",
                    node.sourceLocation,
                )
            }
        }
    }

    private companion object {
        val ANIMATION_TAGS = setOf("animate", "set")
        val ANIMATION_VALUE_ATTRIBUTES = setOf("to", "from", "by", "values")
    }
}
