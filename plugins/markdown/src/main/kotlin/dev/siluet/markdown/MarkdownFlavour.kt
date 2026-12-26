package dev.siluet.markdown

import dev.siluet.markdown.parser.CodeSpanParser
import dev.siluet.markdown.parser.MarkdownMarkerProcessor
import dev.siluet.markdown.parser.MarkdownNesting
import dev.siluet.markdown.provider.EscapedSourceProvider
import dev.siluet.markdown.provider.LiteralCodeProvider
import dev.siluet.markdown.provider.SafeAutolinkProvider
import dev.siluet.markdown.provider.SafeLinkProvider
import dev.siluet.markdown.variables.MarkdownVariables
import dev.siluet.render.RenderContext
import org.intellij.markdown.IElementType
import org.intellij.markdown.MarkdownElementTypes
import org.intellij.markdown.MarkdownTokenTypes
import org.intellij.markdown.flavours.commonmark.CommonMarkFlavourDescriptor
import org.intellij.markdown.flavours.gfm.GFMElementTypes
import org.intellij.markdown.flavours.gfm.GFMFlavourDescriptor
import org.intellij.markdown.flavours.gfm.GFMTokenTypes
import org.intellij.markdown.html.GeneratingProvider
import org.intellij.markdown.html.ImageGeneratingProvider
import org.intellij.markdown.html.InlineLinkGeneratingProvider
import org.intellij.markdown.html.ReferenceLinksGeneratingProvider
import org.intellij.markdown.html.SimpleTagProvider
import org.intellij.markdown.html.TransparentInlineHolderProvider
import org.intellij.markdown.html.TrimmingInlineHolderProvider
import org.intellij.markdown.parser.LinkMap
import org.intellij.markdown.parser.MarkerProcessorFactory
import org.intellij.markdown.parser.sequentialparsers.EmphasisLikeParser
import org.intellij.markdown.parser.sequentialparsers.SequentialParser
import org.intellij.markdown.parser.sequentialparsers.SequentialParserManager
import org.intellij.markdown.parser.sequentialparsers.impl.AutolinkParser
import org.intellij.markdown.parser.sequentialparsers.impl.EmphStrongDelimiterParser
import org.intellij.markdown.parser.sequentialparsers.impl.ImageParser
import org.intellij.markdown.parser.sequentialparsers.impl.InlineLinkParser
import org.intellij.markdown.parser.sequentialparsers.impl.ReferenceLinkParser
import java.net.URI

internal class MarkdownFlavour(
    private val images: Boolean,
    private val renderContext: RenderContext,
    private val variables: MarkdownVariables,
    nesting: MarkdownNesting,
    private val headingOffset: Int,
) : CommonMarkFlavourDescriptor() {
    override val markerProcessorFactory: MarkerProcessorFactory = MarkdownMarkerProcessor.Factory(nesting)

    override val sequentialParserManager = object : SequentialParserManager() {
        override fun getParserSequence(): List<SequentialParser> {
            return listOf(
                AutolinkParser(listOf(MarkdownTokenTypes.AUTOLINK, MarkdownTokenTypes.EMAIL_AUTOLINK)),
                CodeSpanParser(),
                ImageParser(),
                InlineLinkParser(),
                ReferenceLinkParser(),
                EmphasisLikeParser(EmphStrongDelimiterParser()),
            )
        }
    }

    override fun createHtmlGeneratingProviders(
        linkMap: LinkMap,
        baseURI: URI?,
    ): Map<IElementType, GeneratingProvider> {
        val inlineLink = SafeLinkProvider(InlineLinkGeneratingProvider(null), renderContext, variables)
        val referenceLink = SafeLinkProvider(ReferenceLinksGeneratingProvider(linkMap, null), renderContext, variables)
        val image = if(images) {
            SafeLinkProvider(ImageGeneratingProvider(linkMap, null), renderContext, variables)
        } else {
            EscapedSourceProvider
        }

        val defaults = super.createHtmlGeneratingProviders(linkMap, baseURI)
        val tables = GFMFlavourDescriptor().createHtmlGeneratingProviders(linkMap, baseURI)

        return defaults + mapOf(
            MarkdownElementTypes.MARKDOWN_FILE to TransparentInlineHolderProvider(),
            MarkdownElementTypes.HTML_BLOCK to EscapedSourceProvider,
            MarkdownTokenTypes.HTML_TAG to EscapedSourceProvider,
            MarkdownElementTypes.INLINE_LINK to inlineLink,
            MarkdownElementTypes.FULL_REFERENCE_LINK to referenceLink,
            MarkdownElementTypes.SHORT_REFERENCE_LINK to referenceLink,
            MarkdownElementTypes.AUTOLINK to SafeAutolinkProvider(renderContext, variables),
            MarkdownElementTypes.IMAGE to image,
            MarkdownElementTypes.CODE_SPAN to LiteralCodeProvider(tables.getValue(MarkdownElementTypes.CODE_SPAN), variables),
            MarkdownElementTypes.CODE_BLOCK to LiteralCodeProvider(defaults.getValue(MarkdownElementTypes.CODE_BLOCK), variables),
            MarkdownElementTypes.CODE_FENCE to LiteralCodeProvider(defaults.getValue(MarkdownElementTypes.CODE_FENCE), variables),
            GFMElementTypes.TABLE to tables.getValue(GFMElementTypes.TABLE),
            GFMTokenTypes.CELL to TrimmingInlineHolderProvider(),
            MarkdownTokenTypes.BLOCK_QUOTE to tables.getValue(MarkdownTokenTypes.BLOCK_QUOTE),
            MarkdownElementTypes.ATX_1 to heading(1),
            MarkdownElementTypes.ATX_2 to heading(2),
            MarkdownElementTypes.ATX_3 to heading(3),
            MarkdownElementTypes.ATX_4 to heading(4),
            MarkdownElementTypes.ATX_5 to heading(5),
            MarkdownElementTypes.ATX_6 to heading(6),
            MarkdownElementTypes.SETEXT_1 to heading(1),
            MarkdownElementTypes.SETEXT_2 to heading(2),
        )
    }

    private fun heading(level: Int): GeneratingProvider {
        return SimpleTagProvider("h${minOf(level + headingOffset, 6)}")
    }
}