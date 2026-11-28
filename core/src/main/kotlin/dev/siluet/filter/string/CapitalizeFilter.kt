package dev.siluet.filter.string

import dev.siluet.filter.Filter
import dev.siluet.render.RenderContext

internal class CapitalizeFilter : Filter {
    override fun apply(value: Any?, args: List<Any?>, namedArgs: Map<String, Any?>, renderContext: RenderContext): Any {
        if(value is String) {
            return value.replaceFirstChar {
                it.titlecase(renderContext.locale)
            }
        }
        throw IllegalArgumentException(
            "expects a String value, but received ${value?.let { it::class.simpleName } ?: "null"}"
        )
    }
}