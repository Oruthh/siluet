package dev.siluet.render

import dev.siluet.adapter.ValueAdapters
import dev.siluet.html.UrlEncoder
import dev.siluet.locale.LocaleRegistry
import dev.siluet.render.attribute.RenderAttributes
import java.time.ZoneId
import java.util.Locale

/**
 * Immutable runtime execution context passed to template evaluations, filters, and directives.
 *
 * Encapsulates regional and temporal configurations—such as the target [locale] for translations,
 * currency, and number formatting, alongside the [zoneId] for timezone-aware date and time representations—the
 * render [attributes] that the application and plugins pass to filters and directives, and the engine's value
 * [adapters].
 *
 * Instances are typically configured per render invocation via [RenderContext.Builder]:
 * ```kotlin
 * val html = theme.render("orderSummary", order) {
 *     locale = Locale.GERMANY
 *     zoneId = ZoneId.of("Europe/Berlin")
 *     attributes { this[ImageAttributes.CdnBaseUrl] = "https://cdn.example.com/shop-42" }
 * }
 * ```
 *
 * @property locale The active [Locale] used for localization dictionaries and regional formatting.
 * @property zoneId The active [ZoneId] used to normalize temporal values and timestamps during formatting.
 * @property attributes The render attributes of this render: the values set in [Builder.attributes], falling back to
 * the theme's values from [dev.siluet.theme.SiluetThemeConfig.attributes]. Not visible to template expressions.
 * @property adapters The value adapters registered on the engine with [dev.siluet.SiluetConfig.adapter]. Filters and
 * directives call `adapters.adapt<T>(value)` to get a value as the type they understand.
 */
class RenderContext internal constructor(
    val locale: Locale,
    val zoneId: ZoneId,
    val attributes: RenderAttributes,
    val adapters: ValueAdapters,
    internal val localeRegistry: LocaleRegistry ?= null,
    internal val allowedUrlSchemes: Set<String> = setOf("http", "https", "mailto", "tel", "sms"),
    internal val strictMode: Boolean = false,
) {

    /**
     * Text of [value] as `{{ }}` would print it, for filters and directives that print a value they received.
     *
     * Text, numbers, booleans, characters, `java.time` and `kotlin.time` values, [java.util.Locale], [java.util.UUID]
     * and [java.util.Currency] give their text, enums give their name, [SiluetPrintable] gives its template text and
     * `null` gives an empty text. [dev.siluet.html.SafeHTML] is returned as it is, so [dev.siluet.html.HTMLEscape.escape]
     * leaves it unescaped. Any other value is never converted with `toString()`.
     *
     * ```kotlin
     * directive("badge") {
     *     val label = positional<Any?>("label")
     *     apply { _, ctx, out -> out.append(HTMLEscape.escape(ctx.printableText(args[label]))) }
     * }
     * ```
     *
     * @throws dev.siluet.exception.SiluetSecurityException If [value] is not meant to be printed; the engine adds the
     * location of the filter or directive in the view.
     */
    fun printableText(value: Any?): CharSequence {
        return PrintableText.of(value)
    }

    fun safeUrl(value: Any?): String {
        return when (val result = UrlEncoder.start(printableText(value), allowedUrlSchemes)) {
            is UrlEncoder.Start.Allowed -> result.url
            is UrlEncoder.Start.Rejected -> {
                require(!strictMode) {
                    "URL scheme '${result.scheme}' is not allowed."
                }
                UrlEncoder.INVALID_URL
            }
        }
    }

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

        internal val renderAttributesBuilder: RenderAttributes.Builder = RenderAttributes.Builder()

        /**
         * Sets render attributes for this render only.
         *
         * A value set here replaces the theme's value of the same key (see
         * [dev.siluet.theme.SiluetThemeConfig.attributes]) in this render; keys not set here keep the theme's values.
         * Several blocks add up, and a later value of the same key replaces an earlier one.
         *
         * ### Example:
         * ```kotlin
         * val html = theme.render("product", model) {
         *     attributes { this[ImageAttributes.CdnBaseUrl] = "https://staging-cdn.example.com/shop-42" }
         * }
         * ```
         *
         * @param block Lambda that sets values with `this[key] = value`.
         */
        fun attributes(block: RenderAttributes.Builder.() -> Unit) {
            renderAttributesBuilder.block()
        }

        internal fun build(
            localeRegistry: LocaleRegistry,
            defaultLocale: Locale,
            renderAttributes: RenderAttributes,
            valueAdapters: ValueAdapters,
            allowedUrlSchemes: Set<String>,
            strictMode: Boolean,
        ): RenderContext {
            return RenderContext(
                locale = locale ?: defaultLocale,
                zoneId = zoneId,
                attributes = renderAttributesBuilder.build(renderAttributes),
                adapters = valueAdapters,
                localeRegistry = localeRegistry,
                allowedUrlSchemes = allowedUrlSchemes,
                strictMode = strictMode,
            )
        }
    }
}
