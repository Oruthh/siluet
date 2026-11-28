package dev.siluet.loader

import java.util.Locale

/**
 * Classpath resource-based implementation of [SiluetAssetLoader].
 *
 * Resolves template JSON definitions, HTML layouts, sections, components, section groups,
 * and localization files packaged within JARs or the application's classpath resources
 * (e.g., `src/main/resources`).
 *
 * Relative paths are resolved against an optional root [prefix]:
 * ```kotlin
 * // Resolves resources from "src/main/resources/theme/..."
 * val loader = ResourceSiluetAssetLoader("theme")
 *
 * // Loads "theme/templates/index.json"
 * val template = loader.loadTemplate("index")
 * template?.sourceName // "/theme/templates/index.json"
 * ```
 *
 * The [SiluetAsset.sourceName] of every asset is its absolute classpath path, including the [prefix].
 *
 * @param prefix Root directory path prepended to all asset paths (e.g., `"theme"` or `"templates/v1"`).
 *               Defaults to an empty string (root of classpath).
 */
class ResourceSiluetAssetLoader(
    private val prefix: String = "",
) : SiluetAssetLoader {
    /**
     * Loads a page orchestration configuration from `templates/<name>.json`.
     *
     * @param name The template identifier (without the `.json` extension).
     * @return The template asset, or `null` if the resource does not exist.
     */
    override fun loadTemplate(name: String): SiluetAsset? {
        return load("templates/$name.json")
    }

    /**
     * Loads a reusable section group configuration from `sections/groups/<name>.json`.
     *
     * @param name The section group identifier (without the `.json` extension).
     * @return The section group asset, or `null` if the resource does not exist.
     */
    override fun loadSectionsGroup(name: String): SiluetAsset? {
        return load("sections/groups/$name.json")
    }

    /**
     * Loads an outer layout template from `layouts/<name>.html`.
     *
     * @param name The layout file identifier (without the `.html` extension).
     * @return The layout asset, or `null` if the resource does not exist.
     */
    override fun loadLayout(name: String): SiluetAsset? {
        return load("layouts/$name.html")
    }

    /**
     * Loads an individual section template from `sections/<name>.html`.
     *
     * @param name The section file identifier (without the `.html` extension).
     * @return The section asset, or `null` if the resource does not exist.
     */
    override fun loadSection(name: String): SiluetAsset? {
        return load("sections/$name.html")
    }

    /**
     * Loads a reusable component template from `components/<name>.html`.
     *
     * @param name The component file identifier (without the `.html` extension).
     * @return The component asset, or `null` if the resource does not exist.
     */
    override fun loadComponent(name: String): SiluetAsset? {
        return load("components/$name.html")
    }

    /**
     * Loads the translations for exactly the specified [locale] from `locales/<language tag>.json`.
     *
     * The file name is the BCP 47 language tag of the locale ([Locale.toLanguageTag]), e.g.
     * `locales/pt-BR.json`, `locales/zh-Hant.json` or `locales/en.json`. No other file is tried;
     * the fallback from `pt-BR` to `pt` and to the theme's default locale is done by the theme.
     *
     * @param locale The target [Locale].
     * @return The locale asset, or `null` if the resource does not exist.
     */
    override fun loadLocale(locale: Locale): SiluetAsset? {
        return load("locales/${locale.toLanguageTag()}.json")
    }

    /**
     * Reads a resource from the classpath by its relative [path], normalized with the configured [prefix].
     *
     * @param path The relative resource path (e.g., `"templates/index.json"`).
     * @return The UTF-8 decoded content with its classpath path as source name, or `null` if the resource cannot be found on the classpath.
     */
    private fun load(path: String): SiluetAsset? {
        val normalized = if(prefix.isEmpty()) {
            path
        } else {
            "$prefix/$path"
        }
        val resourcePath = if (normalized.startsWith("/")) {
            normalized
        } else {
            "/$normalized"
        }
        return javaClass.getResourceAsStream(resourcePath)
            ?.bufferedReader()
            ?.use { SiluetAsset(
                sourceName = resourcePath,
                content = it.readText()
            ) }
    }
}