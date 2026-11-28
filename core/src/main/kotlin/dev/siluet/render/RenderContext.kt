package dev.siluet.render

import dev.siluet.locale.LocaleRegistry
import java.time.ZoneId
import java.util.Locale

/**
 * Immutable runtime execution context passed to template evaluations, filters, and directives.
 *
 * Encapsulates regional and temporal configurations—such as the target [locale] for translations,
 * currency, and number formatting, alongside the [zoneId] for timezone-aware date and time representations.
 *
 * Instances are typically configured per render invocation via [RenderContext.Builder]:
 * ```kotlin
 * val html = theme.render("orderSummary", order) {
 *     locale = Locale.GERMANY
 *     zoneId = ZoneId.of("Europe/Berlin")
 * }
 * ```
 *
 * @property locale The active [Locale] used for localization dictionaries and regional formatting.
 * @property zoneId The active [ZoneId] used to normalize temporal values and timestamps during formatting.
 */
class RenderContext internal constructor(
    val locale: Locale,
    val zoneId: ZoneId,
    internal val localeRegistry: LocaleRegistry ?= null
) {
    /**
     * Settings of a single render, configured in the trailing block of [dev.siluet.theme.SiluetTheme.render].
     *
     * Siluet builds the [RenderContext] from it; properties that are not set fall back to the defaults
     * described on each property.
     */
    class Builder {
        /**
         * The locale of this render, used for translations and locale-aware filters such as `date`.
         *
         * `null` (the default) means the default locale of the theme that renders, see
         * [dev.siluet.theme.SiluetThemeConfig.defaultLocale]. The JVM default locale is never used.
         */
        var locale: Locale? = null

        /**
         * The target time zone for temporal formatting operations.
         *
         * Defaults to [ZoneId.systemDefault].
         */
        var zoneId: ZoneId = ZoneId.systemDefault()

        internal fun build(localeRegistry: LocaleRegistry, defaultLocale: Locale): RenderContext {
            return RenderContext(
                locale = locale ?: defaultLocale,
                zoneId = zoneId,
                localeRegistry = localeRegistry
            )
        }
    }
}
