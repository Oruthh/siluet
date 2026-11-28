package dev.siluet.theme

import dev.siluet.loader.SiluetAssetLoader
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
}
