package dev.siluet.ktor

import dev.siluet.Siluet
import dev.siluet.exception.SiluetException
import dev.siluet.pagination.QueryPaginationRequest
import dev.siluet.render.RenderContext
import dev.siluet.theme.SiluetTheme
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.withCharset
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.createApplicationPlugin
import io.ktor.server.plugins.NotFoundException
import io.ktor.server.response.respond
import io.ktor.util.AttributeKey
import io.ktor.util.toMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.withContext
import java.util.Locale

internal val SiluetKtorKey = AttributeKey<SiluetKtorRuntime>("SiluetKtor")
private val CallThemeKey = AttributeKey<SiluetTheme>("SiluetKtor.theme")

internal val htmlContentType = ContentType.Text.Html.withCharset(Charsets.UTF_8)

/**
 * Ktor plugin that renders Siluet templates with [respondSiluet].
 *
 * It keeps the themes of the application in [siluetThemes] and finds the theme of every call: the single theme set
 * with [SiluetKtorConfig.theme], or the theme of the key returned by [SiluetKtorConfig.themeKey], created once by
 * [SiluetKtorConfig.themeFactory].
 *
 * ### Example:
 * ```kotlin
 * install(SiluetKtor) {
 *     engine = siluet
 *     theme = siluet.theme { assetLoader = ResourceSiluetAssetLoader("theme") }
 * }
 *
 * routing {
 *     get("/") { call.respondSiluet(HomePage(products)) }
 * }
 * ```
 *
 * @throws IllegalArgumentException When the application starts, if [SiluetKtorConfig.engine] is missing, if neither
 * or both of [SiluetKtorConfig.theme] and the pair [SiluetKtorConfig.themeKey] / [SiluetKtorConfig.themeFactory] are
 * set, if only one of the pair is set, or if [SiluetKtorConfig.maxThemes] is not positive.
 */
val SiluetKtor = createApplicationPlugin("SiluetKtor", ::SiluetKtorConfig) {
    val engine = requireNotNull(pluginConfig.engine) { "SiluetKtor: 'engine' is required." }
    val fixedTheme = pluginConfig.theme
    val keyResolver = pluginConfig.themeKeyResolver
    val themeFactory = pluginConfig.themeFactory
    val maxThemes = pluginConfig.maxThemes
    val dispatcher = pluginConfig.dispatcher

    require(maxThemes > 0) { "SiluetKtor: 'maxThemes' must be positive, was $maxThemes." }

    val resolveKey: suspend (ApplicationCall) -> String?
    val createTheme: suspend (String, Siluet) -> SiluetTheme

    if (fixedTheme != null) {
        require(keyResolver == null && themeFactory == null) {
            "SiluetKtor: set either 'theme' or 'themeKey' with 'themeFactory', not both."
        }
        resolveKey = { SiluetThemes.DEFAULT_THEME_KEY }
        createTheme = { _, _ -> fixedTheme }
    } else {
        require(keyResolver != null && themeFactory != null) {
            "SiluetKtor: set 'theme', or 'themeKey' together with 'themeFactory'."
        }
        resolveKey = keyResolver
        createTheme = themeFactory
    }

    val scope = CoroutineScope(
        application.coroutineContext + SupervisorJob(application.coroutineContext[Job]) + dispatcher
    )

    val localeResolver = pluginConfig.localeResolver
        ?: { call, theme -> call.acceptLanguageLocale(theme) }

    val zoneIdResolver = pluginConfig.zoneIdResolver
    val contextBuilder = pluginConfig.contextBuilder
    val developmentMode = pluginConfig.developmentMode
        ?: application.developmentMode

    application.attributes.put(
        SiluetKtorKey,
        SiluetKtorRuntime(
            themes = SiluetThemes(
                engine = engine,
                factory = createTheme,
                maxThemes = maxThemes,
                scope = scope,
            ),
            themeKey = resolveKey,
            dispatcher = dispatcher,
            localeResolver = localeResolver,
            zoneIdResolver = zoneIdResolver,
            contextBuilder = contextBuilder,
            developmentMode = developmentMode,
        )
    )

    onCallRespond { call ->
        transformBody { body ->
            if (body !is SiluetContent) {
                return@transformBody body
            }
            try {
                TextContent(call.renderSiluet(body), htmlContentType)
            } catch (e: SiluetException) {
                if (!developmentMode) {
                    throw e
                }
                TextContent(errorPage(e), htmlContentType, HttpStatusCode.InternalServerError)
            }
        }
    }
}

/**
 * The themes kept by [SiluetKtor]: read a theme, clear its caches or drop it, e.g. after a tenant edited its theme.
 *
 * @throws IllegalStateException If [SiluetKtor] is not installed.
 */
val Application.siluetThemes: SiluetThemes
    get() = attributes[SiluetKtorKey].themes

/**
 * The theme of this call.
 *
 * The key is resolved with [SiluetKtorConfig.themeKey] once per call, and the theme is taken from [siluetThemes] or
 * created with [SiluetKtorConfig.themeFactory]. Later calls of this function, e.g. in a `StatusPages` handler that
 * renders an error page, return the same theme.
 *
 * @throws NotFoundException If the theme key of the call is `null`.
 * @throws IllegalStateException If [SiluetKtor] is not installed.
 */
