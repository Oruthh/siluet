package dev.siluet.markdown.provider

import dev.siluet.markdown.safeDestination
import dev.siluet.markdown.variables.MarkdownVariables
import dev.siluet.render.RenderContext
import org.intellij.markdown.ast.ASTNode
import org.intellij.markdown.html.HtmlGenerator
import org.intellij.markdown.html.LinkGeneratingProvider

internal class SafeLinkProvider(
    private val delegate: LinkGeneratingProvider,
    private val renderContext: RenderContext,
    private val variables: MarkdownVariables
) : LinkGeneratingProvider(null) {
    override fun getRenderInfo(
        text: String,
        node: ASTNode
    ): RenderInfo? {
        val info = delegate.getRenderInfo(text, node) ?: return null
        return info.copy(destination = safeDestination(info.destination, variables, renderContext), title = null)
    }

    override fun renderLink(
        visitor: HtmlGenerator.HtmlGeneratingVisitor,
        text: String,
        node: ASTNode,
        info: RenderInfo,
    ) {
        delegate.renderLink(visitor, text, node, info)
    }
}