package dev.siluet.markdown

import dev.siluet.SiluetConfig
import dev.siluet.markdown.filter.MarkdownFilter
import dev.siluet.plugin.SiluetPlugin

/**
 * Official Siluet plugin that renders Markdown with the `markdown` filter.
 *
 * ```kotlin
 * val siluet = Siluet {
 *     install(MarkdownPlugin)
 * }
 * ```
 *
 * ```html
 * {{ page.terms | markdown }}
 * {{ page.terms | markdown(deposit = (rental.deposit | money)) }} <!-- fills {deposit} in the text -->
 * ```
 *
 * The filter takes a text in CommonMark, with tables, and returns [dev.siluet.html.SafeHTML]; `null` prints nothing.
 * The text is not trusted: HTML in it is printed as text, and links and images follow
 * [dev.siluet.SiluetConfig.allowedUrlSchemes].
 *
 * Named arguments fill the `{name}` variables of the text after it is parsed, so a value never becomes Markdown or
 * HTML, unless it is `SafeHTML`. Variables in code are not filled in, and `\{name}` prints the braces. A variable that is
 * not passed stays visible, or fails the render in strict mode.
 *
 * Images, the level of headings and the limits of the text and the result are set in [MarkdownConfig].
 */
object MarkdownPlugin : SiluetPlugin<MarkdownConfig> {
    override fun install(
        builder: SiluetConfig,
        configure: MarkdownConfig.() -> Unit
    ) {
        val config = MarkdownConfig().apply(configure)

        require(config.headingOffset in 0..5) {
            "headingOffset must be between 0 and 5, but was ${config.headingOffset}"
        }
        require(config.maxInputLength > 0) {
            "maxInputLength must be greater than 0, but was ${config.maxInputLength}"
        }
        require(config.maxOutputLength > 0) {
            "maxOutputLength must be greater than 0, but was ${config.maxOutputLength}"
        }
        require(config.maxNesting in 1..128) {
            "maxNesting must be between 1 and 128, but was ${config.maxNesting}"
        }

        builder.filter("markdown", MarkdownFilter(
            images = config.images,
            headingOffset = config.headingOffset,
            maxInputLength = config.maxInputLength,
            maxOutputLength = config.maxOutputLength,
            maxNesting = config.maxNesting
        ))
    }
}