package dev.siluet.locale

import dev.siluet.html.SafeHTML
import dev.siluet.render.RenderContext

class TranslationTagBuilder {
    var description: String? = null
    private var block: ((content: SafeHTML, value: Any?, renderContext: RenderContext) -> CharSequence)? = null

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
