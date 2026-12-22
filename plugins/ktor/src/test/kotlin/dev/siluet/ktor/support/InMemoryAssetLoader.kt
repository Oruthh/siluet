package dev.siluet.ktor.support

import dev.siluet.loader.SiluetAsset
import dev.siluet.loader.SiluetAssetLoader
import java.util.Locale

/**
 * In-memory [SiluetAssetLoader] for tests: [assets] maps paths such as `templates/home.json`, `layouts/main.html`
 * or `locales/en.json` to their content. The map is read on every load, so a mutable map can change between renders.
 */
internal class InMemoryAssetLoader(private val assets: Map<String, String>) : SiluetAssetLoader {
    private fun load(path: String): SiluetAsset? = assets[path]?.let { SiluetAsset("memory:$path", it) }

    override fun loadTemplate(name: String) = load("templates/$name.json")
    override fun loadSectionsGroup(name: String) = load("sections/groups/$name.json")
    override fun loadLayout(name: String) = load("layouts/$name.html")
    override fun loadSection(name: String) = load("sections/$name.html")
    override fun loadComponent(name: String) = load("components/$name.html")
    override fun loadLocale(locale: Locale) = load("locales/${locale.toLanguageTag()}.json")

    override fun availableLocales(): Set<Locale> =
        assets.keys
            .filter { it.startsWith("locales/") && it.endsWith(".json") }
            .map { Locale.forLanguageTag(it.removePrefix("locales/").removeSuffix(".json")) }
            .toSet()
}
