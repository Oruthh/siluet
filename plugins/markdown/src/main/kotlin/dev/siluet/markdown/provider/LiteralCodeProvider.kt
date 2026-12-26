package dev.siluet.markdown.provider

import dev.siluet.markdown.variables.MarkdownVariables
import org.intellij.markdown.ast.ASTNode
import org.intellij.markdown.html.GeneratingProvider
import org.intellij.markdown.html.HtmlGenerator

internal class LiteralCodeProvider(
    private val delegate: GeneratingProvider,
    private val variables: MarkdownVariables,
) : GeneratingProvider {
    override fun processNode(
        visitor: HtmlGenerator.HtmlGeneratingVisitor,
        text: String,
        node: ASTNode
    ) {
        variables.keepLiteral {
            delegate.processNode(visitor, text, node)
        }
    }
}