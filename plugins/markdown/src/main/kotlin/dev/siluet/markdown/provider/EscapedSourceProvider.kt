package dev.siluet.markdown.provider

import dev.siluet.html.HTMLEscape
import org.intellij.markdown.ast.ASTNode
import org.intellij.markdown.ast.getTextInNode
import org.intellij.markdown.html.GeneratingProvider
import org.intellij.markdown.html.HtmlGenerator

internal object EscapedSourceProvider : GeneratingProvider {
    override fun processNode(
        visitor: HtmlGenerator.HtmlGeneratingVisitor,
        text: String,
        node: ASTNode
    ) {
        visitor.consumeHtml(HTMLEscape.escape(node.getTextInNode(text)))
    }
}