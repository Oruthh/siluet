package dev.siluet.markdown.provider

import dev.siluet.html.HTMLEscape
import dev.siluet.markdown.safeDestination
import dev.siluet.markdown.variables.MarkdownVariables
import dev.siluet.render.RenderContext
import org.intellij.markdown.MarkdownTokenTypes
import org.intellij.markdown.ast.ASTNode
import org.intellij.markdown.ast.findChildOfType
import org.intellij.markdown.ast.getTextInNode
import org.intellij.markdown.html.GeneratingProvider
import org.intellij.markdown.html.HtmlGenerator
import org.intellij.markdown.parser.LinkMap

internal class SafeAutolinkProvider(
    private val renderContext: RenderContext,
    private val variables: MarkdownVariables
) : GeneratingProvider {
    override fun processNode(
        visitor: HtmlGenerator.HtmlGeneratingVisitor,
        text: String,
        node: ASTNode
    ) {
        val source = node.getTextInNode(text)
        val label = source.subSequence(1, source.length - 1)
        val isEmail = node.findChildOfType(MarkdownTokenTypes.EMAIL_AUTOLINK) != null
        val destination = if(isEmail) {
            "mailto:$label"
        } else {
            label
        }
        val href = safeDestination(LinkMap.normalizeDestination(destination, false), variables, renderContext)

        visitor.consumeTagOpen(node, "a", "href=\"$href\"")
        visitor.consumeHtml(HTMLEscape.escape(label))
        visitor.consumeTagClose("a")
    }
}