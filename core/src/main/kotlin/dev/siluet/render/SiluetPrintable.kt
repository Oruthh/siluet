package dev.siluet.render

/**
 * A value that templates may print, with the text it prints as.
 *
 * Templates print only text, numbers, booleans, characters, enums (by name), `java.time` and `kotlin.time` values,
 * [java.util.Locale], [java.util.UUID] and [java.util.Currency]. Any other object fails the render instead of being
 * printed with `toString()`, which for a data class would list every field, hidden ones included. Implement this
 * interface to let `{{ value }}` print your own type, e.g. an order number or a short label.
 *
 * The text is HTML-escaped when it is printed. Return [dev.siluet.html.SafeHTML] only for markup you fully trust.
 * `toString()` is never used, so it stays free for logs and debugging. Filters still receive the object itself.
 *
 * ### Example:
 * ```kotlin
 * @SiluetModel
 * data class OrderNumber(val year: Int, val sequence: Int) : SiluetPrintable {
 *     override fun toTemplateText(): CharSequence = "$year/$sequence"
 * }
 * ```
 *
 * @see RenderContext.printableText
 */
interface SiluetPrintable {
    /** The text printed for this value in templates. */
    fun toTemplateText(): CharSequence
}
