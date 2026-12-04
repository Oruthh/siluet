package dev.siluet.money.filter

import dev.siluet.filter.Filter
import dev.siluet.money.Money
import dev.siluet.render.RenderContext
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.NumberFormat
import java.util.Locale

internal class MoneyFilter(
    private val roundingMode: RoundingMode,
) : Filter {
    override fun apply(
        value: Any?,
        args: List<Any?>,
        namedArgs: Map<String, Any?>,
        renderContext: RenderContext
    ): Any? {
        args.firstOrNull()?.let {
            throw IllegalArgumentException("unexpected positional argument '$it'")
        }
        val display = namedArgs["display"]?.let(MoneyDisplay::fromArgument) ?: MoneyDisplay.SYMBOL
        val hideZeroDecimals = namedArgs.booleanArgument("hideZeroDecimals", default = false)
        val accounting = namedArgs.booleanArgument("accounting", false)

        if(value == null){
            return null
        }

        val money = renderContext.adapters.adapt<Money>(value)
            ?: throw IllegalArgumentException("expected a Money value, got ${value::class.simpleName}")

        val digits = money.currency.defaultFractionDigits.takeIf { it >= 0 }
            ?: money.amount.scale().coerceAtLeast(0)

        val rounded = money.amount.setScale(digits, roundingMode)
        val shownDigits = if (hideZeroDecimals && rounded.stripTrailingZeros().scale() <= 0) {
            0
        } else {
            digits
        }

        val locale = if (accounting) {
            Locale.Builder()
                .setLocale(renderContext.locale)
                .setUnicodeLocaleKeyword("cf", "account")
                .build()
        } else {
            renderContext.locale
        }

        val format = NumberFormat.getCurrencyInstance(locale) as DecimalFormat
        format.currency = money.currency
        format.minimumFractionDigits = shownDigits
        format.maximumFractionDigits = shownDigits
        format.roundingMode = roundingMode

        if(display == MoneyDisplay.CODE) {
            format.decimalFormatSymbols = format.decimalFormatSymbols.apply {
                currencySymbol = money.currency.currencyCode
            }
        }

        return format.format(rounded)
    }

    private fun Map<String, Any?>.booleanArgument(name: String, default: Boolean): Boolean {
        return when (val raw = this[name]) {
            null -> default
            is Boolean -> raw
            else -> throw IllegalArgumentException("$name must be true or false, got '$raw'")
        }
    }
}
