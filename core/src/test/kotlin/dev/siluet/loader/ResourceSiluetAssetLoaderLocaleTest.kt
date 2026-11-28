package dev.siluet.loader

import org.junit.jupiter.api.Test
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * `ResourceSiluetAssetLoader` resolves `locales/<language tag>.json` for exactly the requested locale,
 * without falling back to the language alone. Fallback is done by the theme, along the locale chain.
 *
 * Uses `test24/locales/`: `pt-BR.json`, `pt.json`, `zh-Hant.json`.
 */
class ResourceSiluetAssetLoaderLocaleTest {

    private val loader = ResourceSiluetAssetLoader("test24")

    private fun load(tag: String) = loader.loadLocale(Locale.forLanguageTag(tag))

    @Test
    fun `regional locale is loaded by its full tag`() {
        assertEquals("/test24/locales/pt-BR.json", load("pt-BR")?.sourceName)
    }

    @Test
    fun `language locale is loaded by its language tag`() {
        assertEquals("/test24/locales/pt.json", load("pt")?.sourceName)
    }

    @Test
    fun `locale with a script is loaded by its full tag`() {
        assertEquals("/test24/locales/zh-Hant.json", load("zh-Hant")?.sourceName)
    }

    @Test
    fun `missing regional file is not replaced by the language file`() {
        assertNull(load("pt-PT"))
    }
}
