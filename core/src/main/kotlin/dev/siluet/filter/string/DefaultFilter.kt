package dev.siluet.filter.string

import dev.siluet.filter.Filter
import dev.siluet.render.RenderContext

internal class DefaultFilter: Filter {
    override fun apply(value: Any?, args: List<Any?>, namedArgs: Map<String, Any?>, renderContext: RenderContext): Any? {
        if (args.isEmpty()) {
            throw IllegalArgumentException("requires a fallback argument, e.g. default(\"guest\")")
        }

        if(value == null || (value is CharSequence && value.isEmpty())) {
            return args[0]
        }
        return value
    }
}