package dev.siluet.money.filter

import dev.siluet.declaration.Args
import dev.siluet.declaration.type
import dev.siluet.filter.SiluetFilter
import dev.siluet.money.Money
import dev.siluet.render.RenderContext
import java.util.Currency

internal class CurrencySymbolFilter : SiluetFilter<Any>(
    type<Currency>(),
    type<Money>()
) {
    override fun apply(
        value: Any,
        args: Args,
        renderContext: RenderContext
    ): Any? {
        val currency = when (value) {
            is Currency -> value
            is Money -> value.currency
            else -> error("unreachable")
        }
        return currency.getSymbol(renderContext.locale)
    }
}
