package dev.siluet.loader

import java.net.URI
import java.nio.file.FileSystem
import java.nio.file.FileSystemAlreadyExistsException
import java.nio.file.FileSystems
import java.nio.file.Files
import java.nio.file.Path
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
 * ### Available locales
 * [availableLocales] lists the `locales/` directory under the [prefix], both on disk (e.g. when running from
 * an IDE or tests) and inside a JAR. Some builds don't let the directory be listed, e.g. JARs packed without
 * directory entries or a GraalVM native image. There the set is empty and the theme looks up each locale file
 * by trying to load it. Pass [locales] to list the locales yourself in such builds:
 * ```kotlin
 * val loader = ResourceSiluetAssetLoader("theme", locales = setOf(Locale.ENGLISH, Locale.forLanguageTag("pl")))
 * ```
 *
 * @param prefix Root directory path prepended to all asset paths (e.g., `"theme"` or `"templates/v1"`).
 *               Defaults to an empty string (root of classpath).
 * @param locales The locales of the theme, returned by [availableLocales] instead of listing the `locales/`
 *                directory. Every locale must have a file. Defaults to an empty set, which means the directory
 *                is listed.
 */
class ResourceSiluetAssetLoader(
    private val prefix: String = "",
    private val locales: Set<Locale> = emptySet(),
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
     * Returns the configured [locales], or, when none were given, the locales of the `.json` files
     * in the `locales/` directory under the [prefix].
     *
     * Only files named by a language tag in its standard form count: `pt-BR.json` is listed as `pt-BR`,
     * while `PT-br.json`, `_draft.json` or `notes.txt` are skipped. Returns an empty set when the directory
     * does not exist or cannot be listed in this build (see [ResourceSiluetAssetLoader]).
     *
     * The directory is listed on every call; the theme keeps the result until its cache is cleared.
     *
     * @return The locales of the theme, or an empty set if they are unknown.
     */
    override fun availableLocales(): Set<Locale> {
        if(locales.isNotEmpty()) {
            return locales
        }

        val url = javaClass.getResource(resourcePath("locales"))
            ?: return emptySet()
        return try {
            when(url.protocol) {
                "file" -> listLocales(Path.of(url.toURI()))
                "jar" -> withJarFileSystem(url.toURI()) { fs ->
                    listLocales(fs.provider().getPath(url.toURI()))
                }
                else -> emptySet()
            }
        } catch (_: Exception) {
            emptySet()
        }
    }

    /**
     * Reads a resource from the classpath by its relative [path], normalized with the configured [prefix].
     *
     * @param path The relative resource path (e.g., `"templates/index.json"`).
     * @return The UTF-8 decoded content with its classpath path as source name, or `null` if the resource cannot be found on the classpath.
     */
    private fun load(path: String): SiluetAsset? {
        val resourcePath = resourcePath(path)
        return javaClass.getResourceAsStream(resourcePath)
            ?.bufferedReader()
            ?.use { SiluetAsset(
                sourceName = resourcePath,
                content = it.readText()
            ) }
    }

    private fun listLocales(directory: Path): Set<Locale> {
        return Files.list(directory).use { files ->
            files.map {  it.fileName.toString()  }
                .filter { it.endsWith(".json") }
                .map { it.removeSuffix(".json") }
                .filter { tag -> Locale.forLanguageTag(tag).toLanguageTag() == tag }
                .map { Locale.forLanguageTag(it) }
                .toList()
                .toSet()
        }
    }

    private fun <T> withJarFileSystem(uri: URI, block: (FileSystem) -> T): T {
        val (fs, created) = try {
            FileSystems.newFileSystem(uri, emptyMap<String, Any>()) to true
        } catch (_: FileSystemAlreadyExistsException) {
            FileSystems.getFileSystem(uri) to false
        }
        try{
            return block(fs)
        } finally {
            if (created) {
                fs.close()
            }
        }
    }

    private fun resourcePath(path: String): String {
        val normalized = if (prefix.isEmpty()) path else "$prefix/$path"
        return if (normalized.startsWith("/")) normalized else "/$normalized"
    }
}