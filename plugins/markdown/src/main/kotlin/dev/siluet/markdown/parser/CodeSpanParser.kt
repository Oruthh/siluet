package dev.siluet.markdown.parser

import org.intellij.markdown.MarkdownElementTypes
import org.intellij.markdown.MarkdownTokenTypes
import org.intellij.markdown.parser.sequentialparsers.RangesListBuilder
import org.intellij.markdown.parser.sequentialparsers.SequentialParser
import org.intellij.markdown.parser.sequentialparsers.TokensCache

internal class CodeSpanParser : SequentialParser {
    override fun parse(tokens: TokensCache, rangesToGlue: List<IntRange>): SequentialParser.ParsingResult {
        val result = SequentialParser.ParsingResultBuilder()
        val remaining = RangesListBuilder()
        val unclosedLengths = mutableSetOf<Int>()
        var position: TokensCache.Iterator = tokens.RangesListIterator(rangesToGlue)

        while(position.type != null) {
            val end = if(position.isBacktick()) {
                findEnd(position, unclosedLengths)
            } else {
                null
            }

            if(end == null) {
                remaining.put(position.index)
                position = position.advance()
            } else {
                result.withNode(SequentialParser.Node(position.index..end.index + 1, MarkdownElementTypes.CODE_SPAN))
                position = end.advance()
            }
        }

        return result.withFurtherProcessing(remaining.get())
    }

    private fun findEnd(start: TokensCache.Iterator, unclosedLengths: MutableSet<Int>): TokensCache.Iterator? {
        val length = start.length - if(start.isEscaped()) 2 else 0
        if(length in unclosedLengths) {
            return null
        }

        var position = start.advance()
        while(position.type != null) {
            if(position.isBacktick() && position.length - (if(position.isEscaped()) 1 else 0) == length) {
                return position
            }
            position = position.advance()
        }

        unclosedLengths += length
        return null
    }

    private fun TokensCache.Iterator.isBacktick(): Boolean {
        return type == MarkdownTokenTypes.BACKTICK || isEscaped()
    }

    private fun TokensCache.Iterator.isEscaped(): Boolean {
        return type == MarkdownTokenTypes.ESCAPED_BACKTICKS
    }
}
