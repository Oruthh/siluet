package dev.siluet.markdown.parser

import org.intellij.markdown.flavours.commonmark.CommonMarkMarkerProcessor
import org.intellij.markdown.flavours.gfm.table.GitHubTableMarkerProvider
import org.intellij.markdown.parser.LookaheadText
import org.intellij.markdown.parser.MarkerProcessor
import org.intellij.markdown.parser.MarkerProcessorFactory
import org.intellij.markdown.parser.ProductionHolder
import org.intellij.markdown.parser.constraints.CommonMarkdownConstraints
import org.intellij.markdown.parser.markerblocks.MarkerBlockProvider
import org.intellij.markdown.parser.markerblocks.providers.HtmlBlockProvider

internal class MarkdownMarkerProcessor(
    productionHolder: ProductionHolder,
    private val nesting: MarkdownNesting,
) : CommonMarkMarkerProcessor(productionHolder, CommonMarkdownConstraints.BASE) {
    private val providers = super.getMarkerBlockProviders()
        .filterNot { it is HtmlBlockProvider } + GitHubTableMarkerProvider()

    override fun getMarkerBlockProviders(): List<MarkerBlockProvider<StateInfo>> {
        return providers
    }

    override fun updateStateInfo(pos: LookaheadText.Position) {
        super.updateStateInfo(pos)
        nesting.check(stateInfo.nextConstraints.types.size)
    }

    class Factory(private val nesting: MarkdownNesting) : MarkerProcessorFactory {
        override fun createMarkerProcessor(productionHolder: ProductionHolder): MarkerProcessor<*> {
            return MarkdownMarkerProcessor(productionHolder, nesting)
        }
    }
}