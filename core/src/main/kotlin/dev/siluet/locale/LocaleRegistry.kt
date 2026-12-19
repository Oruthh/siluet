package dev.siluet.locale

import dev.siluet.cache.CacheKey
import dev.siluet.cache.ThemeCache
import dev.siluet.exception.SiluetLocaleNotFoundException
import dev.siluet.exception.internal.MissingTranslationException
import dev.siluet.loader.SiluetAssetLoader
import dev.siluet.render.RenderContext
import java.util.Locale
import java.util.ResourceBundle

internal class LocaleRegistry(
    internal val defaultLocale: Locale,
    private val assetLoader: SiluetAssetLoader,
    private val strictMode: Boolean,
    private val cache: ThemeCache,
    tags: Map<String, SiluetTranslationTag>,
) {
    private class Chain(
        val candidates: List<Locale>,
        val found: List<Locale>
    )

    private val parser = LocaleParser(tags.keys)
    private val formatter = TranslationMessageFormatter(
        tags = tags,
        strictMode = strictMode
    )

    private val control = ResourceBundle.Control.getNoFallbackControl(ResourceBundle.Control.FORMAT_DEFAULT)

    private val chains = object : LinkedHashMap<Locale, Chain>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Locale, Chain>) = size > MAX_CHAINS
    }

    @Volatile
    private var available: Set<Locale>? = null

    fun getTranslation(
        locale: Locale,
        translationId: String,
        params: Map<String, Any?>,
        renderContext: RenderContext
    ): Any {
        val found = resolveChain(locale).found

        for(foundLocale in found){
            file(foundLocale)[translationId]?.let {
                return formatter.format(
                    key = translationId,
                    message = it,
                    messageLocale = foundLocale,
                    renderLocale = locale,
                    params = params,
                    renderContext = renderContext
                )
            }
        }
        return if (strictMode) throw MissingTranslationException(translationId, locale, found) else translationId
    }

    fun availableLocales(): Set<Locale> {
        return available ?: assetLoader.availableLocales().toSet().also { available = it }
    }

    fun invalidate(locale: Locale) {
        synchronized(chains) {
            chains.values.removeIf {
                locale in it.candidates
            }
        }
        cache.invalidate(CacheKey.LocaleFile(locale))
        available = null
    }

    fun clear() {
        synchronized(chains) {
            chains.clear()
        }
        available = null
    }

    private fun resolveChain(locale: Locale): Chain {
        synchronized(chains) {
            chains[locale]
        }?.let {
            return it
        }

        val candidates = candidates(locale)
        val available = availableLocales()
        val found = if (available.isEmpty()) {
            probe(candidates)
        } else {
            known(candidates, available)
        }

        if(found.isEmpty()) {
            throw SiluetLocaleNotFoundException(locale)
        }

        val chain = Chain(
            candidates = candidates,
            found = found
        )

        synchronized(chains) {
            chains[locale] = chain
        }

        return chain
    }

    private fun candidates(locale: Locale): List<Locale> {
        return (control.getCandidateLocales("", locale) + control.getCandidateLocales("", defaultLocale))
            .filter { it != Locale.ROOT }
            .distinct()
    }

    private fun file(locale: Locale): Map<String, TranslationMessage> {
        return cache.computeIfAbsent(CacheKey.LocaleFile(locale)) {
            val asset = assetLoader.loadLocale(locale)
                ?: throw SiluetLocaleNotFoundException(locale)
            parser.parse(asset.content, asset.sourceName, locale)
        }
    }

    private fun probe(candidates: List<Locale>): List<Locale> {
       return candidates.filter { candidate ->
            cache.get(CacheKey.LocaleFile(candidate)) != null ||
                    assetLoader.loadLocale(candidate)?.also { asset ->
                        cache.put(
                            CacheKey.LocaleFile(candidate),
                            parser.parse(
                                content = asset.content,
                                sourceName = asset.sourceName,
                                locale = candidate
                            )
                        )
                    } != null
        }
    }

    private fun known(candidates: List<Locale>, available: Set<Locale>): List<Locale>{
        return candidates
            .filter { it in available }
            .onEach { file(it) }
    }

    private companion object {
        const val MAX_CHAINS = 512
    }
}