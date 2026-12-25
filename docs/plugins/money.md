# Money

The Money plugin adds two filters: `money`, which formats an amount of money with the currency conventions of the reader's locale (symbol and its position, grouping, decimal separator and the number of decimals of the currency), and `currencySymbol`, which prints just the symbol of a currency.

```html
<p class="price">{{ product.price | money }}</p>
<!-- pl-PL: 1 299,00 zł    en-US: PLN1,299.00    de-DE (EUR): 1.299,00 € -->
```

## Installation

The plugin is a separate artifact, `siluet-money`, released together with `siluet-core` under the same version. Import `siluet-bom` to keep all Siluet modules on one version:

```kotlin
// build.gradle.kts
dependencies {
    implementation(platform("dev.siluet:siluet-bom:0.0.10"))
    implementation("dev.siluet:siluet-core")
    implementation("dev.siluet:siluet-money")
}
```

```xml
<dependencyManagement>
    <dependencies>
        <dependency>
            <groupId>dev.siluet</groupId>
            <artifactId>siluet-bom</artifactId>
            <version>0.0.10</version>
            <type>pom</type>
            <scope>import</scope>
        </dependency>
    </dependencies>
</dependencyManagement>

<dependencies>
    <dependency>
        <groupId>dev.siluet</groupId>
        <artifactId>siluet-money</artifactId>
    </dependency>
</dependencies>
```

Install the plugin in the engine configuration:

```kotlin
val siluet = Siluet {
    install(MoneyPlugin)
}
```

## The `Money` Value

The filter formats a `Money` value: an amount and a currency. Put it into your view models wherever a template shows a price:

```kotlin
@SiluetModel
data class ProductView(val name: String, val price: Money)

val product = ProductView("Mug", Money(BigDecimal("1299.00"), Currency.getInstance("PLN")))

// or, from strings
val total = Money("1299.00", "PLN")
```

The amount is a `BigDecimal`, so `1299.005` is really `1299.005`, not the nearest binary fraction. A plain number, a string or any other value fails the render with `Filter 'money' failed: expected a Money value, got Int`: the filter never guesses the currency.

`null` prints nothing, like in the other filters.

A `Money` value is printed only through the filter. <span v-pre>`{{ product.price }}`</span> on its own fails the render with a `SiluetSecurityException` that suggests the `money` filter, like any other object that is not [meant to be printed](/reference/security#printing-values).

`Money` is a [template model](/reference/security), so templates can also read its properties, e.g. <span v-pre>`{{ product.price.amount }}`</span> or <span v-pre>`{{ product.price.currency.currencyCode }}`</span>, with or without the plugin installed.

### Your Own Price Type

If your models already have their own type for money, register a [value adapter](/reference/extending#value-adapters) instead of converting every value:

```kotlin
val siluet = Siluet {
    install(MoneyPlugin)
    adapter<Price, Money> { Money(BigDecimal.valueOf(it.cents, 2), Currency.getInstance(it.currencyCode)) }
}
```

## Formatting

The output follows the render context's `Locale`, not the currency: the same `Money` is shown differently to readers in different languages.

| `Money` | `pl-PL` | `en-US` | `de-DE` |
| :--- | :--- | :--- | :--- |
| `1299.005 PLN` | `1 299,01 zł` | `PLN1,299.01` | `1.299,01 PLN` |
| `-1299.5 PLN` | `-1 299,50 zł` | `-PLN1,299.50` | `-1.299,50 PLN` |
| `1299.005 EUR` | `1 299,01 €` | `€1,299.01` | `1.299,01 €` |
| `1299.5 JPY` | `1 300 JPY` | `¥1,300` | `1.300 ¥` |

- **Decimals** come from the currency: two for PLN, EUR and USD, none for JPY. The amount is rounded half up to that number; set a different [rounding mode](#configuration) if you need one.
- **Currencies without a fixed number of decimals**, such as gold (`XAU`), keep the scale of the amount.
- The spaces in the output are no-break spaces, so an amount never wraps onto two lines.

The formats come from the CLDR data of the JDK the application runs on and are used as they are, so details such as the space between a code and the amount may differ slightly between Java versions.

## Arguments

All arguments are named:

| Argument | Values | Default |
| :--- | :--- | :--- |
| `display` | `"symbol"` or `"code"` | `"symbol"` |
| `hideZeroDecimals` | `true` or `false` | `false` |
| `accounting` | `true` or `false` | `false` |

### `display`

`"code"` shows the ISO 4217 code instead of the symbol, which helps on pages that list several currencies:

```html
{{ price | money(display = "code") }}
<!-- pl-PL: 1 299,00 PLN -->
```

### `hideZeroDecimals`

Drops the decimals of amounts that are whole after rounding, and keeps them otherwise:

```html
{{ price | money(hideZeroDecimals = true) }}
<!-- 1299.00 PLN → 1 299 zł      1299.50 PLN → 1 299,50 zł      1299.004 PLN → 1 299 zł -->
```

### `accounting`

Shows negative amounts in the accounting format of the reader's locale, which in most locales puts them in parentheses. Positive amounts and zero don't change:

```html
{{ balance | money(accounting = true) }}
<!-- en-US: ($1,299.50)    pl-PL: (1 299,50 zł)    de-DE: -1.299,50 € -->
```

The format comes from the locale's CLDR accounting pattern (the `cf-account` locale extension, added by the filter). Locales without one, such as German, keep the minus sign.

Arguments can be combined: <span v-pre>`{{ price | money(display = "code", hideZeroDecimals = true) }}`</span> renders `1 299 PLN`, and <span v-pre>`{{ refund | money(accounting = true, display = "code") }}`</span> renders `(USD1,299.50)` in `en-US`.

An unknown or misspelled argument, or a positional one, fails as soon as the view is loaded, even in a part of the page that isn't rendered:

```
Filter 'money': unknown argument 'dispaly', did you mean 'display'?
Filter 'money': too many arguments: expected at most 0, got 1
```

An unknown `display`, or a `hideZeroDecimals` or `accounting` that is not `true` or `false`, fails the render, even when the value is `null`:

```
Filter 'money' failed: display must be "symbol" or "code", got 'name'
```

## `currencySymbol`

Prints the symbol of a currency in the reader's locale, e.g. for a currency picker or a column header. It takes a `java.util.Currency`, or a `Money` value (also one reached through a value adapter), whose amount it ignores:

```html
<th>{{ "cart.total" | t }} ({{ cart.currency | currencySymbol }})</th>
<!-- pl-PL, PLN: Razem (zł)    en-US, PLN: Total (PLN)    en-US, USD: Total ($) -->
```

When the locale has no symbol of its own for a currency, the ISO code is printed. `null` prints nothing; a string such as `"PLN"`, a number or any other value fails the render with `Filter 'currencySymbol' failed: expected a Currency or Money value, got String`. The filter takes no arguments; giving one fails when the view is loaded.

## Configuration

```kotlin
val siluet = Siluet {
    install(MoneyPlugin) {
        roundingMode = RoundingMode.HALF_EVEN
    }
}
```

| Option | Description | Default |
| :--- | :--- | :--- |
| `roundingMode` | How amounts are rounded to the decimals of their currency. `hideZeroDecimals` looks at the rounded amount. With `RoundingMode.UNNECESSARY`, an amount that needs rounding fails the render. | `HALF_UP` |
