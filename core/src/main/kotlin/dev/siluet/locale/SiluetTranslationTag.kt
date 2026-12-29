package dev.siluet.locale

import dev.siluet.html.SafeHTML
import dev.siluet.render.RenderContext

/**
 * A translation tag declared as a class: turns a part of a translation, marked with `{#name}…{/name}` or
 * `{#name param}…{/name}`, into markup such as a link.
 *
 * Use this form for larger tags and in plugins; [dev.siluet.SiluetConfig.translationTag] with a block declares the same
 * in a few lines:
 *
 * ```kotlin
 * class StrongTag : SiluetTranslationTag() {
 *     override val description = "Bold text."
 *
 *     override fun apply(content: SafeHTML, value: Any?, renderContext: RenderContext): CharSequence =
 *         "<strong>$content</strong>".asSafeHTML()
 * }
 *
 * val siluet = Siluet {
 *     translationTag("strong", StrongTag())
 * }
 * ```
 *
 * A tag instance is shared by all renders of the engine, so it must be thread-safe.
 */
abstract class SiluetTranslationTag {
    /** Optional description of the tag, for docs and editor tooling. */
    open val description: String? = null

    /**
     * Returns what the marked part of the translation becomes.
     *
     * @param content The text inside the tag, already escaped, with its parameters filled in and inner tags applied.
     * Insert it as it is.
     * @param value The value of the `t` parameter named in the tag, not escaped: pass text through
     * [dev.siluet.html.HTMLEscape.escape] and addresses through [RenderContext.safeUrl] first. `null` for a tag without a
     * parameter, or when the parameter is missing outside strict mode.
     * @param renderContext The render context: locale, time zone, render attributes and value adapters.
     * @return [SafeHTML] for markup, inserted as it is; any other text is escaped. An exception fails the render as
     * `Filter 't' failed: Translation tag '<name>' failed: <message>`.
     */
    abstract fun apply(content: SafeHTML, value: Any?, renderContext: RenderContext): CharSequence
}
