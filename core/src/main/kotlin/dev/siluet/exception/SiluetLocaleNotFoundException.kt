package dev.siluet.exception

import java.util.Locale

/**
 * Thrown when no locale file can be found for the locale a translation was requested in.
 * The [assetType] is `locale` and the [name] is the language tag of the requested locale, e.g.
 * `Could not find locale 'pt-BR'`.
 *
 * Locale files are loaded on first use, so a page that uses no translations renders without any.
 *
 * @property locale The locale requested for the render.
 */
class SiluetLocaleNotFoundException(val locale: Locale)
    : SiluetAssetNotFoundException("locale", locale.toLanguageTag())