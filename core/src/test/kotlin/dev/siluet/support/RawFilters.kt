package dev.siluet.support

import dev.siluet.declaration.Args
import dev.siluet.declaration.type
import dev.siluet.filter.DeclaredFilter
import dev.siluet.filter.SiluetFilter
import dev.siluet.render.RenderContext

private object NotGiven

/**
 * Declared filter that receives the value (also `null`), up to four positional arguments and any named arguments as
 * they come from the template, for tests of the parser and the renderer that need to see what a call passes.
 */
internal fun rawFilter(
    body: (value: Any?, args: List<Any?>, namedArgs: Map<String, Any?>, renderContext: RenderContext) -> Any?,
): SiluetFilter<Any?> = object : SiluetFilter<Any?>(type<Any?>()) {
    private val positional = (0 until 4).map { positional<Any?>("arg$it", default = NotGiven) }
    private val named = namedRest<Any?>("named")

    override fun apply(value: Any?, args: Args, renderContext: RenderContext): Any? =
        body(value, positional.map { args[it] }.filter { it !== NotGiven }, args[named], renderContext)
}

/** Wraps filters for a renderer or a test theme built without the `Siluet { }` engine. */
internal fun Map<String, SiluetFilter<*>>.declared(): Map<String, DeclaredFilter> =
    mapValues { DeclaredFilter(it.key, it.value, null) }
