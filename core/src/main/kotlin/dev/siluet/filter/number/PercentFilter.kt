package dev.siluet.filter.number

import dev.siluet.filter.Filter
import dev.siluet.render.RenderContext
import java.text.NumberFormat

internal class PercentFilter : Filter {
    override fun apply(
        value: Any?,
        args: List<Any?>,
        namedArgs: Map<String, Any?>,
        renderContext: RenderContext
    ): Any? {
        if(value == null) {
            return ""
        }
        if(value !is Number) {
            throw IllegalArgumentException("expects a Number value, but received ${value::class.simpleName}")
        }

        val format = NumberFormat.getPercentInstance(renderContext.locale)
        NumberOptions.apply(format, namedArgs)
        return format.format(value)
    }
}