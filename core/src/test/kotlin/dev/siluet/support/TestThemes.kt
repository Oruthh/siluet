package dev.siluet.support

import dev.siluet.cache.CacheBudget
import dev.siluet.cache.ThemeCache
import dev.siluet.directive.DeclaredDirective
import dev.siluet.filter.DeclaredFilter
import dev.siluet.loader.ResourceSiluetAssetLoader
import dev.siluet.loader.SiluetAssetLoader
import dev.siluet.loader.SiluetSectionsGroupLoader
import dev.siluet.loader.SiluetTemplateLoader
import dev.siluet.loader.SiluetViewsLoader
import dev.siluet.locale.LocaleRegistry
import dev.siluet.render.SiluetRenderer
import dev.siluet.render.attribute.RenderAttributes
import dev.siluet.theme.SiluetTheme
import dev.siluet.view.ViewValidator
import kotlinx.serialization.json.Json
import java.util.Locale
import kotlin.time.Duration
import kotlin.time.TimeSource

/**
 * Builds a [SiluetTheme] around [renderer] for tests that drive the renderer directly, without the `Siluet { }` engine.
 * All loaders share one [ThemeCache], as in a real theme; idle eviction is disabled. Views are validated against
 * [filters] when they are loaded, so pass the same filters as to [renderer].
 */
internal fun testTheme(
    renderer: SiluetRenderer,
    assetLoader: SiluetAssetLoader = ResourceSiluetAssetLoader(),
    maxEntries: Int = 1000,
    filters: Map<String, DeclaredFilter> = emptyMap(),
    directives: Map<String, DeclaredDirective> = emptyMap(),
): SiluetTheme {
    val timeSource = TimeSource.Monotonic
    val budget = CacheBudget(
        maxTotalEntries = maxEntries,
        evictIdleAfter = Duration.INFINITE,
        timeSource = timeSource,
    )
    val cache = ThemeCache(maxSize = maxEntries, sizeListener = budget, createdAt = timeSource.markNow())
    val json = Json { ignoreUnknownKeys = true }

    return SiluetTheme(
        viewsLoader = SiluetViewsLoader(assetLoader = assetLoader, cache = cache, validator = ViewValidator(filters, directives, emptySet())),
        sectionsGroupsLoader = SiluetSectionsGroupLoader(assetLoader = assetLoader, json = json, cache = cache),
        templateLoader = SiluetTemplateLoader(assetLoader = assetLoader, json = json, cache = cache),
        translations = LocaleRegistry(defaultLocale = Locale.ENGLISH, assetLoader = assetLoader, strictMode = false, cache = cache, tags = emptyMap()),
        renderer = renderer,
        cache = cache,
        cacheBudget = budget,
        renderAttributes = RenderAttributes.EMPTY,
        pagesByName = emptyMap(),
        pagesByModel = emptyMap(),
        globalObjects = emptyMap()
    )
}
