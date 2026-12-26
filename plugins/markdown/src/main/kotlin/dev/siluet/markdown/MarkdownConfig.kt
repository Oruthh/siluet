package dev.siluet.markdown

/**
 * Configuration of [MarkdownPlugin], set in its `install` block:
 * ```kotlin
 * install(MarkdownPlugin) {
 *     images = true
 *     headingOffset = 1
 * }
 * ```
 */
class MarkdownConfig {
    /**
     * Whether images are rendered. When `false`, the default, their Markdown source is printed as text.
     *
     * The browser loads an image as soon as the page opens, from any server the text names. With variables, the author
     * of the text can send their values there, e.g. `![](https://example.com/?name={name})`, so keep images off for
     * texts that get personal data and are written by someone who must not collect it.
     */
    var images: Boolean = false

    /**
     * How many levels headings are moved down, from 0 to 5, e.g. with 1 a `#` heading gives `<h2>`. Headings never go
     * below `<h6>`. Defaults to 0.
     */
    var headingOffset: Int = 0

    /**
     * The longest text the filter accepts, in characters. A longer text fails the render. Defaults to 100 000.
     */
    var maxInputLength: Int = 100_000

    /**
     * The longest HTML the filter may write, in characters, values of variables included. A short text can give a very
     * long result, e.g. by repeating a variable. A longer result fails the render. Defaults to 1 000 000.
     */
    var maxOutputLength: Int = 1_000_000

    /**
     * How deeply block quotes, lists and emphasis may be nested in each other, from 1 to 128. Deeper text fails the
     * render. Defaults to 32.
     */
    var maxNesting: Int = 32
}