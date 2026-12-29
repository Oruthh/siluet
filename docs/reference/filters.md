# Built-in Filters

Filters in Siluet allow you to modify or format variables right before they are rendered in your templates. You apply a filter to a variable using the pipe symbol (`|`). Filters can also accept arguments.

Siluet comes with a set of default filters out of the box to handle common data transformations. Filters can be chained, e.g. <span v-pre>`{{ "store.welcome" | t | uppercase }}`</span>, used in parentheses wherever an expression is expected, e.g. <span v-pre>`{{ "cart.total" | t(total = (cart.total | number(maxFractionDigits = 2))) }}`</span> or `@if((user.role | lowercase) == "admin")` (see [Filters Inside Expressions](/reference/syntax#filters-inside-expressions)), and you can register your own (see [Custom Filters](/reference/extending#custom-filters)).

Built-in filters are declared like custom ones: unknown, misspelled, missing and surplus arguments fail when a view is loaded (`Filter 'truncate': missing argument 'length'`), arguments are converted to their declared types, `null` prints nothing unless the filter handles it (like `default`), and a value of an application type reaches a filter through [value adapters](/reference/extending#value-adapters) to the type it accepts. Their signatures are listed in `siluet.filters`.

---

## String Formatting

The text filters take a `String`; any other value fails, e.g. `Filter 'uppercase' failed: expected a String value, got Int`, unless an adapter turns it into a `String`. They follow the rules of the render locale. In Turkish and Azerbaijani, for example, `i` and `I` pair with the dotted `İ` and the dotless `ı`, so <span v-pre>`{{ "istanbul" | uppercase }}`</span> renders `İSTANBUL` for `tr` and `ISTANBUL` for `en`. For most languages the result is the same in every locale.

### `lowercase`
Converts all characters in the string to lowercase, using the casing rules of the render locale.
```html
<!-- If status is "ACTIVE" -->
<span class="badge">{{ status | lowercase }}</span>
<!-- Renders: <span class="badge">active</span> -->
```

### `uppercase`
Converts all characters in the string to uppercase, using the casing rules of the render locale.
```html
<!-- If alert is "warning" -->
<strong>{{ alert | uppercase }}</strong>
<!-- Renders: <strong>WARNING</strong> -->
```

### `capitalize`
Capitalizes the first letter of the string, leaving the rest unchanged. The letter gets its title case form for the render locale, which differs from the uppercase form for a few characters such as the digraph `ǆ` (`ǅungla`, not `Ǆungla`).
```html
<!-- If name is "jane" -->
<p>User: {{ name | capitalize }}</p>
<!-- Renders: <p>User: Jane</p> -->
```

### `truncate`
Truncates a string to a specified length. This is useful for product descriptions or article excerpts.
```html
<!-- If description is "This is a very long product description that needs shortening." -->
<p>{{ description | truncate(20) }}...</p>
<!-- Renders: <p>This is a very long ...</p> -->
```

The length is required and must be a whole number that is not negative. It counts characters as the reader sees them, not code units, so `truncate` never cuts an emoji or a letter in half. An emoji sequence such as 👩‍💻 or a flag such as 🇵🇱 counts as one character, and so does a letter with its accents or vowel signs written as separate marks (`é`, Vietnamese `ệ`, Hindi `कि`).

---

## Data Handling & Fallbacks

### `default`
Provides a fallback value when the variable is missing: `null`, undefined, or an empty string (`""`).
```html
<!-- If userName is null or "" -->
<p>Welcome, {{ userName | default("Guest") }}!</p>
<!-- Renders: <p>Welcome, Guest!</p> -->
```

Other values, including `0` and `false`, are treated as present and rendered as they are:
```html
<!-- If stock is 0 -->
<span>In stock: {{ stock | default("unknown") }}</span>
<!-- Renders: <span>In stock: 0</span> -->
```

The fallback value argument is required. Using the filter without it, e.g. <span v-pre>`{{ userName | default }}`</span>, fails when the view is loaded with `Filter 'default': missing argument 'fallback'`.

### `rawHTML`
By default, Siluet safely escapes all variables to prevent XSS (Cross-Site Scripting) attacks. If you trust the content and need to render raw HTML tags, use the `rawHTML` filter.
```html
<!-- If htmlContent is "<b>Bold text</b>" -->
<div>{{ htmlContent | rawHTML }}</div>
<!-- Renders: <div><b>Bold text</b></div> -->
```
> **Warning:** Only use `rawHTML` on trusted content. Never use it on direct, unsanitized user input. See [XSS Protection](/reference/xss#rawhtml).

`rawHTML` prints the same values as <span v-pre>`{{ }}`</span>, only without escaping: text, numbers and the other [printable values](/reference/security#printing-values). An object fails the render with `SiluetSecurityException` instead of printing its `toString()`.

`rawHTML` works on translations without parameters too: <span v-pre>`{{ "key" | t | rawHTML }}`</span> prints the translation without escaping. Use it only with locale files you fully trust. After `t` with parameters it fails when the view loads; use a [translation tag](./i18n.md#translation-tags) instead. See [Localization](./i18n.md#escaping).

In `<script>`, `<style>`, event handler and `style` attributes `rawHTML` turns off the [JavaScript and CSS encoding](/reference/syntax#printing-values-in-javascript-and-css) too, and prints the value as code. In URL attributes such as `href` it turns off the [scheme check and URL encoding](/reference/syntax#printing-values-in-urls). Use it there only for code and addresses you fully trust.

### `json`
Prints a value as a JavaScript/JSON literal. The result is safe in HTML content, in quoted attributes and in JavaScript code, so it can carry data to scripts:
```html
<!-- If store.locations is [{"lat": 52.2, "lng": 21.0}] -->
<div class="map" data-points="{{ store.locations | json }}"></div>
<!-- Renders: <div class="map" data-points="[{&quot;lat&quot;:52.2,&quot;lng&quot;:21.0}]"></div> -->
```

| Value | Printed as |
| :--- | :--- |
| Text, `SafeHTML`, `Char` | A string in double quotes. Quotes, `\`, `<`, `>`, `&`, `` ` ``, `$`, line breaks, other control characters, U+2028 and U+2029 are written as `\uXXXX`, so the string cannot end a `<script>`, an attribute or a template literal. |
| Numbers of `java.lang` and `java.math` | A number, e.g. `42`, `10.50`. `NaN` and infinity fail the render. |
| `Boolean` | `true` or `false` |
| `null` | `null` |
| A list, a set or another `Iterable`, an array | An array, e.g. `[1,"a"]` |
| `Map` | An object; keys are printed as strings, and a `null` key fails the render |
| Other [printable values](/reference/security#printing-values): enums, dates, `UUID`, `SiluetPrintable`… | Their text as a string |
| Anything else, such as a template model or a primitive array | Fails the render with `SiluetSecurityException` |

Whole numbers above 2<sup>53</sup> keep all their digits in the output, but JavaScript reads them with less precision; print such IDs as text.

In `<script>` and event handlers every print is already a JavaScript literal, so <span v-pre>`{{ cart | json }}`</span> and <span v-pre>`{{ cart }}`</span> print the same. Inside a JavaScript string and in CSS `json` fails when the view loads, because its quotes would end the string. See [Printing Values in JavaScript and CSS](/reference/syntax#printing-values-in-javascript-and-css).

### `url`
Checks the scheme of an address and encodes it like a print at the [start of a URL attribute](/reference/syntax#printing-values-in-urls). Use it where Siluet cannot tell that a value is an address: in `<script>`, in JSON and in attributes read by your JavaScript.
```html
<!-- If next is "javascript:alert(1)" -->
<script>location.href = "{{ next | url }}";</script>
<!-- Renders: <script>location.href = "about:invalid#siluet";</script> -->

<!-- If product.link is "/products/lamp desk" -->
<button data-href="{{ product.link | url }}">Open</button>
<!-- Renders: <button data-href="/products/lamp%20desk">Open</button> -->
```

Relative addresses and the [allowed schemes](/reference/syntax#allowed-schemes) are printed; any other scheme becomes `about:invalid#siluet`, or fails the render in [strict mode](/guide/getting-started#strict-mode). The result is text, so the place it is printed in still encodes it: in a JavaScript string it is escaped like any text.

In URL attributes the filter adds nothing, because Siluet already checks them. At the start of the URL its result is printed as it is; anywhere else in the URL it is encoded once more, e.g. <span v-pre>`href="/{{ next | url }}"`</span> with `/evil.example` prints `/%2Fevil.example`.

### `urlComponent`
Percent-encodes a value as one part of a URL, like JavaScript's `encodeURIComponent`: everything except `A-Z a-z 0-9 - . _ ~` is encoded, as UTF-8.
```html
<!-- If query is "lamp & desk" -->
<script>fetch("/api/search?q={{ query | urlComponent }}");</script>
<!-- Renders: <script>fetch("/api/search?q=lamp%20%26%20desk");</script> -->
```

URL attributes don't encode its result again, so <span v-pre>`href="/search?q={{ query | urlComponent }}"`</span> prints the same as <span v-pre>`href="/search?q={{ query }}"`</span>.

---

## Localization

### `t`
Translates a dot-notation key using the locale file of the current render (e.g. `locales/en.json` for `Locale.ENGLISH`). The key can be a string literal or any expression that evaluates to a string, and the filter works everywhere <span v-pre>`{{ }}`</span> does, including HTML attributes.
```html
<!-- If "store.actions.addToCart" is "Add to Cart" -->
<button title="{{ "store.actions.addToCart" | t }}">{{ "store.actions.addToCart" | t | uppercase }}</button>
<!-- Renders: <button title="Add to Cart">ADD TO CART</button> -->
```
Named arguments fill the `{name}` placeholders of the translation:
```html
<!-- If "cart.greeting" is "Hello {name}, you have {count} items" -->
<p>{{ "cart.greeting" | t(name = user.firstName, count = 1200) }}</p>
<!-- Renders (en): <p>Hello Ann, you have 1,200 items</p> -->
```
For a [plural translation](./i18n.md#plurals) the numeric argument chooses the form, e.g. `1 item` or `5 items`:
```html
<!-- If "cart.items" is { "$plural": "count", "$one": "{count} item", "$other": "{count} items" } -->
<p>{{ "cart.items" | t(count = cart.size) }}</p>
```
For a [select translation](./i18n.md#select) a text, enum or boolean argument chooses the form:
```html
<!-- If "order.status" is { "$select": "status", "$SHIPPED": "On its way", "$other": "Received" } -->
<p>{{ "order.status" | t(status = order.status) }}</p>
```
Like any printed value, the translation is HTML-escaped, parameter values included; a translation with [tags](./i18n.md#translation-tags) escapes itself and returns `SafeHTML`. If a key is missing from the locale file, the key itself is printed. A positional argument fails when the view is loaded. A key that is not a string, a key segment starting with `$`, a plural argument that is not a number or a select argument that is not text, an enum or a boolean fails the render with a `Filter 't'` error. See [Localization](./i18n.md#parameters) for parameters, plurals, selects, dictionaries and locale configuration.

---

## Date Formatting

### `date`
Formats standard Java date/time objects (like `LocalDateTime`, `LocalDate`, `ZonedDateTime`) into readable strings. It is context-aware and respects the `Locale` and `ZoneId` provided during engine rendering. Values of other date libraries work through [value adapters](#accepted-values).

The `date` filter accepts a format argument. You can use standard Java `DateTimeFormatter` patterns or one of the predefined aliases.

**1. Default Format**
If no argument is provided, the filter defaults to `yyyy-MM-dd HH:mm`. This format is the same for every locale.
```html
<!-- Renders: 2026-11-05 17:01 -->
<p>Generated at: {{ generatedAt | date }}</p>
```

**2. Predefined Styles**
Siluet provides built-in styles for common use cases. Except for `"iso"`, they follow the conventions of the render context's `Locale`, so the same template shows dates the way readers in each language expect.

| Style | `Locale.US` | Polish (`pl`) |
| :--- | :--- | :--- |
| `"short"` | `11/10/26` | `10.11.2026` |
| `"medium"` | `Nov 10, 2026` | `10 lis 2026` |
| `"long"` | `November 10, 2026` | `10 listopada 2026` |
| `"full"` | `Tuesday, November 10, 2026` | `wtorek, 10 listopada 2026` |
| `"shortDateTime"` | `11/10/26, 2:30 PM` | `10.11.2026, 14:30` |
| `"mediumDateTime"` | `Nov 10, 2026, 2:30:00 PM` | `10 lis 2026, 14:30:00` |
| `"longDateTime"` | `November 10, 2026, 2:30:00 PM CET` | `10 listopada 2026 14:30:00 CET` |
| `"fullDateTime"` | `Tuesday, November 10, 2026, 2:30:00 PM Central European Standard Time` | `wtorek, 10 listopada 2026 14:30:00 czas środkowoeuropejski standardowy` |
| `"iso"` | `2026-11-10T14:30:00+01:00` | `2026-11-10T14:30:00+01:00` |

*Examples for 10 November 2026, 14:30, rendered with `zoneId = ZoneId.of("Europe/Warsaw")`.*

The date styles (`short`, `medium`, `long`, `full`) render the date only. The `…DateTime` styles add the time, converted to the render context's `ZoneId`; `longDateTime` and `fullDateTime` also include the time zone name. All of them use Java's localized formats (`DateTimeFormatter.ofLocalizedDate` / `ofLocalizedDateTime`), so the exact output comes from the JDK's locale data and may differ slightly between Java versions. `"iso"` always renders a standard ISO-8601 string via `DateTimeFormatter.ISO_OFFSET_DATE_TIME`.

```html
<!-- Renders: 11/10/26 (Locale.US) or 10.11.2026 (pl) -->
<span>{{ orderDate | date("short") }}</span>

<!-- Renders: November 10, 2026 (Locale.US) or 10 listopada 2026 (pl) -->
<span>{{ orderDate | date("long") }}</span>

<!-- Renders: Nov 10, 2026, 2:30:00 PM (Locale.US) or 10 lis 2026, 14:30:00 (pl) -->
<span>{{ orderDate | date("mediumDateTime") }}</span>

<!-- Renders: 2026-11-10T14:30:00+01:00 -->
<time datetime="{{ orderDate | date("iso") }}"></time>
```

> **Note:** Before version 0.0.3, `"short"` always used the fixed `dd.MM.yyyy` pattern. To keep that output regardless of locale, use the custom pattern `date("dd.MM.yyyy")`.

**3. Custom Java Patterns**
You can pass any standard Java date-time pattern directly into the filter. Month and day names in the pattern are translated using the render context's locale.
```html
<!-- Renders: Thursday, November 5, 2026 -->
<p>{{ eventDate | date("EEEE, MMMM d, yyyy") }}</p>
```

#### Accepted Values

| Value | Read as |
| :--- | :--- |
| `ZonedDateTime`, `OffsetDateTime`, `Instant` | That moment, shown in the render context's `ZoneId` |
| `LocalDateTime` | That date and time in the render context's `ZoneId` |
| `LocalDate` | The start of that day |
| A number | Epoch seconds, or epoch milliseconds for values above `100000000000` |
| A string | ISO-8601: an instant (`2026-11-10T12:00:00Z`), a date-time or a date |
| `null` | Prints nothing |

Any other value, for example a `kotlinx.datetime.Instant`, is passed to the engine's [value adapters](/reference/extending#value-adapters). The filter asks them for `ZonedDateTime`, `OffsetDateTime`, `Instant`, `LocalDateTime`, `LocalDate` and `Number`, in that order, and formats the first result, so one adapter makes every style and pattern work for that type. A string in another format, such as `"10/11/2026"`, is [rejected](/reference/extending#rejected-values) by the filter and passed to the same adapters:

```kotlin
val siluet = Siluet {
    adapter<kotlinx.datetime.Instant, java.time.Instant> { it.toJavaInstant() }
}
```

Values from the table are always read directly; an adapter registered for them, e.g. from `Number`, is not used. A value of another type that no adapter can read fails the render with `Filter 'date' failed: expected a ZonedDateTime, OffsetDateTime, Instant, LocalDateTime, LocalDate, Number or String value, got Boolean`, and a string that neither the filter nor an adapter can read with `Filter 'date' failed: cannot read '10/11/2026' (String) as a date or time; …`. The pattern must be a string: `date(5)` fails with `pattern must be a String, got Int`.

## Number Formatting

The `number` and `percent` filters format numbers the way readers of the render locale expect: grouping, decimal separator and digits come from the JDK's locale data (`NumberFormat`).

| Value | `en` | Polish (`pl`) | Swiss German (`de-CH`) | Egyptian Arabic (`ar-EG`) |
| :--- | :--- | :--- | :--- | :--- |
| <span v-pre>`{{ 1234.5 \| number }}`</span> | `1,234.5` | `1 234,5` | `1’234.5` | `١٬٢٣٤٫٥` |
| <span v-pre>`{{ 0.25 \| percent }}`</span> | `25%` | `25%` | `25%` | `٢٥٪؜` |

Polish groups digits with a no-break space (U+00A0), so a number never wraps onto two lines. Locales whose groups are not all three digits long, such as Indian `1,23,456`, are grouped by three (`123,456`), because the JDK's `NumberFormat` supports only one group size.

Both filters accept any `Number`: `Int`, `Long`, `Double`, `BigDecimal`, `BigInteger` and others. `BigDecimal` and `BigInteger` are formatted exactly, without going through `Double`. `null` prints nothing, and any other value fails the render, e.g. `Filter 'number' failed: expected a Number value, got String`, unless an adapter turns it into a `Number`. Strings are not parsed, because `"1,5"` means different numbers in different locales.

### `number`

Formats a number with up to three fraction digits:

```html
<!-- Renders: 1,234.568 (en) or 1 234,568 (pl) -->
<span>{{ 1234.5678 | number }}</span>
```

Options are passed as [named arguments](/reference/syntax#filters):

| Option | Value | Default |
| :--- | :--- | :--- |
| `minFractionDigits` | Minimum number of fraction digits, `0` to `20`; missing digits are filled with zeros | `0` |
| `maxFractionDigits` | Maximum number of fraction digits, `0` to `20`; the rest is rounded | `3` (`1` with `compact`) |
| `roundingMode` | `"halfUp"`, `"halfEven"`, `"halfDown"`, `"up"`, `"down"`, `"ceiling"`, `"floor"` or `"unnecessary"` (fails when the value needs rounding) | `"halfUp"` |
| `compact` | `"short"` or `"long"` for a shortened form | none |

```html
<!-- Prices with exactly two fraction digits. Renders: 1,234.50 (en) or 1 234,50 (pl) -->
<span>{{ product.price | number(minFractionDigits = 2, maxFractionDigits = 2) }}</span>

<!-- Whole numbers. Renders: 3 for 2.5 -->
<span>{{ rating | number(maxFractionDigits = 0) }}</span>
```

Setting only `minFractionDigits` raises the maximum when needed, so `number(minFractionDigits = 4)` renders `1.5000` for `1.5`.

**Rounding.** Values are rounded half up: `2.5` becomes `3` and `2.4` becomes `2`. Use `roundingMode` for other rules, e.g. `"halfEven"` (banker's rounding, `2.5` becomes `2`) or `"floor"` (always down). A `Double` is rounded by its exact binary value: `1.005` is stored as `1.00499…`, so `number(maxFractionDigits = 2)` renders `1`. Pass amounts as `BigDecimal` to round them as written; `BigDecimal("1.005")` renders `1.01`.

**Compact numbers.** `compact = "short"` or `"long"` shortens large numbers with the locale's words and abbreviations, keeping one fraction digit by default:

| Value | `"short"`, `en` | `"long"`, `en` | `"short"`, `pl` | `"long"`, `pl` |
| :--- | :--- | :--- | :--- | :--- |
| `999` | `999` | `999` | `999` | `999` |
| `1234` | `1.2K` | `1.2 thousand` | `1,2 tys.` | `1,2 tysiąca` |
| `1200000` | `1.2M` | `1.2 million` | `1,2 mln` | `1,2 miliona` |

```html
<!-- Renders: 1.2K followers (en) -->
<span>{{ followers | number(compact = "short") }} followers</span>

<!-- Renders: 1K for 1234 -->
<span>{{ followers | number(compact = "short", maxFractionDigits = 0) }}</span>
```

### `percent`

Multiplies the number by 100 and adds the locale's percent sign, with no fraction digits by default. It takes the same `minFractionDigits`, `maxFractionDigits` and `roundingMode` options as `number`.

```html
<!-- Renders: 25% -->
<span>{{ 0.25 | percent }}</span>

<!-- Renders: 12.3% (en) or 12,3% (pl) -->
<span>{{ conversionRate | percent(minFractionDigits = 1, maxFractionDigits = 1) }}</span>
```

### Invalid Options

An option with a wrong value fails the render with an error pointing at the filter:

| Problem | Message |
| :--- | :--- |
| Non-whole digit count | `maxFractionDigits must be a whole number, got '2.5'` |
| Digit count outside `0` to `20` | `maxFractionDigits must be between 0 and 20, got '-1'` |
| Minimum above maximum | `minFractionDigits (3) must not be greater than maxFractionDigits (2)` |
| Unknown `compact` value | `compact must be "short" or "long", got 'tiny'` |
| Unknown `roundingMode` value | `roundingMode must be "up", "down", …, "halfEven" or "unnecessary", got 'nearest'` |

The limit of 20 fraction digits covers every currency and unit and the precision of a `Double`; a larger count, e.g. `number(minFractionDigits = 300000000)`, would make one expression print hundreds of megabytes.

A misspelled option fails when the view is loaded, with a hint: `Filter 'number': unknown argument 'maxFractionDigit', did you mean 'maxFractionDigits'?`.
