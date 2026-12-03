package dev.siluet.render.attribute

/**
 * Typed key of a render attribute: a value that filters, directives and plugins read from
 * [dev.siluet.render.RenderContext.attributes] instead of from the template model.
 *
 * Keys are compared by instance, not by [name]. Two keys with the same name are different keys, so two plugins
 * that happen to choose the same name never see each other's values. Create each key once, typically in an
 * object of the plugin or application, and use that instance everywhere:
 * ```kotlin
 * object ImageAttributes {
 *     val CdnBaseUrl = RenderAttributeKey<String>("cdnBaseUrl")
 * }
 * ```
 *
 * @param T The type of the value stored under this key.
 * @property name Readable name of the key, used only by [toString] and in error messages.
 * @see RenderAttributes
 */
class RenderAttributeKey<T : Any>(
    val name: String,
) {
    override fun toString(): String {
        return name
    }
}
