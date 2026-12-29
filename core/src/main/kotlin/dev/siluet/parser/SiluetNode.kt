package dev.siluet.parser

import dev.siluet.SourceLocation
import dev.siluet.filter.BuiltInFilter
import dev.siluet.lexer.HtmlContext

/**
 * @suppress
 */
sealed interface SiluetNode{
    val sourceLocation: SourceLocation
}

internal data class TextNode(
    val text: String,
    override val sourceLocation: SourceLocation,
) : SiluetNode

internal data class PrintNode(
    val expression: ExpressionNode,
    val filters: List<FilterCallNode> = emptyList(),
    val htmlContext: HtmlContext,
    val afterWhitespace: Boolean,
    override val sourceLocation: SourceLocation,
) : SiluetNode {
    fun endsWithFilter(vararg filters: BuiltInFilter): Boolean {
        return filters.any {
            it.filterName == this.filters.lastOrNull()?.name
        }
    }
}

internal data class IfNode(
    val condition: ExpressionNode,
    val thenBody: List<SiluetNode>,
    val elseBody: List<SiluetNode>? = null,
    override val sourceLocation: SourceLocation,
) : SiluetNode

internal data class ForNode(
    val variableName: String,
    val collectionExpression: ExpressionNode,
    val body: List<SiluetNode>,
    override val sourceLocation: SourceLocation,
) : SiluetNode

internal data class ComponentNode(
    val componentName: ExpressionNode,
    val properties: Map<String, ExpressionNode>,
    override val sourceLocation: SourceLocation,
) : SiluetNode

internal data class SectionsNode(
    val sectionsGroupName: ExpressionNode?,
    override val sourceLocation: SourceLocation,
) : SiluetNode

internal data class PaginateNode(
    val collectionExpression: ExpressionNode,
    val variableName: String,
    val pageSizeExpression: ExpressionNode,
    val pageNumberExpression: ExpressionNode?,
    val pageParamNameExpression: ExpressionNode?,
    val body: List<SiluetNode>,
    override val sourceLocation: SourceLocation,
) : SiluetNode

internal data class DirectiveNode(
    val name: String,
    val arguments: List<ExpressionNode>,
    val namedArguments: Map<String, ExpressionNode>,
    val body: List<SiluetNode>? = null,
    override val sourceLocation: SourceLocation,
) : SiluetNode

internal sealed interface ExpressionNode{
    val sourceLocation: SourceLocation
}

internal data class LiteralNode(
    val value: Any?,
    override val sourceLocation: SourceLocation,
) : ExpressionNode

internal data class GlobalVariableNode(
    val name: String,
    override val sourceLocation: SourceLocation,
) : ExpressionNode

internal data class VariableNode(
    val name: String,
    override val sourceLocation: SourceLocation,
) : ExpressionNode

internal data class PropertyAccessNode(
    val receiver: ExpressionNode,
    val propertyName: String,
    override val sourceLocation: SourceLocation,
) : ExpressionNode

internal data class BinaryOpNode(
    val left: ExpressionNode,
    val operator: BinaryOperator,
    val right: ExpressionNode,
    override val sourceLocation: SourceLocation,
) : ExpressionNode

internal data class UnaryOpNode(
    val operator: UnaryOperator,
    val operand: ExpressionNode,
    override val sourceLocation: SourceLocation,
) : ExpressionNode

internal data class FilteredExpressionNode(
    val expression: ExpressionNode,
    val filters: List<FilterCallNode>,
    override val sourceLocation: SourceLocation,
) : ExpressionNode

internal data class FilterCallNode(
    val name: String,
    val arguments: List<ExpressionNode> = emptyList(),
    val namedArguments: Map<String, ExpressionNode>,
    val sourceLocation: SourceLocation,
)

internal enum class BinaryOperator {
    EQUALS,
    NOT_EQUALS,
    LESS_THEN,
    LESS_OR_EQUAL,
    GREATER_THAN,
    GREATER_OR_EQUAL,
    AND,
    OR
}

internal enum class UnaryOperator {
    NOT
}


internal val ExpressionNode.accessPath: String?
    get() = when(this){
        is GlobalVariableNode -> "$$name"
        is VariableNode -> name
        is PropertyAccessNode -> receiver.accessPath?.let { "$it.${propertyName}" }
        else -> null
    }
