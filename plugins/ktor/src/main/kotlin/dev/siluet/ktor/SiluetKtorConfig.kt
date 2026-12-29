package dev.siluet.ktor

import dev.siluet.Siluet
import dev.siluet.render.RenderContext
import dev.siluet.theme.SiluetTheme
import io.ktor.server.application.ApplicationCall
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import java.time.ZoneId
import java.util.Locale

/**
 * Configuration of [SiluetKtor].
 *
 * Set [engine] and how the theme of a call is found: a single [theme] for the whole application, or [themeKey]
 * together with [themeFactory] for one theme per key, e.g. per tenant. The configuration is read once, when the
 * application starts.
 *
 * ### Example:
 * ```kotlin
 * install(SiluetKtor) {
 *     engine = siluet
 *     themeKey { call -> tenants.idForHost(call.request.host()) }
 *     themeFactory { key, siluet ->
 *         siluet.theme { assetLoader = DatabaseAssetLoader(repository, key) }
 *     }
 *     contextBuilder { call ->
 *         global("currentPath", call.request.path())
 *     }
 * }
 * ```
 */
class SiluetKtorConfig {
    /** The engine the themes are created from. Required. */
    var engine: Siluet? = null

    /**
     * The single theme used for every call.
     *
     * Set either this or the pair [themeKey] / [themeFactory], not both.
     */
    var theme: SiluetTheme? = null

    /**
     * How many themes created with [themeFactory] are kept. When a new theme exceeds the limit, the least recently
     * used one is dropped, and created again by the next call that needs it. Must be positive.
     */
    var maxThemes: Int = 1000

    /**
     * The dispatcher themes are created and templates rendered on. Asset loaders read files or databases
     * blocking, so the default is [Dispatchers.IO].
     */
    var dispatcher: CoroutineDispatcher = Dispatchers.IO

    /**
     * Development mode: the caches of the theme are cleared before every render, so edited templates show on the
     * next call, and a [dev.siluet.exception.SiluetException] responds with an HTML page showing its message,
     * instead of being thrown.
     *
     * `null`, the default, follows Ktor's `developmentMode`.
     */
    var developmentMode: Boolean? = null

    internal var themeKeyResolver: (suspend (ApplicationCall) -> String?)? = null
    internal var themeFactory: (suspend (key: String, siluet: Siluet) -> SiluetTheme)? = null
    internal var localeResolver: (suspend (call: ApplicationCall, theme: SiluetTheme) -> Locale?)? = null
    internal var zoneIdResolver: (suspend (call: ApplicationCall) -> ZoneId?)? = null
    internal var contextBuilder: (RenderContext.Builder.(call: ApplicationCall) -> Unit)? = null

    /**
     * Resolves the theme key of a call, e.g. the tenant from the host name. It runs once per call; `null` responds
     * with 404.
     *
     * The key selects the theme, so take it from data you trust (your own lookup of the host or the session), not
     * from a raw header or parameter that a client can set to any value. Use together with [themeFactory].
     */
    fun themeKey(block: suspend (call: ApplicationCall) -> String?) {
        themeKeyResolver = block
    }

    /**
     * Creates the theme of a key the first time a call needs it. Concurrent calls with the same key wait for one
     * theme; a factory that throws is not kept, so the next call tries again. Use together with [themeKey].
     */
    fun themeFactory(block: suspend (key: String, siluet: Siluet) -> SiluetTheme) {
        themeFactory = block
    }

    /**
     * Resolves the locale of a call; `null` uses the default locale of the theme.
     *
     * By default [acceptLanguageLocale]: the best match of the `Accept-Language` header among the locales of the
     * theme. Call it as a fallback in your own resolver.
     */
    fun localeResolver(block: suspend (call: ApplicationCall, theme: SiluetTheme) -> Locale?) {
        localeResolver = block
    }

    /**
     * Resolves the time zone of a call, e.g. from the user's settings; `null` keeps the default time zone of
     * [RenderContext].
     */
    fun zoneIdResolver(block: suspend (call: ApplicationCall) -> ZoneId?) {
        zoneIdResolver = block
    }

    /**
     * Sets render options for every call, e.g. render-level global objects from the session, or a `pagination` that
     * replaces the default one, which reads page numbers from the query parameters of the call.
     *
     * It runs after [localeResolver] and [zoneIdResolver] and before the `contextBuilder` of
     * [respondSiluet] or [SiluetContent], so a single call can still change what it set. A global object
     * registered both here and in the call fails the render.
     */
    fun contextBuilder(block: RenderContext.Builder.(call: ApplicationCall) -> Unit) {
        contextBuilder = block
    }
}
