package dev.siluet.locale

import dev.siluet.html.SafeHTML
import dev.siluet.render.RenderContext

/**
 * Declaration of a translation tag in the short form, the receiver of the block of
 * [dev.siluet.SiluetConfig.translationTag]:
 *
 * ```kotlin
 * translationTag("strong") {
 *     description = "Bold text."
 *     apply { content, _, _ -> "<strong>$content</strong>".asSafeHTML() }
 * }
 * ```
 *
 * Declares the same as a [SiluetTranslationTag] class.
 */
class TranslationTagBuilder {
    /** Optional description of the tag, for docs and editor tooling. */
    var description: String? = null
    private var block: ((content: SafeHTML, value: Any?, renderContext: RenderContext) -> CharSequence)? = null

    /**
     * Sets what the tag does; required, the last call wins.
     *
     * The block receives the text inside the tag, the value of the parameter named in the tag and the render context. See
     * [SiluetTranslationTag.apply].
     */
    fun apply(block: (content: SafeHTML, value: Any?, renderContext: RenderContext) -> CharSequence) {
        this.block = block
    }

    internal fun build(name: String): SiluetTranslationTag {
        val block = block ?: throw IllegalArgumentException("Translation tag '$name' has no apply block")
        val description = description

        val directive = object : SiluetTranslationTag() {
            override val description: String? = description

            override fun apply(
                content: SafeHTML,
                value: Any?,
                renderContext: RenderContext
            ): CharSequence {
                return block(content, value, renderContext)
            }
        }

        return directive
    }
}
