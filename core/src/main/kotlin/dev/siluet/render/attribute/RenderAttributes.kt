package dev.siluet.render.attribute

/**
 * Read-only render attributes, available to filters and directives as [dev.siluet.render.RenderContext.attributes].
 *
 * Render attributes pass settings that differ per theme or per request, such as a CDN base URL or a tenant's default
 * currency, to Kotlin code without putting them into the template model. They are set in two places:
 * - `attributes { }` in [dev.siluet.theme.SiluetThemeConfig], for every render of the theme,
 * - `attributes { }` in [dev.siluet.render.RenderContext.Builder], for one render.
 *
 * A value set for a render replaces the theme's value of the same key in that render only; lookup goes
 * render → theme → `null`.
 *
 * Attributes are not template variables: template expressions cannot read them, only filters, directives and
 * plugins can, and they decide what reaches the output. Attributes are visible in layouts, sections and components,
 * including components that do not see the model. An instance never changes, so it can be read from concurrent
 * renders without synchronization.
 *
 * ### Example:
 * ```kotlin
 * val siluet = Siluet {
 *     filter<String>("image") {
 *         apply { value, ctx ->
 *             val baseUrl = ctx.attributes[ImageAttributes.CdnBaseUrl] ?: "/images"
 *             "$baseUrl/$value"
 *         }
 *     }
 * }
 *
 * val theme = siluet.theme {
 *     assetLoader = DatabaseAssetLoader(repository, themeId)
 *     attributes { this[ImageAttributes.CdnBaseUrl] = "https://cdn.example.com/shop-42" }
 * }
 * ```
 *
 * @see RenderAttributeKey
 */
class RenderAttributes internal constructor(
    attributes: Map<RenderAttributeKey<*>, Any>,
    private val parent: RenderAttributes? = null,
) {
    private val attributes: Map<RenderAttributeKey<*>, Any> = attributes.toMap()

    /**
     * Returns the value of [key] for this render: the value set for the render, otherwise the theme's value,
     * otherwise `null`.
     *
     * The result has the type of the key, no cast is needed: `ctx.attributes[ImageAttributes.CdnBaseUrl]` is a `String?`.
     */
    @Suppress("UNCHECKED_CAST")
    operator fun <T : Any> get(key: RenderAttributeKey<T>): T?{
        return attributes[key] as T? ?: parent?.get(key)
    }

    /**
     * Returns `true` if [key] has a value for this render, set either for the render or for the theme.
     *
     * Can be written as `key in ctx.attributes`.
     */
    operator fun contains(key: RenderAttributeKey<*>): Boolean{
        return attributes.containsKey(key) || parent?.contains(key) == true
    }

    /**
     * Receiver of the `attributes { }` blocks in [dev.siluet.theme.SiluetThemeConfig] and
     * [dev.siluet.render.RenderContext.Builder].
     *
     * Several `attributes { }` blocks add up, and setting a key again replaces its earlier value. Values are never
     * `null`; to leave a key without a value, don't set it.
     *
     * ```kotlin
     * attributes {
     *     this[ImageAttributes.CdnBaseUrl] = "https://cdn.example.com/shop-42"
     * }
     * ```
     */
    class Builder internal constructor() {
        private val attributes = mutableMapOf<RenderAttributeKey<*>, Any>()

        /**
         * Sets the [value] of [key]. The value must have the type of the key.
         */
        operator fun <T : Any> set(key: RenderAttributeKey<T>, value: T) {
            attributes[key] = value
        }

        internal fun build(
            parent: RenderAttributes? = null,
        ): RenderAttributes {
            return RenderAttributes(attributes, parent)
        }
    }

    internal companion object {
        val EMPTY = RenderAttributes(emptyMap())
    }
}
