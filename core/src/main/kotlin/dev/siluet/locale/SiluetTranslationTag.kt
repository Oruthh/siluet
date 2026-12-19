package dev.siluet.locale

import dev.siluet.html.SafeHTML
import dev.siluet.render.RenderContext

abstract class SiluetTranslationTag {
    open val description: String? = null
    abstract fun apply(content: SafeHTML, value: Any?, renderContext: RenderContext): CharSequence
}
