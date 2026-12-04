# Module siluet-money

Money formatting plugin for [Siluet](https://siluet.dev/).

Installs two filters: `money`, which formats a `Money` value (an amount and a currency) with the currency conventions
of the render locale, and `currencySymbol`, which prints the symbol of a currency.

```kotlin
val siluet = Siluet {
    install(MoneyPlugin)
}
```

```html
{{ order.total | money }}                          <!-- 1 299,00 zł -->
{{ order.total | money(display = "code") }}        <!-- 1 299,00 PLN -->
{{ order.total | money(hideZeroDecimals = true) }} <!-- 1 299 zł -->
{{ refund | money(accounting = true) }}            <!-- (1 299,50 zł) -->
{{ order.total | currencySymbol }}                 <!-- zł -->
```

Full documentation: [siluet.dev/plugins/money](https://siluet.dev/plugins/money.html).
