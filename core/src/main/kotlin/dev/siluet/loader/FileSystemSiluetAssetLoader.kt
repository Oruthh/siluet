package dev.siluet.loader

import dev.siluet.exception.SiluetSecurityException
import java.nio.file.Files
import java.nio.file.Path
import java.util.Locale
import kotlin.io.path.exists
import kotlin.io.path.isDirectory
import kotlin.io.path.isRegularFile
import kotlin.io.path.readText

/**
 * File system implementation of [SiluetAssetLoader]: reads a theme from a directory on disk, e.g. themes stored on a
 * volume outside the application, or the theme sources in development, so edits show after
 * [dev.siluet.theme.SiluetTheme.clearCache].
 *
 * The directory has the same layout as for [ResourceSiluetAssetLoader]:
 * ```text
 * aurora/
 * ├── templates/home.json
 * ├── sections/hero.html
 * ├── sections/groups/footer.json
 * ├── layouts/main.html
 * ├── components/card.html
 * └── locales/en.json
 * ```
 *
 * ```kotlin
 * val theme = siluet.theme {
 *     assetLoader = FileSystemSiluetAssetLoader(Path.of("/srv/themes/aurora"))
 * }
 * ```
 *
 * Files are read as UTF-8 on every call; the theme caches what it loads.
 *
 * ### Files outside the theme
 * Only files inside [root] are read. A name that leaves the directory, or a symbolic link whose target is outside
 * it, fails with a [SiluetSecurityException], also when the file does not exist. Symbolic links that stay inside the
 * theme are followed.
 *
 * ### Source names
 * By default the [SiluetAsset.sourceName] of an asset is the file within the theme with the name of the theme
 * directory in front, e.g. `aurora/layouts/main.html`, so error messages, logs and error pages don't reveal where
 * themes are stored. With [absoluteSourceNames] it is the real path of the file, e.g. in development, so an IDE can
 * open it.
 *
 * @param root The theme directory. It is resolved to its real path when the loader is created.
 * @param locales The locales of the theme, returned by [availableLocales] instead of listing the `locales/`
 *                directory. Every locale must have a file. Defaults to an empty set, which means the directory
 *                is listed.
 * @param absoluteSourceNames Whether source names, and errors about files outside the theme, show the real path of
 *                            the file instead of the path within the theme.
 * @throws IllegalArgumentException If [root] does not exist or is not a directory.
 */
class FileSystemSiluetAssetLoader(
    root: Path,
    private val locales: Set<Locale> = emptySet(),
    private val absoluteSourceNames: Boolean = false,
) : SiluetAssetLoader {
    private val root: Path

    init {
        val absolute = root.toAbsolutePath().normalize()
        require(absolute.exists()) { "Theme directory '$absolute' does not exist." }
        require(absolute.isDirectory()) { "Theme directory '$absolute' is not a directory." }
        this.root = absolute.toRealPath()
    }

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
     * Returns the configured [locales], or, when none were given, the locales of the `.json` files in the `locales/`
     * directory of the theme.
     *
     * Only files named by a language tag in its standard form count: `pt-BR.json` is listed as `pt-BR`, while
     * `PT-br.json`, `_draft.json` or `notes.txt` are skipped. Returns an empty set when the theme has no `locales/`
     * directory.
     *
     * The directory is listed on every call; the theme keeps the result until its cache is cleared.
     *
     * @return The locales of the theme, or an empty set if they are unknown.
     */
    override fun availableLocales(): Set<Locale> {
        if(locales.isNotEmpty()) {
            return locales
        }

        val localesDir = root.resolve("locales")

        if(!localesDir.isDirectory()) {
            return emptySet()
        }

        if(!localesDir.toRealPath().startsWith(root)) {
            return emptySet()
        }

        return Files.list(localesDir).use { files ->
            files.filter { it.isRegularFile() && it.toRealPath().startsWith(root) }
                .map { it.fileName.toString() }
                .filter { it.endsWith(".json") }
                .map { it.removeSuffix(".json") }
                .filter { tag -> Locale.forLanguageTag(tag).toLanguageTag() == tag }
                .map { Locale.forLanguageTag(it) }
                .toList()
                .toSet()
        }
    }

    private fun load(path: String): SiluetAsset? {
        val file = root.resolve(path).normalize()
        if(!file.startsWith(root)) {
            throw outside(path)
        }
        if(!file.exists()) {
            return null
        }
        val real = file.toRealPath()
        if(!real.startsWith(root)) {
            throw outside(path)
        }
        if(!real.isRegularFile()) {
            return null
        }
        return SiluetAsset(displayName(path), real.readText())
    }

    private fun outside(path: String): SiluetSecurityException =
        SiluetSecurityException("Theme file '${displayName(path)}' is outside the theme directory.")

    private fun displayName(path: String) =
        if (absoluteSourceNames) "$root/$path" else "${root.fileName}/$path"
}
