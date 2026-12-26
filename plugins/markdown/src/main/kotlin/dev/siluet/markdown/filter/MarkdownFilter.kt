package dev.siluet.markdown.filter

import dev.siluet.declaration.Args
import dev.siluet.declaration.type
import dev.siluet.filter.SiluetFilter
import dev.siluet.html.SafeHTML
import dev.siluet.html.asSafeHTML
import dev.siluet.markdown.MarkdownFlavour
import dev.siluet.markdown.parser.MarkdownNesting
import dev.siluet.markdown.renderer.MarkdownOutput
import dev.siluet.markdown.renderer.MarkdownTagRenderer
import dev.siluet.markdown.variables.MarkdownVariables
import dev.siluet.render.RenderContext
import org.intellij.markdown.html.HtmlGenerator
import org.intellij.markdown.parser.MarkdownParser

internal class MarkdownFilter(
    private val images: Boolean,
    private val headingOffset: Int,
    private val maxInputLength: Int,
    private val maxOutputLength: Int,
    private val maxNesting: Int,
) : SiluetFilter<String>(type<String>()) {

    override val description = "Renders Markdown to HTML. HTML in the text is printed as text."

    private val variables = namedRest<Any?>("variables") {
        description = "Values of the {name} variables in the text, e.g. markdown(deposit = rental.deposit)."
    }

    override fun apply(value: String, args: Args, renderContext: RenderContext): SafeHTML {
        require(value.length <= maxInputLength) {
            "text is longer than $maxInputLength characters (maxInputLength)"
        }

        val output = MarkdownOutput(maxOutputLength)
        val markdownVariables = MarkdownVariables(args[variables], renderContext, output)
        val source = markdownVariables.mark(normalizeLineEndings(value))

        val nesting = MarkdownNesting(maxNesting)

        val flavour = MarkdownFlavour(
            images = images,
            renderContext = renderContext,
            variables = markdownVariables,
            nesting = nesting,
            headingOffset = headingOffset
        )

        val tree = MarkdownParser(
            flavour,
            assertionsEnabled = false,
            cancellationToken = {
                renderContext.checkCancelled()
            }
        ).buildMarkdownTreeFromString(maskUnclosedHtml(source))
        nesting.check(tree)

        val html = HtmlGenerator(source, tree, flavour).generateHtml(MarkdownTagRenderer(markdownVariables, output))

        return html.asSafeHTML()
    }

    private fun normalizeLineEndings(text: String): String {
        return text.replace("\r\n", "\n").replace('\r', '\n')
    }

    private fun maskUnclosedHtml(source: String): String {
        return source.replace("<?", "\uFFFD?").replace("<![CDATA[", "\uFFFD![CDATA[")
    }
}
