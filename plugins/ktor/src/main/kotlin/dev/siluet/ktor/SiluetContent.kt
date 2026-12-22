package dev.siluet.ktor

import dev.siluet.render.RenderContext

/**
 * A Siluet page to respond with: `call.respond(SiluetContent(...))` renders it like [respondSiluet], with the
 * status given to `respond`, in the theme of the call, as `text/html; charset=utf-8`.
 *
 * ### Example:
 * ```kotlin
 * call.respond(HttpStatusCode.NotFound, SiluetContent("notFound", NotFoundModel(path)))
 * ```
 */
class SiluetContent {
    internal val template: String?
    internal val model: Any
    internal val contextBuilder: RenderContext.Builder.() -> Unit

    /**
     * Renders [template] with [model].
     *
     * @param template The name of the template, e.g. `"home"` for `templates/home.json`.
     * @param model The model of the template.
     * @param contextBuilder Render options of this call, e.g. `locale` or render-level global objects.
     */
    constructor(template: String, model: Any, contextBuilder: RenderContext.Builder.() -> Unit = {}) {
        this.template = template
        this.model = model
        this.contextBuilder = contextBuilder
    }

    /**
     * Renders the page registered for the class of [model] with [dev.siluet.SiluetConfig.page].
     *
     * @param model The model of the page; its class selects the template.
     * @param contextBuilder Render options of this call, e.g. `locale` or render-level global objects.
     */
    constructor(model: Any, contextBuilder: RenderContext.Builder.() -> Unit = {}) {
        this.template = null
        this.model = model
        this.contextBuilder = contextBuilder
    }
}
