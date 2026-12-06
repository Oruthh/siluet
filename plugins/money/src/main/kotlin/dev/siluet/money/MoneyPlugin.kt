package dev.siluet.money

import dev.siluet.SiluetConfig
import dev.siluet.money.filter.CurrencySymbolFilter
import dev.siluet.money.filter.MoneyFilter
import dev.siluet.plugin.SiluetPlugin

/**
 * Official Siluet plugin that formats [Money] values with the `money` filter and prints currency symbols with the
 * `currencySymbol` filter.
 *
 * ```kotlin
 * val siluet = Siluet {
 *     install(MoneyPlugin)
 * }
 * ```
 *
 * ```html
 * {{ product.price | money }}                          <!-- pl-PL: 1 299,00 zł -->
 * {{ product.price | money(display = "code") }}        <!-- pl-PL: 1 299,00 PLN -->
 * {{ product.price | money(hideZeroDecimals = true) }} <!-- pl-PL: 1 299 zł -->
 * {{ refund | money(accounting = true) }}              <!-- en-US: ($1,299.50) -->
 * {{ cart.currency | currencySymbol }}                 <!-- pl-PL: zł -->
 * ```
 *
 * The filter formats with the currency conventions of the render locale and the number of decimals of the currency,
 * rounded with [MoneyConfig.roundingMode]. It reads a [Money] value, or any value with a value adapter to [Money]
 * (see [dev.siluet.SiluetConfig.adapter]); `null` prints nothing, and any other value fails the render. Its named
 * arguments are `display` (`"symbol"`, the default, or `"code"`), `hideZeroDecimals` (`false` by default), which
 * drops the decimals of amounts that are whole after rounding, and `accounting` (`false` by default), which shows
 * negative amounts in the accounting format of the locale, in most locales in parentheses.
 * Unknown, misspelled and positional arguments fail when the view is loaded, e.g.
 * `Filter 'money': unknown argument 'dispaly', did you mean 'display'?`.
 *
 * `currencySymbol` prints [java.util.Currency.getSymbol] in the render locale for a `Currency` or for the currency of
 * a [Money] value (also an adapted one), and takes no arguments.
 */
object MoneyPlugin : SiluetPlugin<MoneyConfig> {
    override fun install(builder: SiluetConfig, configure: MoneyConfig.() -> Unit) {
        val config = MoneyConfig().apply(configure)

        builder.filter("money", MoneyFilter(config.roundingMode))
        builder.filter("currencySymbol", CurrencySymbolFilter())
    }
}
