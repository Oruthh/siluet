package dev.siluet.filter.string

import dev.siluet.declaration.Args
import dev.siluet.declaration.type
import dev.siluet.filter.SiluetFilter
import dev.siluet.render.RenderContext

internal class DefaultFilter : SiluetFilter<Any?>(type<Any?>()) {
    private val fallback = positional<Any?>("fallback")

    override fun apply(value: Any?, args: Args, renderContext: RenderContext): Any? {
        if (value == null || (value is CharSequence && value.isEmpty())) {
            return args[fallback]
        }
        return value
    }
}