package dev.siluet.money.filter

import dev.siluet.declaration.Args
import dev.siluet.declaration.type
import dev.siluet.filter.SiluetFilter
import dev.siluet.money.Money
import dev.siluet.render.RenderContext
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.NumberFormat
import java.util.Locale

internal class MoneyFilter(
    private val roundingMode: RoundingMode,
) : SiluetFilter<Money>(type<Money>()) {
    private val display = named<MoneyDisplay>("display", MoneyDisplay.SYMBOL)
    private val hideZeroDecimals = named<Boolean>("hideZeroDecimals", false)
    private val accounting = named<Boolean>("accounting", false)

    override fun apply(
        value: Money,
        args: Args,
        renderContext: RenderContext
    ): Any? {
         val digits = value.currency.defaultFractionDigits.takeIf { it >= 0 }
            ?: value.amount.scale().coerceAtLeast(0)

        val rounded = value.amount.setScale(digits, roundingMode)
        val shownDigits = if (args[hideZeroDecimals] && rounded.stripTrailingZeros().scale() <= 0) {
            0
        } else {
            digits
        }

        val locale = if (args[accounting]) {
            Locale.Builder()
                .setLocale(renderContext.locale)
                .setUnicodeLocaleKeyword("cf", "account")
                .build()
        } else {
            renderContext.locale
        }

        val format = NumberFormat.getCurrencyInstance(locale) as DecimalFormat
        format.currency = value.currency
        format.minimumFractionDigits = shownDigits
        format.maximumFractionDigits = shownDigits
        format.roundingMode = roundingMode

        if(args[display] == MoneyDisplay.CODE) {
            format.decimalFormatSymbols = format.decimalFormatSymbols.apply {
                currencySymbol = value.currency.currencyCode
            }
        }

        return format.format(rounded)
    }
}
