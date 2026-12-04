package dev.siluet.money.filter

import dev.siluet.filter.Filter
import dev.siluet.money.Money
import dev.siluet.render.RenderContext
import java.util.Currency

internal class CurrencySymbolFilter : Filter {
    override fun apply(
        value: Any?,
        args: List<Any?>,
        namedArgs: Map<String, Any?>,
        renderContext: RenderContext
    ): Any? {
        args.firstOrNull()?.let { throw IllegalArgumentException("unexpected positional argument '$it'") }

        if(value == null){
            return null
        }

        val currency = value as? Currency
            ?: renderContext.adapters.adapt<Money>(value)?.currency
            ?: throw IllegalArgumentException("expected a Currency or Money value, got ${value::class.simpleName}")

        return currency.getSymbol(renderContext.locale)
    }
}
