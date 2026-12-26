package dev.siluet.markdown.renderer

import dev.siluet.markdown.variables.MarkdownVariables
import org.intellij.markdown.ast.ASTNode
import org.intellij.markdown.html.HtmlGenerator

internal class MarkdownTagRenderer(
    private val variables: MarkdownVariables,
    private val output: MarkdownOutput,
) : HtmlGenerator.DefaultTagRenderer(
    customizer = { _, _, attributes ->
        attributes
            .filterNotNull()
            .filter { it.toString().substringBefore('=') in ALLOWED_ATTRIBUTES }
            .map(variables::insertIntoAttribute)
    },
    includeSrcPositions = false,
) {
    override fun openTag(
        node: ASTNode,
        tagName: CharSequence,
        vararg attributes: CharSequence?,
        autoClose: Boolean,
    ): CharSequence {
        return super.openTag(node, tagName, *attributes, autoClose = autoClose).also(output::add)
    }

    override fun closeTag(tagName: CharSequence): CharSequence {
        return super.closeTag(tagName).also(output::add)
    }

    override fun printHtml(html: CharSequence): CharSequence {
        output.add(html)
        return variables.insertIntoHtml(html)
    }

    companion object {
        private val ALLOWED_ATTRIBUTES = setOf("href", "src", "alt", "align", "start")
    }
}