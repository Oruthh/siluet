package dev.siluet.money

import java.math.RoundingMode

/**
 * Configuration of [MoneyPlugin], set in its `install` block:
 * ```kotlin
 * install(MoneyPlugin) {
 *     roundingMode = RoundingMode.HALF_EVEN
 * }
 * ```
 */
class MoneyConfig {
    /**
     * How amounts are rounded to the number of decimals of their currency, e.g. two for PLN and none for JPY.
     * `hideZeroDecimals` looks at the rounded amount. With [RoundingMode.UNNECESSARY], an amount that needs rounding
     * fails the render. Defaults to [RoundingMode.HALF_UP].
     */
    var roundingMode: RoundingMode = RoundingMode.HALF_UP
}
