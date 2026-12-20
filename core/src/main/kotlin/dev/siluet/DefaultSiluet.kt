package dev.siluet

import dev.siluet.adapter.ValueAdapters
import dev.siluet.cache.CacheBudget
import dev.siluet.cache.ThemeCache
import dev.siluet.directive.DirectiveSignature
import kotlinx.serialization.json.Json
import dev.siluet.loader.SiluetViewsLoader
import dev.siluet.render.SiluetRenderer
import dev.siluet.loader.SiluetAssetLoader
import dev.siluet.loader.SiluetSectionsGroupLoader
import dev.siluet.loader.SiluetTemplateLoader
import dev.siluet.filter.BuiltInFilter
import dev.siluet.filter.FilterSignature
import dev.siluet.locale.LocaleRegistry
import dev.siluet.reflect.CachedReflectionPropertyAccessor
import dev.siluet.theme.SiluetTheme
import dev.siluet.theme.SiluetThemeConfig
import dev.siluet.view.ViewValidator
import kotlin.time.TimeSource

class DefaultSiluet(
    private val config: SiluetConfig,
) : Siluet {
    override val filters: Map<String, FilterSignature>

    override val directives: Map<String, DirectiveSignature>

    private val viewValidator: ViewValidator

    private val json = Json { ignoreUnknownKeys = true }
    private val timeSource: TimeSource.WithComparableMarks = config.timeSource
    private val renderer: SiluetRenderer
    private val cacheBudget: CacheBudget

    init {
        require(config.maxLoopIterations > 0) { "maxLoopIterations must be greater than 0" }
        require(config.maxRenderDepth in 1..128) { "maxRenderDepth must be between 1 and 128" }
        require(config.maxRenderedNodes > 0) { "maxRenderedNodes must be greater than 0" }
        require(config.maxOutputSize > 0) { "maxOutputSize must be greater than 0" }
        require(config.renderTimeout?.isPositive() ?: true) { "renderTimeout must be positive" }

        config.cacheConfig.validate()

        val allFilters = BuiltInFilter.createAll() + config.declaredFilters
        filters = allFilters.mapValues { it.value.signature }

        directives = config.directives

        viewValidator = ViewValidator(
            filters = allFilters,
            directives = config.declaredDirectives
        )

        val propertyAccessor = CachedReflectionPropertyAccessor(
            securityPolicy = config.securityConfig.build(),
        )

        renderer = SiluetRenderer(
            maxLoopIterations = config.maxLoopIterations,
            maxRenderDepth = config.maxRenderDepth,
            maxOutputSize = config.maxOutputSize,
            maxRenderedNodes = config.maxRenderedNodes,
            renderTimeout = config.renderTimeout,
            strictMode = config.strictMode,
            accessor = propertyAccessor,
            filters = allFilters,
            directives = config.declaredDirectives,
            valueAdapters = ValueAdapters(
                adapters = config.adapters
            ),
            allowedUrlSchemes = config.allowedUrlSchemes,
            timeSource = timeSource,
        )

        cacheBudget = CacheBudget(
            maxTotalEntries = config.cacheConfig.maxTotalEntries,
            evictIdleAfter = config.cacheConfig.evictIdleThemesAfter,
            timeSource = timeSource,
        )
    }

    override fun theme(themeConfig: SiluetThemeConfig.() -> Unit): SiluetTheme {
        val themeConfig = SiluetThemeConfig().apply(themeConfig)

        val assetLoader: SiluetAssetLoader = themeConfig.assetLoader
            ?: throw IllegalArgumentException("SiluetAssetLoader must be configured in SiluetThemeConfig.")

        val defaultLocale = themeConfig.defaultLocale ?: config.defaultLocale
            ?: throw IllegalArgumentException("defaultLocale must be configured in SiluetThemeConfig or SiluetConfig.")

        val maxEntries = themeConfig.maxCacheEntries
            ?.also { limit ->
                require(limit > 0) { "maxCacheEntries must be greater than 0" }
                require(limit <= config.cacheConfig.maxTotalEntries) {
                    "maxCacheEntries ($limit) must not exceed maxTotalEntries (${config.cacheConfig.maxTotalEntries})"
                }
            }
            ?: config.cacheConfig.maxEntriesPerTheme

        val themeCache = ThemeCache(
            maxSize = maxEntries,
            sizeListener = cacheBudget,
            createdAt = timeSource.markNow()
        )

        val theme = SiluetTheme(
            viewsLoader = SiluetViewsLoader(
                cache = themeCache,
                assetLoader = assetLoader,
                validator = viewValidator
            ),
            sectionsGroupsLoader = SiluetSectionsGroupLoader(
                assetLoader = assetLoader,
                json = json,
                cache = themeCache,
            ),
            templateLoader = SiluetTemplateLoader(
                assetLoader = assetLoader,
                json = json,
                cache = themeCache,
            ),
            translations = LocaleRegistry(
                defaultLocale = defaultLocale,
                assetLoader = assetLoader,
                strictMode = config.strictMode,
                cache = themeCache,
                tags = config.translationTags
            ),
            renderer = renderer,
            cache = themeCache,
            cacheBudget = cacheBudget,
            renderAttributes = themeConfig.renderAttributesBuilder.build()
        )

        cacheBudget.register(theme, themeCache)

        return theme
    }
}