suspend fun ApplicationCall.siluetTheme(): SiluetTheme {
    attributes.getOrNull(CallThemeKey)?.let {
        return it
    }

    val runtime = application.attributes[SiluetKtorKey]
    val key = runtime.themeKey(this)
        ?: throw NotFoundException()
    val theme = runtime.themes.getOrCreate(key)

    attributes.put(CallThemeKey, theme)
    return theme
}

/**
 * Renders the page registered for the class of [model] with [dev.siluet.SiluetConfig.page] in the theme of this
 * call, and responds with it as `text/html; charset=utf-8`.
 *
 * Rendering runs on [SiluetKtorConfig.dispatcher]. Rendering errors are thrown, so they can be handled with
 * `StatusPages`; in [development mode][SiluetKtorConfig.developmentMode] a
 * [dev.siluet.exception.SiluetException] responds with an error page and status 500 instead.
 *
 * @param model The model of the page; its class selects the template.
 * @param status The status of the response, e.g. [HttpStatusCode.NotFound] for an error page.
 * @param contextBuilder Render options of this call, e.g. `locale` or render-level global objects.
 * @throws IllegalArgumentException If no page is registered for the class of [model].
 */
suspend fun ApplicationCall.respondSiluet(
    model: Any,
    status: HttpStatusCode = HttpStatusCode.OK,
    contextBuilder: RenderContext.Builder.() -> Unit = {},
) {
    respond(status, SiluetContent(model, contextBuilder))
}

/**
 * Renders [template] with [model] in the theme of this call, and responds with it as `text/html; charset=utf-8`.
 *
 * Rendering runs on [SiluetKtorConfig.dispatcher]. Rendering errors are thrown, so they can be handled with
 * `StatusPages`; in [development mode][SiluetKtorConfig.developmentMode] a
 * [dev.siluet.exception.SiluetException] responds with an error page and status 500 instead.
 *
 * @param template The name of the template, e.g. `"home"` for `templates/home.json`.
 * @param model The model of the template.
 * @param status The status of the response, e.g. [HttpStatusCode.NotFound] for an error page.
 * @param contextBuilder Render options of this call, e.g. `locale` or render-level global objects.
 */
suspend fun ApplicationCall.respondSiluet(
    template: String,
    model: Any,
    status: HttpStatusCode = HttpStatusCode.OK,
    contextBuilder: RenderContext.Builder.() -> Unit = {},
) {
    respond(status, SiluetContent(template, model, contextBuilder))
}

internal suspend fun ApplicationCall.renderSiluet(content: SiluetContent): String {
    val call = this
    val runtime = application.attributes[SiluetKtorKey]
    val theme = siluetTheme()

    val locale = runtime.localeResolver(call, theme)
    val zoneId = runtime.zoneIdResolver?.invoke(call)

    val builder: RenderContext.Builder.() -> Unit = {
        if (locale != null) {
            this.locale = locale
        }
        if (zoneId != null) {
            this.zoneId = zoneId
        }
        pagination = QueryPaginationRequest(call.request.queryParameters.toMap())
        runtime.contextBuilder?.invoke(this, call)
        content.contextBuilder(this)
    }

    if (runtime.developmentMode) {
        theme.clearCache()
    }

    return withContext(runtime.dispatcher) {
        val template = content.template
        if (template == null) {
            theme.render(content.model, builder)
        } else {
            theme.render(template, content.model, builder)
        }
    }
}

/**
 * The best match of the `Accept-Language` header of this call among the locales of [theme], with quality
 * weights and language fallback (`pl-PL` matches `pl`), or `null` if there is no header, no match or the
 * header is malformed.
 *
 * This is the default [SiluetKtorConfig.localeResolver]; call it as a fallback in your own.
 *
 * ### Example:
 * ```kotlin
 * localeResolver { call, theme ->
 *     call.sessions.get<UserSession>()?.language?.let(Locale::forLanguageTag)
 *         ?: call.acceptLanguageLocale(theme)
 * }
 * ```
 */
fun ApplicationCall.acceptLanguageLocale(theme: SiluetTheme): Locale? {
    val header = request.headers[HttpHeaders.AcceptLanguage] ?: return null
    return try {
        Locale.lookup(Locale.LanguageRange.parse(header), theme.availableLocales())
    } catch (_: IllegalArgumentException) {
        null
    }
}

private fun errorPage(error: SiluetException): String {
    return """
        <!DOCTYPE html>
        <html>
            <head><meta charset="utf-8"><title>Siluet error</title></head>
            <body>
                <h1>Siluet error</h1>
                <pre>${escapeHtml(error.message.orEmpty())}</pre>
            </body>
        </html>
    """.trimIndent()
}

private fun escapeHtml(text: String): String = buildString(text.length) {
    for (char in text) {
        when (char) {
            '&' -> append("&amp;")
            '<' -> append("&lt;")
            '>' -> append("&gt;")
            else -> append(char)
        }
    }
}
