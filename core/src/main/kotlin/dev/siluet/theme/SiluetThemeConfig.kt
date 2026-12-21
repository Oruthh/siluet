package dev.siluet.theme

import dev.siluet.exception.internal.GlobalObjectAlreadyRegisteredException
import dev.siluet.global.GlobalObjectsRegistry
import dev.siluet.global.GlobalValue
import dev.siluet.loader.SiluetAssetLoader
import dev.siluet.render.RenderContext
import dev.siluet.render.attribute.RenderAttributes
import java.util.Locale

/**
 * DSL configuration for a [SiluetTheme], applied in [dev.siluet.Siluet.theme].
 *
 * ### Example:
 * ```kotlin
 * val theme = siluet.theme {
 *     assetLoader = TenantDatabaseAssetLoader(tenantId)
 *     defaultLocale = Locale.forLanguageTag("pl")
 *     maxCacheEntries = 200
 * }
 * ```
 */
class SiluetThemeConfig {
    internal val globalObjectsRegistry = GlobalObjectsRegistry()

    /**
     * The loader responsible for resolving templates, layouts, sections, components,
     * and locale files from the filesystem, classpath resources, or a remote store.
     *
     * Required; creating a theme without it throws [IllegalArgumentException].
     */
    var assetLoader: SiluetAssetLoader? = null

    /**
     * Maximum number of cached entries for this theme. Defaults to the engine's
     * [dev.siluet.cache.CacheConfig.maxEntriesPerTheme].
     *
     * Must be greater than `0` and not greater than [dev.siluet.cache.CacheConfig.maxTotalEntries].
     */
    var maxCacheEntries: Int? = null

    /**
     * The theme's default locale: the language its locale files are written in first.
     *
     * Used for renders without `locale = ...` and as the last step of the translation fallback chain:
     * a key that no locale file of the requested locale defines (e.g. neither `pt-BR.json` nor `pt.json`)
     * is taken from the default locale's files. Defaults to the engine's [dev.siluet.SiluetConfig.defaultLocale].
     * One of the two must be set; creating a theme without a default locale throws
     * [IllegalArgumentException], so the output never depends on the JVM default locale.
     */
    var defaultLocale: Locale? = null

    internal val renderAttributesBuilder: RenderAttributes.Builder = RenderAttributes.Builder()

    /**
     * Sets render attributes for every render of this theme, e.g. settings of a tenant that filters, directives and
     * plugins read from [dev.siluet.render.RenderContext.attributes].
     *
     * A single render can replace a value with `attributes { }` in its own render block; see
     * [dev.siluet.render.RenderContext.Builder.attributes]. Several blocks add up, and a later value of the same key
     * replaces an earlier one. The values are read once, when the theme is created.
     *
     * ### Example:
     * ```kotlin
     * val theme = siluet.theme {
     *     assetLoader = DatabaseAssetLoader(repository, themeId)
     *     attributes {
     *         this[ImageAttributes.CdnBaseUrl] = "https://cdn.example.com/shop-42"
     *     }
     * }
     * ```
     *
     * @param block Lambda that sets values with `this[key] = value`.
     */
    fun attributes(block: RenderAttributes.Builder.() -> Unit) {
        renderAttributesBuilder.block()
    }

    /**
     * Registers a global object read in templates of this theme as `$name`, e.g. data of a tenant such as the shop.
     *
     * It replaces a global object of the same name registered on the engine ([dev.siluet.SiluetConfig.global]), and is
     * replaced by one registered for a single render ([dev.siluet.render.RenderContext.Builder.global]). Names, values
     * and errors follow [dev.siluet.SiluetConfig.global]; the value is checked when the theme is created.
     *
     * ### Example:
     * ```kotlin
     * val theme = siluet.theme {
     *     assetLoader = DatabaseAssetLoader(repository, shopId)
     *     global("shop", ShopView(shop))
     * }
     * ```
     *
     * @throws IllegalArgumentException If [name] is invalid or built in, if a global object of this name is already
     * registered in this theme (`Global object 'shop' is already registered in this theme.`), or if templates could not
     * read [value].
     */
    fun global(name: String, value: Any?) {
        registerGlobal(name, GlobalValue.Eager(value))
    }

    /**
     * Registers a global object of this theme computed by [value] at most once per render, and only when a template
     * reads it. See [dev.siluet.SiluetConfig.global] for lazy values.
     */
    fun global(name: String, value: (RenderContext) -> Any?) {
        registerGlobal(name, GlobalValue.Lazy(value))
    }

    private fun registerGlobal(name: String, value: GlobalValue) {
        try {
            globalObjectsRegistry.register(name, value)
        } catch (_: GlobalObjectAlreadyRegisteredException) {
            throw IllegalArgumentException("Global object '$name' is already registered in this theme.")
        }
    }
}
