package dev.siluet.theme

import dev.siluet.blueprint.SectionsGroup
import dev.siluet.cache.CacheBudget
import dev.siluet.cache.CacheKey
import dev.siluet.cache.SiluetCacheStats
import dev.siluet.cache.ThemeCache
import dev.siluet.exception.SiluetAssetNotFoundException
import dev.siluet.exception.SiluetBlueprintException
import dev.siluet.exception.SiluetLimitExceededException
import dev.siluet.exception.SiluetViewException
import dev.siluet.exception.internal.LayoutViewNotFoundException
import dev.siluet.exception.internal.LexerException
import dev.siluet.exception.internal.LimitExceededException
import dev.siluet.exception.internal.ParseException
import dev.siluet.exception.internal.RenderException
import dev.siluet.exception.internal.TemplateLoadingException
import dev.siluet.exception.internal.TemplateNotFoundException
import dev.siluet.loader.AssetNames
import dev.siluet.loader.SiluetAssetType
import dev.siluet.loader.SiluetSectionsGroupLoader
import dev.siluet.loader.SiluetTemplateLoader
import dev.siluet.loader.SiluetViewsLoader
import dev.siluet.locale.LocaleRegistry
import dev.siluet.render.RenderContext
import dev.siluet.render.SiluetRenderer
import dev.siluet.render.attribute.RenderAttributes
import dev.siluet.view.SiluetSectionView
import dev.siluet.view.SiluetView
import java.util.Locale

/**
 * A theme: a set of templates, layouts, sections, components and translations, read through one
 * [dev.siluet.loader.SiluetAssetLoader] and rendered with the filters, directives and settings of the
 * [dev.siluet.Siluet] engine it was created from.
 *
 * Each theme keeps its own cache of compiled views, parsed templates and section groups, and translations.
 * Themes do not see each other's assets or translations, which makes it possible to serve many tenants,
 * each with its own theme, from one engine. Cache limits and idle eviction are configured on the engine with
 * [dev.siluet.SiluetConfig.cache].
 *
 * Create themes with [dev.siluet.Siluet.theme]. A theme is thread-safe; create it once and reuse it for all
 * renders, because every new theme starts with an empty cache.
 *
 * ### Example:
 * ```kotlin
 * val theme = siluet.theme {
 *     assetLoader = ResourceSiluetAssetLoader("theme")
 * }
 *
 * val html = theme.render("home", model) {
 *     locale = Locale.ENGLISH
 *     zoneId = ZoneId.of("Europe/London")
 * }
 * ```
 */
