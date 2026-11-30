package dev.siluet.filter.number

import dev.siluet.filter.Filter
import dev.siluet.render.RenderContext
import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Locale

internal class NumberFilter: Filter {
    override fun apply(
        value: Any?,
        args: List<Any?>,
        namedArgs: Map<String, Any?>,
        renderContext: RenderContext
    ): Any {
        if(value == null) {
            return ""
        }
        if(value !is Number) {
            throw IllegalArgumentException("expects a Number value, but received ${value::class.simpleName}")
        }

        val compact = namedArgs["compact"]
        val format = when(compact) {
            null -> NumberFormat.getNumberInstance(renderContext.locale)
            "short" -> compactFormat(renderContext.locale, NumberFormat.Style.SHORT)
            "long" -> compactFormat(renderContext.locale, NumberFormat.Style.LONG)
            else -> throw IllegalArgumentException("compact must be \"short\" or \"long\", but was ${NumberOptions.describe(compact)}")
        }

        NumberOptions.apply(format, namedArgs)

        val input = if (compact != null && value is BigDecimal) {
            value.toDouble()
        } else {
            value
        }

        return format.format(input)
    }

    private fun compactFormat(locale: Locale, style: NumberFormat.Style): NumberFormat {
        return NumberFormat.getCompactNumberInstance(locale, style).apply {
            maximumFractionDigits = 1
        }
    }
}