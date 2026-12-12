package dev.siluet.money

import dev.siluet.security.annotation.SiluetModel
import java.math.BigDecimal
import java.util.Currency

/**
 * An amount of money in a currency, formatted in templates by the `money` filter of [MoneyPlugin].
 *
 * Use it in view models wherever a template shows a price:
 * ```kotlin
 * @SiluetModel
 * data class ProductView(val name: String, val price: Money)
 *
 * ProductView("Mug", Money(BigDecimal("1299.00"), Currency.getInstance("PLN")))
 * ProductView("Mug", Money("1299.00", "PLN"))
 * ```
 *
 * `Money` is a template model itself, so templates can read [amount] and [currency] too, with or without
 * [MoneyPlugin] installed. It is printed only through the `money` filter: `{{ product.price }}` on its own fails the
 * render, like any other object.
 *
 * `Money` only carries the value for display: it does no arithmetic and no currency conversion. As a data class,
 * it compares [amount] with [BigDecimal.equals], which includes the scale, so `Money("1.0", "PLN")` and
 * `Money("1.00", "PLN")` are not equal; both are formatted the same.
 *
 * @property amount The amount, in major units of the currency (e.g. złoty, not grosze). Rounded to the decimals of
 * the currency only when formatted.
 * @property currency The currency of the amount.
 */
@SiluetModel
data class Money(
    val amount: BigDecimal,
    val currency: Currency
) {
    /**
     * Creates a value from a decimal string such as `"1299.00"`.
     *
     * @throws NumberFormatException if [amount] is not a valid decimal number; the decimal separator is always `.`.
     */
    constructor(amount: String, currency: Currency) : this(BigDecimal(amount), currency)

    /**
     * Creates a value from a decimal string such as `"1299.00"` and an ISO 4217 currency code such as `"PLN"`.
     *
     * @throws NumberFormatException if [amount] is not a valid decimal number; the decimal separator is always `.`.
     * @throws IllegalArgumentException if [currency] is not a supported ISO 4217 code; codes are upper case.
     */
    constructor(amount: String, currency: String) : this(BigDecimal(amount), Currency.getInstance(currency))
}
