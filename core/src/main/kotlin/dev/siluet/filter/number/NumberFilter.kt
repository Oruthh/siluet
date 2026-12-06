package dev.siluet.filter.number

import dev.siluet.declaration.Args
import dev.siluet.declaration.type
import dev.siluet.filter.SiluetFilter
import dev.siluet.render.RenderContext
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale

internal class NumberFilter : SiluetFilter<Number>(type<Number>()) {
    private val compact = named<NumberCompact?>("compact", default = null)
    private val minFractionDigits = named<Int?>("minFractionDigits", default = null)
    private val maxFractionDigits = named<Int?>("maxFractionDigits", default = null)
    private val roundingMode = named("roundingMode", RoundingMode.HALF_UP)

    override fun apply(value: Number, args: Args, renderContext: RenderContext): Any {
        val compact = args[compact]
        val format = when (compact) {
            null -> NumberFormat.getNumberInstance(renderContext.locale)
            NumberCompact.SHORT -> compactFormat(renderContext.locale, NumberFormat.Style.SHORT)
            NumberCompact.LONG -> compactFormat(renderContext.locale, NumberFormat.Style.LONG)
        }

        NumberOptions.apply(format, args[minFractionDigits], args[maxFractionDigits], args[roundingMode])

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