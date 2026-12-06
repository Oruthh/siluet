package dev.siluet.filter.number

import dev.siluet.declaration.Args
import dev.siluet.declaration.type
import dev.siluet.filter.SiluetFilter
import dev.siluet.render.RenderContext
import java.math.RoundingMode
import java.text.NumberFormat

internal class PercentFilter : SiluetFilter<Number>(type<Number>()) {
    private val minFractionDigits = named<Int?>("minFractionDigits", default = null)
    private val maxFractionDigits = named<Int?>("maxFractionDigits", default = null)
    private val roundingMode = named("roundingMode", RoundingMode.HALF_UP)

    override fun apply(value: Number, args: Args, renderContext: RenderContext): Any {
        val format = NumberFormat.getPercentInstance(renderContext.locale)
        NumberOptions.apply(format, args[minFractionDigits], args[maxFractionDigits], args[roundingMode])
        return format.format(value)
    }
}