class SiluetTheme internal constructor(
    private val viewsLoader: SiluetViewsLoader,
    private val sectionsGroupsLoader: SiluetSectionsGroupLoader,
    private val templateLoader: SiluetTemplateLoader,
    internal val translations: LocaleRegistry,
    private val renderer: SiluetRenderer,
    private val cache: ThemeCache,
    private val cacheBudget: CacheBudget,
    internal val renderAttributes: RenderAttributes,
) {
    internal fun getComponentView(name: String): SiluetView {
        return viewsLoader.getOrCompileComponentView(name)
    }

    internal fun getSectionView(name: String): SiluetSectionView {
        return viewsLoader.getOrCompileSectionView(name)
    }

    internal fun getSectionsGroup(name: String): SectionsGroup {
        return sectionsGroupsLoader.getOrCompileSectionsGroup(name)
    }

    /**
     * Renders a fully orchestrated template defined by a JSON configuration.
     *
     * Resolves the template configuration from `templates/<templateName>.json` through this theme's asset loader,
     * loads the associated layout, binds the configured sections and renders the result. Assets are compiled on
     * first use and served from this theme's cache afterwards.
     *
     * ### Example:
     * ```kotlin
     * val html = theme.render("main", model) {
     *     locale = Locale.ENGLISH
     *     zoneId = ZoneId.of("Europe/London")
     * }
     * ```
     *
     * @param templateName The identifier of the template configuration (without the `.json` extension), made of
     * letters, digits, `_` and `-`, with `/` between folders, e.g. `"home"` or `"pages/about"`.
     * @param model The data model exposed to layouts and sections. Defaults to [Unit] when no data is required.
     * @param contextBuilder Optional DSL builder configuring render-time context parameters such as locale, timezone
     * or render attributes.
     * @return The fully rendered HTML string.
     * @throws SiluetViewException If rendering fails at a position in an HTML view.
     * @throws SiluetBlueprintException If the template or a section group it uses is invalid, names an invalid
     * layout or section, or names a layout that does not exist.
     * @throws SiluetAssetNotFoundException If the template does not exist or [templateName] is not a valid name.
     */
    fun render(
        templateName: String,
        model: Any = Unit,
        contextBuilder: RenderContext.Builder.() -> Unit = {}
    ): String {
        cacheBudget.beforeRender(cache)

        if(!AssetNames.isValid(templateName)) {
            throw SiluetAssetNotFoundException("template", templateName)
        }

        return try{
            val template = templateLoader.getOrCompileTemplate(templateName)

            val layoutView = try {
                viewsLoader.getOrCompileLayoutView(template.layout)
            } catch (e: LayoutViewNotFoundException) {
                throw SiluetBlueprintException(e.message!!, template.sourceName)
            }

            renderer.render(
                nodes = layoutView.ast,
                model = model,
                template = template,
                theme = this,
                contextBuilder = contextBuilder
            )
        } catch (e: LimitExceededException) {
            throw SiluetLimitExceededException(e.message!!, e.limitType, e.sourceLocation)
        } catch (e: RenderException) {
            throw SiluetViewException(e.message!!, e.sourceLocation)
        } catch (e: ParseException) {
            throw SiluetViewException(e.message!!, e.sourceLocation)
        } catch (e: LexerException) {
            throw SiluetViewException(e.message!!, e.sourceLocation)
        } catch (e: TemplateLoadingException) {
            throw SiluetBlueprintException(e.message!!, e.sourceName)
        } catch (_: TemplateNotFoundException) {
            throw SiluetAssetNotFoundException("template", templateName)
        }
    }

    /**
     * Removes everything this theme has cached, so the next render loads and compiles every asset again.
     *
     * Only this theme is affected. Use it after many assets of the theme have changed; for a single asset
     * prefer [invalidate]. The list of [availableLocales] is read from the loader again. The counters in
     * [cacheStats] are kept.
     */
    fun clearCache() {
        cache.invalidateAll()
        translations.clear()
    }

    /**
     * Removes a single asset from this theme's cache, so the next render loads and compiles it again,
     * e.g. after the asset was changed in a theme editor or in the database.
     *
     * Only this theme is affected; other themes keep their cached copy. Invalidating an asset that is not cached
     * does nothing. For [SiluetAssetType.LOCALE] the [name] is the language tag of one locale file (e.g. `"pt"`):
     * that file is reloaded on next use, and every locale whose fallback chain includes it (e.g. `pt-BR`) picks up
     * the change. A newly added locale file is found after invalidating its tag or after [clearCache]. Invalidating
     * a locale also reads the list of [availableLocales] from the loader again.
     *
     * ### Example:
     * ```kotlin
     * theme.invalidate(SiluetAssetType.SECTION, "featuredProducts")
     * ```
     *
     * @param assetType The kind of asset to remove.
     * @param name The asset name as used in templates, e.g. `"featuredProducts"` for `sections/featuredProducts.html`.
     */
    fun invalidate(assetType: SiluetAssetType, name: String) {
        when (assetType) {
            SiluetAssetType.TEMPLATE -> cache.invalidate(CacheKey.Template(name))
            SiluetAssetType.LAYOUT -> cache.invalidate(CacheKey.Layout(name))
            SiluetAssetType.SECTION -> cache.invalidate(CacheKey.Section(name))
            SiluetAssetType.COMPONENT -> cache.invalidate(CacheKey.Component(name))
            SiluetAssetType.SECTIONS_GROUP -> cache.invalidate(CacheKey.SectionsGroup(name))
            SiluetAssetType.LOCALE -> {
                translations.invalidate(Locale.forLanguageTag(name))
            }
        }
    }

    /**
     * Returns a snapshot of this theme's cache statistics: hits, misses, evictions and the current number of entries.
     *
     * Counters accumulate for the lifetime of the theme; [clearCache] and [invalidate] reset only the size.
     */
    fun cacheStats(): SiluetCacheStats {
        return cache.stats()
    }

    /**
     * Returns the locales this theme has translation files for, as reported by its asset loader, e.g. to build
     * a language switcher, `hreflang` links or to match an `Accept-Language` header.
     *
     * The set is read from [dev.siluet.loader.SiluetAssetLoader.availableLocales] on first use and kept until
     * [invalidate] with [SiluetAssetType.LOCALE] or [clearCache]. An empty set means the loader cannot list its
     * locales; translations still work, the theme only can't tell which locales exist.
     *
     * ### Example:
     * ```kotlin
     * val languages = theme.availableLocales().map { it.toLanguageTag() }.sorted() // [en, pl, pt-BR]
     * ```
     *
     * @return The locales of this theme, or an empty set if the loader doesn't know them.
     */
    fun availableLocales(): Set<Locale> {
        return translations.availableLocales()
    }
}