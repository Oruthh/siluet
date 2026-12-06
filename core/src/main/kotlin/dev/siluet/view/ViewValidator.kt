package dev.siluet.view

import dev.siluet.exception.internal.ViewValidationException
import dev.siluet.filter.DeclaredFilter
import dev.siluet.filter.Filter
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
    private val filters: Map<String, Filter>
) {
    fun validate(nodes: List<SiluetNode>) {
        nodes.forEach(::validate)
    }

    private fun validate(node: SiluetNode) {
        when(node) {
            is PrintNode -> node.filters.forEach(::validateFilter)
            is IfNode -> {
                validate(node.thenBody)
                node.elseBody?.let(::validate)
            }
            is ForNode -> validate(node.body)
            is PaginateNode -> validate(node.body)
            is DirectiveNode -> node.body?.let(::validate)
            is TextNode, is ComponentNode, is SectionsNode -> Unit
        }
    }

    private fun validateFilter(call: FilterCallNode) {
        val filter = filters[call.name]
            ?: throw ViewValidationException("Filter '${call.name}' is not registered", call.sourceLocation)

        if (filter is DeclaredFilter) {
            filter.validateCall(call.arguments.size, call.namedArguments.keys)?.let {
                throw ViewValidationException(it, call.sourceLocation)
            }
        }
    }
}