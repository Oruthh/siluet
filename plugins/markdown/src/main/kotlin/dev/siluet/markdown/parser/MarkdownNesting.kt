package dev.siluet.markdown.parser

import org.intellij.markdown.MarkdownElementTypes
import org.intellij.markdown.ast.ASTNode

internal class MarkdownNesting(private val maxNesting: Int) {
    fun check(depth: Int) {
        require(depth <= maxNesting) {
            "text is nested deeper than $maxNesting levels (maxNesting)"
        }
    }

    fun check(root: ASTNode) {
        val remaining = ArrayDeque<Pair<ASTNode, Int>>()
        remaining.addLast(root to 0)

        while(remaining.isNotEmpty()) {
            val (node, parentDepth) = remaining.removeLast()
            val depth = if(node.type in NESTED_TYPES) {
                parentDepth + 1
            } else {
                parentDepth
            }
            check(depth)

            for(child in node.children) {
                remaining.addLast(child to depth)
            }
        }
    }

    private companion object {
        val NESTED_TYPES = setOf(
            MarkdownElementTypes.BLOCK_QUOTE,
            MarkdownElementTypes.UNORDERED_LIST,
            MarkdownElementTypes.ORDERED_LIST,
            MarkdownElementTypes.EMPH,
            MarkdownElementTypes.STRONG,
        )
    }
}