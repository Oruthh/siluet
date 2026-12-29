package dev.siluet

import dev.siluet.adapter.ValueAdapters
import dev.siluet.cache.CacheBudget
import dev.siluet.cache.CacheConfig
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
import dev.siluet.global.GlobalObjectsReadability
import dev.siluet.global.GlobalValue
import dev.siluet.locale.LocaleRegistry
import dev.siluet.locale.SiluetTranslationTag
import dev.siluet.page.SiluetPage
import dev.siluet.reflect.CachedReflectionPropertyAccessor
import dev.siluet.security.SecurityPolicy
import dev.siluet.theme.SiluetTheme
import dev.siluet.theme.SiluetThemeConfig
import dev.siluet.view.ViewValidator
import java.util.Locale
import kotlin.reflect.KClass
import kotlin.time.TimeSource

/**
 * The [Siluet] engine created by `Siluet { }`. Use the factory instead of creating this class yourself.
 */
class DefaultSiluet(
    config: SiluetConfig,
) : Siluet {
    override val filters: Map<String, FilterSignature>
    override val directives: Map<String, DirectiveSignature>
    override val pages: List<SiluetPage>

    private val securityPolicy: SecurityPolicy

    private val pagesByName: Map<String, SiluetPage>
    private val pagesByModel: Map<KClass<*>, SiluetPage>

    private val translationTags: Map<String, SiluetTranslationTag>

    private val strictMode: Boolean
    private val defaultLocale: Locale?
    private val cacheConfig: CacheConfig

    private val globalObjects: Map<String, GlobalValue>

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

        cacheConfig = config.cacheConfig
        cacheConfig.validate()

        securityPolicy = config.securityConfig.build()

        pages = config.pages
        pagesByName = config.pagesByName
        pagesByModel = config.pagesByModel

        pages.forEach {
            if(!securityPolicy.isReadableModel(it.modelClass)) {
                throw IllegalArgumentException(
                    "Model class ${it.modelClass.java.name} of page '${it.templateName}' is not readable in templates. " +
                            "Annotate it with @SiluetModel or register it with allow(...)."
                )
            }
        }

        globalObjects = config.globalObjectsRegistry.values
        GlobalObjectsReadability.checkReadable(globalObjects, securityPolicy)

        val allFilters = BuiltInFilter.createAll() + config.declaredFilters
        filters = allFilters.mapValues { it.value.signature }

        directives = config.directives

        translationTags = config.translationTags

        strictMode = config.strictMode
        defaultLocale = config.defaultLocale

        viewValidator = ViewValidator(
            filters = allFilters,
            directives = config.declaredDirectives,
            allowedUrlSchemes = config.allowedUrlSchemes
        )

        val propertyAccessor = CachedReflectionPropertyAccessor(
            securityPolicy = securityPolicy,
        )

        renderer = SiluetRenderer(
            maxLoopIterations = config.maxLoopIterations,
            maxRenderDepth = config.maxRenderDepth,
            maxOutputSize = config.maxOutputSize,
            maxRenderedNodes = config.maxRenderedNodes,
            renderTimeout = config.renderTimeout,
            strictMode = strictMode,
            accessor = propertyAccessor,
            filters = allFilters,
            directives = config.declaredDirectives,
            valueAdapters = ValueAdapters(
                adapters = config.adapters
            ),
            allowedUrlSchemes = config.allowedUrlSchemes,
            timeSource = timeSource,
            securityPolicy = securityPolicy
        )

        cacheBudget = CacheBudget(
            maxTotalEntries = cacheConfig.maxTotalEntries,
            evictIdleAfter = cacheConfig.evictIdleThemesAfter,
            timeSource = timeSource,
        )
    }

    override fun theme(themeConfig: SiluetThemeConfig.() -> Unit): SiluetTheme {
        val themeConfig = SiluetThemeConfig().apply(themeConfig)

        val assetLoader: SiluetAssetLoader = themeConfig.assetLoader
            ?: throw IllegalArgumentException("SiluetAssetLoader must be configured in SiluetThemeConfig.")

        val defaultLocale = themeConfig.defaultLocale ?: defaultLocale
            ?: throw IllegalArgumentException("defaultLocale must be configured in SiluetThemeConfig or SiluetConfig.")

        val maxEntries = themeConfig.maxCacheEntries
            ?.also { limit ->
                require(limit > 0) { "maxCacheEntries must be greater than 0" }
                require(limit <= cacheConfig.maxTotalEntries) {
                    "maxCacheEntries ($limit) must not exceed maxTotalEntries (${cacheConfig.maxTotalEntries})"
                }
            }
            ?: cacheConfig.maxEntriesPerTheme

        GlobalObjectsReadability.checkReadable(themeConfig.globalObjectsRegistry.values, securityPolicy)
        val themeGlobalObjects = globalObjects + themeConfig.globalObjectsRegistry.values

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
                strictMode = strictMode,
                cache = themeCache,
                tags = translationTags
            ),
            renderer = renderer,
            cache = themeCache,
            cacheBudget = cacheBudget,
            renderAttributes = themeConfig.renderAttributesBuilder.build(),
            pagesByName = pagesByName,
            pagesByModel = pagesByModel,
            globalObjects = themeGlobalObjects
        )

        cacheBudget.register(theme, themeCache)

        return theme
    }
}
