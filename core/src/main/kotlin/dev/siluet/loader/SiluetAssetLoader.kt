package dev.siluet.loader

import java.util.Locale

/**
 * Strategy contract for loading theme assets, templates, layouts, sections, components, and translations.
 *
 * Implementations decouple the Siluet rendering pipeline from underlying storage mechanisms,
 * allowing templates and configurations to be loaded from classpath resources, the local filesystem,
 * databases, or remote stores (e.g., S3 or a headless CMS).
 *
 * All methods return a [SiluetAsset] with the raw content (HTML markup or JSON) and a source name,
 * or `null` if the requested asset does not exist. The source name is shown in error messages and must
 * be unique per asset; see [SiluetAsset] for details.
 *
 * ### Asset names
 * The names passed to [loadTemplate], [loadSectionsGroup], [loadLayout], [loadSection] and [loadComponent]
 * are always valid: one or more parts of letters `A-Z` `a-z`, digits, `_` and `-`, joined by `/`, e.g. `home`,
 * `pages/home-2` or `forms/text-input`. A name never contains `..`, `.`, `\`, `:`, `%`, a space or another
 * character, and never starts or ends with `/`. Siluet rejects any other name, including one that comes from
 * the data of a render, before it calls the loader, so a loader can build a file path or a key from the name
 * as it is. Locales are passed as [Locale]; [Locale.toLanguageTag] always returns a well-formed language tag.
 *
 * ### Example:
 * ```kotlin
 * class DatabaseAssetLoader(private val repository: ThemeRepository) : SiluetAssetLoader {
 *     override fun loadSection(name: String): SiluetAsset? =
 *         repository.findSection(name)?.let { row ->
 *             SiluetAsset(sourceName = "db:theme_sections#${row.id}", content = row.html)
 *         }
 *
 *     // ... other methods
 * }
 * ```
 *
 * @see ResourceSiluetAssetLoader
 * @see FileSystemSiluetAssetLoader
 */
interface SiluetAssetLoader {
    /**
     * Loads a page orchestration configuration by its template [name].
     *
     * Typically maps to a JSON configuration file (e.g., `templates/<name>.json`) defining
     * the layout, sections, and block properties for a specific route or view.
     *
     * @param name The template identifier without file extension.
     * @return The template asset with its JSON configuration, or `null` if not found.
     */
    fun loadTemplate(name: String): SiluetAsset?

    /**
     * Loads a shared section group configuration by its [name].
     *
     * Typically maps to a reusable JSON configuration file (e.g., `sections/groups/<name>.json`)
     * representing shared UI regions such as headers or footers across multiple templates.
     *
     * @param name The section group identifier without file extension.
     * @return The section group asset with its JSON configuration, or `null` if not found.
     */
    fun loadSectionsGroup(name: String): SiluetAsset?

    /**
     * Loads an outer layout template by its [name].
     *
     * Typically maps to an HTML template file (e.g., `layouts/<name>.html`) containing
     * the document frame and placeholders where sections or views are injected.
     *
     * @param name The layout identifier without file extension.
     * @return The layout asset with its HTML markup, or `null` if not found.
     */
    fun loadLayout(name: String): SiluetAsset?

    /**
     * Loads an individual section template by its [name].
     *
     * Typically maps to an HTML template file (e.g., `sections/<name>.html`) representing
     * a modular, configurable building block within a page layout.
     *
     * @param name The section identifier without file extension.
     * @return The section asset with its HTML markup, or `null` if not found.
     */
    fun loadSection(name: String): SiluetAsset?

    /**
     * Loads a reusable component template by its [name].
     *
     * Typically maps to an HTML template file (e.g., `components/<name>.html`) representing
     * lightweight snippets or partials invoked directly by other templates or sections.
     *
     * @param name The component identifier without file extension.
     * @return The component asset with its HTML markup, or `null` if not found.
     */
    fun loadComponent(name: String): SiluetAsset?

    /**
     * Loads the translations written for exactly the given [locale].
     *
     * Typically maps to a JSON dictionary named by the locale's BCP 47 language tag
     * ([Locale.toLanguageTag]), e.g. `locales/pt-BR.json`, `locales/zh-Hant.json` or `locales/pl.json`,
     * containing the translations used by the `t` filter.
     *
     * Return only the file for this exact locale and `null` when it does not exist; do not fall back to
     * another locale (e.g. from `pt-BR` to `pt`). The theme asks for every locale of its fallback chain
     * on its own and merges the results key by key.
     *
     * @param locale The requested [Locale].
     * @return The locale asset with its JSON translations, or `null` if no file exists for exactly this locale.
     */
    fun loadLocale(locale: Locale): SiluetAsset?

    /**
     * Returns the locales this loader has translation files for, e.g. `[en, pt, pt-BR]`.
     *
     * The theme asks for the set once and keeps it until [dev.siluet.theme.SiluetTheme.invalidate] with
     * [SiluetAssetType.LOCALE] or [dev.siluet.theme.SiluetTheme.clearCache]. It exposes the set as
     * [dev.siluet.theme.SiluetTheme.availableLocales] and builds the fallback chain from it: [loadLocale] is called
     * only for the listed locales, and files of locales outside the set are never loaded.
     *
     * Return an empty set when the locales cannot be listed. The theme then calls [loadLocale] for every locale
     * of the fallback chain and skips the ones that return `null`. This is the default, so loaders written before
     * this method existed keep working.
     *
     * Every listed locale must have a file: a listed locale for which [loadLocale] returns `null` fails the render
     * with [dev.siluet.exception.SiluetLocaleNotFoundException].
     *
     * @return The locales with a translation file, or an empty set if they are unknown.
     */
    fun availableLocales(): Set<Locale> = emptySet()
}