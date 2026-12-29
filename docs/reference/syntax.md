# Template Syntax

Siluet views (layouts, sections and components) are plain HTML files with two additions: **print expressions** in double curly braces and **directives** that start with `@`. Everything else is copied to the output as it is, so inline CSS, JavaScript and JSON-LD work without any changes.

```html
<section class="hero">
    <h1>{{ section.properties.title }}</h1>

    @if(products) {
        @for(product in products) {
            @component("productCard", item = product)
        }
    } @else {
        <p>{{ "catalog.empty" | t }}</p>
    }
</section>
```

---

## Print Expressions

<span v-pre>`{{ expression }}`</span> evaluates the expression and prints the result.

```html
<h1>{{ storeName }}</h1>
<p>{{ product.name }} costs {{ product.price }}</p>
```

Every printed value is **HTML-escaped**: `<`, `>`, `&`, `"` and `'` are rendered as text. A value can therefore never inject markup into the page, and it is safe to print inside quoted attribute values (see [Printing Values in Tags and Attributes](#printing-values-in-tags-and-attributes)). In `<script>`, `<style>`, event handler attributes (`on…`) and `style` attributes HTML escaping does not protect, so there a value is encoded for JavaScript or CSS instead (see [Printing Values in JavaScript and CSS](#printing-values-in-javascript-and-css)). To print trusted HTML, use the [`rawHTML`](/reference/filters#rawhtml) filter, or a custom filter that returns [`SafeHTML`](/reference/extending#returning-html).

Only plain values are printed: text, numbers, booleans, enums, dates and a few others. An object, a list or a map fails the render instead of printing its `toString()`, so print one of its properties or format it with a filter, e.g. <span v-pre>`{{ product.price | money }}`</span>. See [Printing Values](/reference/security#printing-values).

A `null` value prints nothing. To show a fallback instead, use the [`default`](/reference/filters#default) filter.

### Global Objects

Names that start with `$` are **global objects**: values provided by Siluet itself or registered by your application, rather than passed in the model. They are available in layouts, sections and components without being passed, and they never collide with your data, because a model key cannot start with `$`.

| Global object | Description |
| :--- | :--- |
| `$localization` | Built in: the render locale, the theme's default locale and its available locales; see [Locale Information in Templates](/reference/i18n#locale-information-in-templates) |
| `$shop`, `$user`, … | Registered by your application or a plugin for the engine, a theme or a single render; see [Global Objects](/reference/extending#global-objects) |

```html
<html lang="{{ $localization.locale.tag }}" dir="{{ $localization.locale.direction }}">
```

Global objects work everywhere an expression does: in <span v-pre>`{{ }}`</span>, in directive arguments such as `@if($localization.locale.direction == "rtl")` and as filter input. They are read-only: a `$` name cannot be a loop variable or an argument name. In [strict mode](/guide/getting-started#strict-mode) an unknown name fails with `Undefined global object '$localisation'`; without it, it prints nothing. A global object registered with the value `null` is not unknown: it prints nothing and is falsy, also in strict mode. A `$` outside an expression, or inside a string such as `"costs $5"`, is plain text.

### Filters

Filters transform a value before it is printed. Apply them with `|` and chain as many as you need. Arguments go in parentheses:

```html
<p>{{ product.description | truncate(80) }}</p>
<p>{{ "store.welcome" | t | uppercase }}</p>
<time datetime="{{ order.createdAt | date("iso") }}">{{ order.createdAt | date("long") }}</time>
```

Filters can also take named arguments, written as `name = expression`. Positional arguments come first, named ones after them, and each name can be used only once in a call:

```html
<p>{{ product.price | money(display = "code", hideZeroDecimals = true) }}</p>
<p>{{ post.body | excerpt(80, suffix = "…") }}</p>
```

A single `=` names an argument, `==` compares: `excerpt(80, suffix == "…")` passes `80` and one positional `true` or `false`. Arguments are evaluated before the filter runs, in the scope where the filter is used, so they can refer to loop variables or component parameters. Among the built-in filters, [`number` and `percent`](/reference/filters#number-formatting) take their options as named arguments, e.g. `number(maxFractionDigits = 2)`; the others take positional arguments only. Named arguments are also available to [custom filters](/reference/extending#parameters).

### Filters Inside Expressions {#filters-inside-expressions}

A filtered expression in parentheses is an expression of its own, so a value can be formatted before it is passed on: to another filter (including the parameters of [`t`](/reference/i18n#parameters)), to a directive, a condition or a loop, or as an operand:

```html
<p>{{ "cart.total" | t(total = (cart.total | number(maxFractionDigits = 2))) }}</p>
<h1>{{ section.title | default(("home.title" | t)) }}</h1>

@component("button", label = ("cart.add" | t))

@if((user.role | lowercase) == "admin") {
    <a href="/admin">Admin</a>
}

@for(product in (products | sortByName)) { ... }
```

- Without parentheses, `|` keeps its meaning only at the top level of <span v-pre>`{{ }}`</span>, where it applies to the whole expression. Inside an argument, a condition or an operand it needs parentheses: `@if(items | count > 0)` fails when the view loads with `A filter inside an expression needs parentheses, e.g. '(price | money)'.`
- Inside parentheses, `|` also applies to the whole expression before it: `(a > 0 && name | lowercase)` is `((a > 0 && name) | lowercase)`.
- Parentheses can be nested: `((price | number) | uppercase)`. A parenthesised expression can also start a chain at the top level: <span v-pre>`{{ (name | lowercase) | capitalize }}`</span>.
- Filters inside parentheses run with the same render context (locale, time zone) and are checked the same way as other filters: unknown filters and arguments fail when the view loads, failing filters fail the render with `Filter '<name>' failed: …` at the filter.
- The result is a plain value. A `SafeHTML` result stays `SafeHTML`, so it can be passed as a [`SafeHTML` parameter of `t`](/reference/i18n#escaping); any other result is escaped once, when it is finally printed. Where a value must end with [`rawHTML`](/reference/filters#rawhtml) at the top level (URLs, JavaScript, CSS, `srcdoc`), `rawHTML` inside parentheses does not count.
- [`rawHTML` can't follow `t` with parameters](/reference/i18n#escaping) through parentheses either: <span v-pre>`{{ ("cart.greeting" | t(name = user.name)) | rawHTML }}`</span> fails when the view loads.

See [Built-in Filters](/reference/filters) for the full list, and [Extending Siluet](/reference/extending#custom-filters) to add your own.

---

### Printing Values in Tags and Attributes {#printing-values-in-tags-and-attributes}

::: tip
This section and the next two list the exact rules. For a short overview of what is safe and what to avoid, see [XSS Protection](/reference/xss).
:::

Escaping alone does not protect a value printed **without quotes** around it: a space ends the value and anything after it becomes a new attribute, e.g. `x onmouseover=alert(1)`. Siluet therefore allows prints in two places of a tag only.

**Attribute values must be quoted.** A print in an attribute value without quotes fails when the view loads:

```html
<div class="{{ label }}">…</div>        <!-- ok -->
<div class={{ label }}>…</div>          <!-- error: Attribute values with printed values must be quoted -->
<div class=btn-{{ variant }}>…</div>    <!-- error -->
<input type=text>                       <!-- ok: no print -->
```

In a quoted value the quote character around it is always escaped, also in `SafeHTML` such as a translation, so a printed value can never close the attribute.

**A print directly inside a tag renders attributes**, depending on the value:

| Value | Output |
| :--- | :--- |
| Text | One or more attribute names separated by whitespace: `"required disabled"` → `required disabled` |
| `Map` | A `name="value"` pair for each entry. `true` prints the bare name, `false` and `null` leave the entry out, other values are printed like <span v-pre>`{{ }}`</span> and escaped. |
| `SafeHTML` | Inserted as raw markup, **without the attribute-name checks** below. Use it only for markup you fully trust, through [`rawHTML`](/reference/filters#rawhtml). `json` and `t` are rejected here when the view loads, and other filters that return `SafeHTML` (such as [`markdown`](/plugins/markdown)) must not be printed directly inside a tag. |
| `null` | Nothing |
| Anything else | Fails the render |

```html
<input name="email" {{ field.flags }}>   <!-- "required disabled"                    → <input name="email" required disabled> -->
<a href="/terms" {{ link.attributes }}>  <!-- {"target": "_blank", "download": true} → <a href="/terms" target="_blank" download> -->
```

This lets a [component](/reference/directives#component) pass attributes through to its tag, e.g. <span v-pre>`<input name="{{ name }}" {{ attributes }}>`</span>.

- Attribute names must match `[A-Za-z_:][-A-Za-z0-9_:.]*`. An invalid name fails the render in [strict mode](/guide/getting-started#strict-mode) and is left out otherwise.
- The attributes are separated from what comes before them by a space, so `<input{{ attributes }}>` works too.
- A print must stand apart from attribute names: <span v-pre>`data-{{ key }}="x"`</span>, <span v-pre>`{{ name }}="x"`</span> and <span v-pre>`{{ name }}x`</span> fail when the view loads.
- Event handler attributes (`on…`), `style`, `srcdoc`, attributes that hold a URL (`href`, `src`, `action`, …) and SVG animation attributes (`attributeName`, `to`, `from`, `by`, `values`) cannot be printed from a map and fail with `SiluetSecurityException`. Write them in the view with a quoted value instead, e.g. <span v-pre>`href="{{ product.url }}"`</span>.

**A tag name cannot be printed or come from a directive.** <span v-pre>`<{{ tag }}>`</span>, <span v-pre>`</{{ tag }}>`</span> and `<@if(...) { ... }>` fail when the view loads. Write whole tags in each branch instead:

```html
@if(section.properties.big) { <h2>{{ title }}</h2> } @else { <h3>{{ title }}</h3> }
```

Directives inside tags keep working, e.g. `<input @if(checked) { checked }>`. A block must end in the same place of the HTML where it starts, so each branch holds whole tags or whole attributes:

```html
<input @if(checked) { checked }>              <!-- ok: starts and ends inside the tag -->
@if(link) {<a href="/x">} @else {<span>}       <!-- ok: starts and ends between tags -->
@if(link) {<a } @else { > }                   <!-- error: the first branch ends inside a tag -->
<a @if(c) { checked }="{{ value }}">           <!-- error: a block inside a tag followed by '=' -->
<a @if(c) { download }href="{{ link }}">       <!-- error: no space between the block and the next attribute -->
```

Inside a tag, separate a block from the attribute names around it with whitespace. A space right after `{` is not needed: `@if(link) {href="/x"}`.

`@component` and `@sections` can only be used between tags, not inside a tag or a comment, because the view they render starts as text between tags.

### Printing Values in JavaScript and CSS {#printing-values-in-javascript-and-css}

HTML escaping does not protect a value inside JavaScript or CSS: a `\` at the end of one value escapes the quote that closes the string, `${…}` runs code inside a template literal, a value without quotes around it is code, and the browser turns `&#39;` back into `'` before it runs an event handler. Siluet follows the JavaScript and CSS around each print and encodes the value for the place it stands in:

| Where | Example | Printed as |
| :--- | :--- | :--- |
| JavaScript code: `<script>` of any `type`, JSON-LD included, `<script>` in SVG and event handler attributes (`on…`) | <span v-pre>`var id = {{ product.id }};`</span> | A JavaScript literal, the same as with the [`json`](/reference/filters#json) filter: `"text"`, `42`, `true`, `null`, `[…]`, `{…}` |
| A JavaScript string or template literal | <span v-pre>`var a = "Hello {{ name }}";`</span> | The text without quotes; quotes, `\`, `<`, `>`, `&`, `` ` ``, `$`, line breaks and other control characters, and a `{` at the start of the value, are written as `\uXXXX`. In a template literal a `$` right before the print is text: <span v-pre>`` `Total: ${{ total }}` ``</span> with `12` prints `` `Total: $12` ``. |
| A CSS value: `<style>`, `<style>` in SVG and `style` attributes | <span v-pre>`color: {{ block.color }};`</span> | Colors, numbers with units, names and `rgb()`, `rgba()`, `hsl()`, `hsla()`, `var()`, separated by spaces, commas or `/`. Any other value fails the render. |
| A CSS string | <span v-pre>`font-family: "{{ block.font }}";`</span> | The text without quotes; punctuation such as quotes, `\`, `<`, `>`, `/` and `*` is written as `\HEX ` |

```html
<script>
    const cart = { id: {{ cart.id }}, items: {{ cart.items }} };
    const greeting = "Hello {{ customer.name }}";
    const summary = `{{ cart.count }} items`;
</script>
<button onclick="addToCart({{ product.id }})">Add to cart</button>
<div class="banner" style="--brand: {{ block.color }}; font-family: '{{ block.font }}'"></div>
```

With `cart.id` `7`, `cart.items` `["lamp", "desk"]` and `customer.name` `Ann "A" O'Neil`, the script renders `const cart = { id: 7, items: ["lamp","desk"] };` and `const greeting = "Hello Ann \u0022A\u0022 O\u0027Neil";`, which JavaScript reads back as the original name.

- **In code, a value is a whole literal.** Text gets its own quotes, so <span v-pre>`{{ id }}`</span> with `1;alert(1)` prints `"1;alert(1)"`, not code. Lists and maps become arrays and objects; `null` prints `null`. `NaN` and infinity fail the render, because JSON has no such values.
- **In strings, CSS and comments `null` prints nothing.**
- **`SafeHTML` is encoded like text** here, also a translation or the result of a custom filter: HTML that is safe between tags is not safe code. Only [`rawHTML`](/reference/filters#rawhtml) prints a value as it is in JavaScript and CSS, and `json` in JavaScript code.
- **Colors and fonts from data** print as they are as long as they are CSS values, e.g. `#0055ff`, `rgb(0 85 255 / 50%)` or `Open Sans, sans-serif`. Check such values when they are saved, e.g. with a color picker, so that a value that is not allowed is a bug rather than a typo.

These prints fail when the view loads, even in a branch that does not run:

| Print | Why |
| :--- | :--- |
| In a JavaScript comment or regular expression | There is no safe encoding there |
| In a CSS comment | There is no safe encoding there |
| In `url(…)` without quotes or in the string of `@import` | See [Printing Values in URLs](#printing-values-in-urls); quoted URLs are encoded there |
| With `json` in a JavaScript string or in CSS | `json` adds quotes of its own, which would end the string |
| In `srcdoc` | Its value is a whole HTML page; use `rawHTML` for HTML you trust. The browser decodes character references when it parses that page, so content only escaped for text — a filter's `SafeHTML` such as [`markdown`](/plugins/markdown) — is **not** safe here; put only HTML you fully control in `srcdoc`. |
| Right after `&` in an event handler or in `<script>` in SVG, e.g. <span v-pre>`'/list?a=1&{{ filter }}'`</span> | The value could complete a character reference such as `&#39;`, which the browser decodes before it runs the code. End the string after `&` and add the value with `+`: <span v-pre>`'/list?a=1&' + {{ filter }}`</span> |
| Next to a character reference such as `&quot;` or `&#39;` in the same event handler, `style` attribute or `<script>` and `<style>` in SVG | The browser decodes the reference before it runs the code, so Siluet cannot tell where a string starts; write the character itself, e.g. <span v-pre>`onclick="greet('{{ name }}')"`</span> |

::: warning Limits
- Siluet tells a regular expression from a division by the code before the `/`, as browsers do, including a regular expression right after the `)` of `if`, `for` or `while`. After the `)` of a grouped expression or a call — `(a) /x/`, `f() /x/` — a `/` is a division, the same as in a browser.
- Where the code before the `/` does not decide, such as after `}` or after a name at the end of the previous line, a print later in the same script or handler fails when the view loads. Put `;` before the regular expression, or parentheses around the value being divided: `({}) / 2`.
- Don't print right after a `\` or a `<` in a JavaScript string, as in <span v-pre>`'C:\{{ folder }}'`</span> or <span v-pre>`"</{{ tag }}>"`</span>. The value could change what the character before it means, and Siluet does not detect it. Join the parts instead: <span v-pre>`'C:\\' + {{ folder }}`</span>, <span v-pre>`'\x3C/' + {{ tag }} + '>'`</span>.
- An address printed into JavaScript is encoded as a string, but its scheme is not checked: <span v-pre>`location.href = "{{ next }}"`</span> still follows a `javascript:` address. Print addresses into JavaScript with the [`url`](/reference/filters#url) filter.
:::

### Printing Values in URLs {#printing-values-in-urls}

HTML escaping does not protect an address: `javascript:alert(1)` holds nothing to escape, and a value printed into a path can add `?admin=1` or a second `/` that sends the link to another host. Siluet treats a print in a URL attribute, or in a quoted CSS `url("…")` or `image-set("…")`, as a part of a URL and encodes it for the part it stands in. The part is worked out when the view loads, from the template text before the print:

| Part | Example | Printed as |
| :--- | :--- | :--- |
| **Start**: only whitespace before the print | <span v-pre>`href="{{ banner.link }}"`</span> | The scheme is checked. Relative addresses (`/path`, `path`, `?query`, `#id`, `//host`) and `http`, `https`, `mailto`, `tel` and `sms` are printed. Any other scheme, such as `javascript:`, `data:` or `file:`, is replaced with `about:invalid#siluet`, or fails the render in [strict mode](/guide/getting-started#strict-mode). Whitespace around the value is removed and tabs and line breaks inside it are dropped, as browsers do. Characters that are not valid in URLs, such as spaces, quotes, `<`, `>` and letters outside ASCII, are percent-encoded; `/ ? # & =` and existing `%XX` are kept. |
| **Path**: after other text, before any `?` or `#` | <span v-pre>`href="/products/{{ product.slug }}"`</span> | Everything except `A-Z a-z 0-9 - . _ ~` and `/` is percent-encoded, so the value cannot start a query or a fragment. Right after a single `/`, a `/` at the start of the value is encoded too, so <span v-pre>`href="/{{ path }}"`</span> cannot become `//evil.example`. An empty value there prints `.`, so <span v-pre>`href="/{{ category }}/{{ slug }}"`</span> without a category gives `/./shoes`, which browsers read as `/shoes`. |
| **Query or fragment**: after `?` or `#` | <span v-pre>`href="/search?q={{ query }}"`</span> | Everything except `A-Z a-z 0-9 - . _ ~` is percent-encoded, so the value cannot add parameters or end the query. |

```html
<a href="{{ banner.link }}">…</a>                          <!-- javascript:alert(1) → about:invalid#siluet -->
<a href="/products/{{ product.slug }}">…</a>               <!-- a b?c               → /products/a%20b%3Fc -->
<a href="/search?q={{ query }}&amp;page={{ page }}">…</a>  <!-- shoes&admin=1       → ?q=shoes%26admin%3D1&amp;page=2 -->
<div style="background-image: url('{{ block.image }}')"></div>
```

URL attributes are `href`, `src`, `action`, `formaction`, `poster`, `cite`, `data`, `background`, `xlink:href`, `manifest`, `codebase`, `longdesc` and `usemap`, in any case and on any element, plus the lists `srcset`, `imagesrcset` and `ping`:

- **`srcset` and `imagesrcset`**: a value printed as the whole list, e.g. <span v-pre>`srcset="{{ image.srcset }}"`</span>, is read candidate by candidate. Each URL is checked like a start, and a candidate with a descriptor other than a width, density or height such as `640w`, `2x` or `1.5x` is replaced with `about:invalid#siluet` (strict mode fails the render). Prints inside a candidate, e.g. <span v-pre>`srcset="/img/{{ name }}.jpg 2x"`</span>, are encoded like in other URL attributes, and a print in a descriptor is encoded like a query, so it cannot add a candidate.
- **`ping`**: every URL of the space-separated list is checked like a start.

Other rules:

- **A value printed right after another value is never a start.** <span v-pre>`href="{{ a }}{{ b }}"`</span> with `javascript` and `:alert(1)` prints `javascript%3Aalert%281%29`. Print the whole URL with one expression.
- **`null` prints nothing** and numbers print as text. Lists, maps and objects fail the render, as [everywhere](/reference/security#printing-values).
- **`SafeHTML` is checked and encoded like text**, also a translation or the result of a custom filter. Only [`rawHTML`](/reference/filters#rawhtml) prints a URL as it is, with just the attribute quote escaped, e.g. <span v-pre>`href="{{ menu.action | rawHTML }}"`</span> for a `javascript:` address of your own.
- **In CSS only quoted URLs take prints**: `url("…")`, `url('…')` and the strings in `image-set(…)` and `-webkit-image-set(…)`. The value is URL-encoded, which also keeps it inside the CSS string.
- **Outside URL attributes**, such as in `<script>` or a `data-` attribute read by your JavaScript, Siluet does not know that a value is an address. Use the [`url`](/reference/filters#url) filter there: <span v-pre>`location.href = "{{ next | url }}"`</span>.

#### Allowed Schemes

`allowedUrlSchemes` replaces the list of allowed schemes for every theme of the engine. Names are matched in any case; relative addresses are always allowed:

```kotlin
val siluet = Siluet {
    allowedUrlSchemes = setOf("http", "https", "mailto", "tel", "sms", "whatsapp")
}
```

`javascript` and `vbscript` run code and cannot be allowed: such a set, or a name that is not a valid scheme, fails with `IllegalArgumentException` when the engine is configured.

#### Prints That Fail When the View Loads

| Print | Why |
| :--- | :--- |
| At the start of a URL, followed by `:` (also after a tab or a line break), e.g. <span v-pre>`href="{{ proto }}://{{ host }}"`</span> | The scheme would be added after Siluet checked the value. Print the whole URL instead. |
| At the start of a URL, followed by a character reference other than `&amp;`, e.g. <span v-pre>`href="{{ proto }}&#58;…"`</span> | The browser turns `&#58;` into `:` before it reads the URL. Write the character itself. |
| After a scheme that is not [allowed](#allowed-schemes), e.g. <span v-pre>`href="javascript:show('{{ id }}')"`</span> or <span v-pre>`href="data:text/html,{{ text }}"`</span> | The browser decodes such an address before it runs or opens it, so URL encoding does not protect it. Use an event handler or a `<script>` instead of `javascript:`. The address without a print, such as `href="javascript:void(0)"`, is left as written. |
| In `url(…)` without quotes, e.g. <span v-pre>`url({{ block.image }})`</span> | Write <span v-pre>`url("{{ block.image }}")`</span>, so the value cannot end the `url(` |
| In the string of `@import` | It loads a whole stylesheet |
| In `to`, `from`, `by` or `values` of SVG `<animate>` and `<set>` | An animation can set `href` of its parent to a `javascript:` address. Use `rawHTML` for values you trust. |

::: warning What Siluet does not check
- **The host in an address**: a value printed in it, as in <span v-pre>`https://{{ shop }}.example.com/`</span>, can lead to another website. Print hosts only from your own configuration.
- **Attributes that load code**: `<script src>`, `<link rel="stylesheet" href>`, `<link rel="modulepreload" href>`, `<base href>`, `<object data>`, `<embed src>` and `<iframe src>`. An allowed scheme from another host still loads that host's script, styles or page into yours, and `<base>` moves every relative link of the page. Siluet checks only the scheme there, so print addresses into these attributes only from your own configuration, never from data entered by users.
- **Which host a link points to**: open redirects, warnings before leaving the site and lists of allowed domains belong to the application. Check such addresses when they are saved.
- **Character references written in the view** inside a URL attribute, such as `&#47;` for `/`, are not decoded when Siluet works out the part of a print. Write the characters themselves.
:::

## Expressions

The same expression language is used in <span v-pre>`{{ }}`</span> and in directive arguments such as `@if(...)`.

| Kind | Examples |
| :--- | :--- |
| Variables | `storeName`, `product` |
| Property access | `product.name`, `section.properties.title`, `settings.theme` (map key) |
| Strings | `"Hello"`, `'Hello'` |
| Numbers | `42`, `3000000000`, `9.99` |
| Booleans and null | `true`, `false`, `null` |
| Comparison | `==`, `!=`, `<`, `<=`, `>`, `>=` |
| Logic | `&&`, `\|\|`, `!` |
| Grouping | `(price > 10 && inStock) \|\| featured` |
| Filters | `(price \| number(maxFractionDigits = 2))`, see [Filters Inside Expressions](#filters-inside-expressions) |

```html
@if(product.stock > 0 && !product.archived) {
    <span class="badge">In stock</span>
}

@if(user.role == "admin" || (user.role == "editor" && page.draft)) {
    <a href="/edit">Edit</a>
}
```

Whole numbers are `Int` (or `Long` when they do not fit in `Int`) and numbers with a decimal point are `Double`, the same as in Kotlin, so <span v-pre>`{{ 3 }}`</span> prints `3` and <span v-pre>`{{ 3.0 }}`</span> prints `3.0`. Numbers are compared by value, so `1 == 1.0` is `true`. `&&` and `||` stop as soon as the result is known.

An expression can be nested at most 64 levels deep: every operator, `!`, `.property` and pair of parentheses (with or without filters) adds a level, so <span v-pre>`{{ (a && !b) || c.d }}`</span> has 4. A deeper expression fails when the view loads with `Expression is nested too deeply (more than 64 levels).` Arguments of filters and directives are expressions of their own, except inside a parenthesised filter, whose arguments count towards the depth of the expression around it. See [Render Limits](/guide/getting-started#render-limits).

How properties are read from your Kotlin objects is described in [Data Model](/reference/data-model), and which objects templates may read at all in [Security](/reference/security).

### Truthiness

`@if` and the logical operators accept any value, not only booleans:

| Value | Treated as |
| :--- | :--- |
| `null` | false |
| `false` / `true` | false / true |
| Numbers | false when `0`, true otherwise |
| Strings | false when empty, true otherwise |
| Collections, maps and arrays | false when empty, true otherwise |
| Sequences and other iterables that are not collections | always true |
| Any other object | true |

This lets you write `@if(products) { ... }` instead of comparing sizes.

Arrays include primitive arrays such as `IntArray`. A `Sequence` (or an `Iterable` that is not a `Collection`) is always true, because checking it for emptiness would start iterating it: a single-use sequence would then be used up before `@for` reads it, and a `sequence { }` builder would run twice. Pass a `List` when a template needs to test whether it is empty.

---

## Directives

A directive starts with `@` followed by its name and always takes parentheses, even without arguments, e.g. `@alert()`. Block directives wrap content in `{ }` after the parentheses. Only `@else` and `@schema` take a block without parentheses. `@schema` is reserved for describing the settings of a section to a theme editor, which is planned; for now its JSON is read but not used. JSON that cannot be read fails when the view is loaded.

```html
@if(user) {
    <p>Welcome back, {{ user.name }}!</p>
} @else {
    <a href="/login">Sign in</a>
}

@component("productCard", item = product, showBadge = true)
```

Only a single `{` opens a block. A print expression right after a directive is printed after it, so <span v-pre>`@component("badge") {{ product.label }}`</span> renders the component followed by the label.

Directives work anywhere in the HTML content and inside tags, so you can make an attribute conditional:

```html
<option value="{{ option.id }}" @if(option.selected) { selected }>{{ option.name }}</option>
```

See [Directives](/reference/directives) for the built-in ones, and [Extending Siluet](/reference/extending#custom-directives) to add your own.

---

## Where Template Syntax Is Active

Siluet understands the structure of the HTML around your template code. Directives and blocks only work where they make sense, and inline CSS, JavaScript and attribute values stay untouched:

| Where | <span v-pre>`{{ }}`</span> | `@directive`, `{ }` blocks, escapes | Everything else |
| :--- | :---: | :---: | :--- |
| Text between tags | ✓ | ✓ | copied as written |
| Inside a tag (`<div ...>`) | ✓ | ✓ | copied as written |
| HTML comments (`<!-- ... -->`) | ✓ | ✓ | copied as written |
| Attribute values (`"..."`, `'...'`, unquoted) | ✓, only in quotes | – | copied verbatim |
| `<style>` and `<script>` | ✓ | – | copied verbatim |
| `<textarea>`, `<title>`, `<iframe>`, `<noscript>`, `<noembed>`, `<noframes>`, `<xmp>` | ✓ | ✓ | copied as written; tags and comments inside are text |

A few places need extra care, because the browser reads them differently than the rest of the page:

- **HTML comments.** A `-` in a value printed inside a comment is written as `&#45;`, so a value can never end the comment early.
- **SVG and MathML.** Inside `<svg>` and `<math>`, the browser reads `<style>`, `<script>`, `<title>` and `<textarea>` as markup, not as text. Siluet keeps <span v-pre>`{{ }}`</span> working there, and directives stay off in `<style>` and `<script>` as everywhere else, but tags and comments inside these elements fail when the view loads. `<style>` with plain CSS, `@media` included, works as usual.
- **`<script>`.** An HTML comment `<!--` inside a script fails when the view loads, because it can hide the end of the script from the browser.
- **JavaScript and CSS.** Values printed in `<script>`, `<style>`, event handler and `style` attributes are encoded for JavaScript or CSS, see [Printing Values in JavaScript and CSS](#printing-values-in-javascript-and-css).

In practice this means:

**CSS at-rules work as they are.** `@media`, `@keyframes`, `@font-face`, `@supports` and every other at-rule inside `<style>` are plain CSS, and their braces never interfere with template blocks:

```html
<style>
    @media (max-width: 600px) { .nav { position: sticky; } }
    @keyframes spin { from { transform: rotate(0); } to { transform: rotate(360deg); } }
    .hero { color: {{ section.properties.color }}; }
</style>
```

**JavaScript and JSON-LD work as they are.** Braces, `@` keys, regular expressions and backslashes in `<script>` are copied verbatim, while <span v-pre>`{{ }}`</span> is still evaluated and its value is escaped for the JSON string it stands in:

```html
<script type="application/ld+json">
{
    "@context": "https://schema.org",
    "@type": "Product",
    "name": "{{ product.name }}",
    "offers": { "@type": "Offer", "price": "{{ product.price }}" }
}
</script>
```

**Attribute values are copied verbatim.** E-mail addresses, social handles and JSON in `data-*` attributes need no escaping:

```html
<a href="mailto:hello@shop.com">Contact us</a>
<a href="https://social.example/@siluet">Follow us</a>
<div class="slider" data-config='{"autoplay": true, "delay": 3000}'></div>
<button onclick="if (cart) { cart.open() }">Cart</button>
```

All of the above can be placed inside a directive block. A `}` inside `<style>`, `<script>` or an attribute value never closes the block:

```html
@if(section.properties.slider) {
    <style>.slider { display: grid; }</style>
    <script>if (window.Slider) { new Slider('.slider'); }</script>
} @else {
    <p>Slider is disabled.</p>
}
```

::: info Server-side rendering only
Siluet renders HTML on the server. Templates of client-side frameworks (Vue, Alpine and similar) that use `@` in attribute names or <span v-pre>`{{ }}`</span> in the page are not supported: Siluet reports `@click` inside a tag as a syntax error and evaluates every <span v-pre>`{{ }}`</span>.
:::

---

## Printing Literal `@`, `{` and `}`

Where directives are active (text between tags, inside tags and in comments), `@` followed by a letter always starts a directive, and a `}` closes the current block. Escape them with a backslash to print them as text:

| Write | Prints |
| :--- | :--- |
| `\@` | `@` |
| `\{` | `{` |
| `\}` | `}` |
| `\\` | `\` |

```html
<p>Write to us at hello\@shop.com or follow \@siluet.</p>
<p>Literal directive: \@if(x)</p>
<p>\{{ price }} prints the braces as text.</p>
```

Renders:

```html
<p>Write to us at hello@shop.com or follow @siluet.</p>
<p>Literal directive: @if(x)</p>
<p>{{ price }} prints the braces as text.</p>
```

An unescaped `@name` that is not followed by `(` or `{`, such as the `@shop` in `hello@shop.com`, is a syntax error reported at the name: `'@shop' must be followed by '(' or '{'. Use '\@' to print a literal '@'.`

A single `{` or `}` outside a block is printed as it is, so text such as `Use code {SPRING}` needs no escaping.

In attribute values, `<style>` and `<script>`, escapes are **not** processed: everything is copied verbatim and `\@` stays `\@`. If you need literal <span v-pre>`{{`</span> or <span v-pre>`}}`</span> there, print them as strings:

```html
<script>
    const template = "{{ "{{" }} name {{ "}}" }}";
</script>
```

JavaScript reads the string as <span v-pre>`{{ name }}`</span>. In the page a `{` at the start of a printed value is written as `\u007B`, which means the same. Prints inside a JavaScript comment fail when the view loads, so keep such notes outside the script.

---

## Whitespace

Siluet copies whitespace exactly as written, including the line breaks and indentation around directives. A block such as `@for` therefore leaves the indentation of its lines in the output. HTML ignores this whitespace, so the page looks the same. Output formatting is planned for a future release.

---

## Syntax Errors

Syntax errors are reported when a view is compiled, with the file, line and column. Besides errors in expressions and directives, Siluet reports HTML that is never closed, because it would otherwise swallow the rest of the template, and HTML that a browser could read in a different way than Siluet around a printed value:

| Error | Reported at |
| :--- | :--- |
| `Unclosed <style> element: missing </style>` (also `<script>`, `<textarea>`, `<title>` and the other elements in the table above) | the opening `<style>` tag |
| `Unclosed attribute value: missing closing "` (or `'`) | the opening quote |
| `Unclosed tag: missing '>'` | the `<` of the tag |
| `Unclosed comment: missing '-->'` | the `<!--` |
| `Unclosed <!DOCTYPE>: missing '>'` | the `<` of the doctype |
| `'@shop' must be followed by '(' or '{'. Use '\@' to print a literal '@'.` | the name after `@` |
| `A filter inside an expression needs parentheses, e.g. '(price \| money)'.` | the `\|` |
| `Unclosed block of '@if': missing '}'.` (any directive with a block) | the name of the directive that opened the block; with nested blocks, the innermost unclosed one |
| <span v-pre>`Attribute values with printed values must be quoted, e.g. class="{{ value }}".`</span> | the print |
| `A value printed inside a tag must be separated from attribute names by whitespace, …` | the print |
| `Tag names cannot be printed or come from a directive. …` | the print or the `@` |
| `A block must end in the same place of the HTML where it starts, …` | the `}` that closes the block |
| `A block inside a tag cannot be followed by '='. …` | the `}` that closes the block |
| `A directive inside a tag must be separated by whitespace from the attributes around it.` | the `@` of the directive, or the `}` that closes its block |
| `A tag start '<' must be followed by the tag name in the same block and the same view.` | the `<`, or the `}` right after it |
| `'@component' can only be used in text between tags, not inside a tag or a comment.` (also `@sections`) | the name of the directive |
| `Invalid markup: '<!' must start a tag, a comment or <!DOCTYPE>. …` (also `<?`, `</` without a tag name and `<![CDATA[`) | the `<` |
| `HTML comments '<!--' are not allowed inside <script>: …` | the `<!--` |
| `Tags and comments are not allowed inside <style> in SVG or MathML: …` (also `<script>`, `<title>`, `<textarea>`, …) | the `<` |
| `'</svg>' is ignored by the browser while <foreignobject> is open inside it. Close that element first.` (also `</math>` and the other elements that switch back to HTML) | the `<` of the end tag |
| `<mglyph> is not supported in views.` (also `<malignmark>`) | the `<` of the tag |
| `Values can't be printed inside a JavaScript comment.` (also `… a JavaScript regular expression.` and `… a CSS comment.`) | the print |
| `Values can't be printed after a '/' that may be a division or a regular expression. …` | the print |
| `'<!--' is not allowed in JavaScript.` | the `<` |
| <span v-pre>`Values printed in url() must be quoted, e.g. url("{{ value }}").`</span> (also `Values can't be printed in @import.`) | the print |
| `A value printed at the start of a URL can't be followed by ':'. …` | the `:` |
| `Only &amp; can follow a value printed at the start of a URL; …` | the `&` |
| `Character references such as &quot; can't be used next to printed values in JavaScript or CSS; …` | the print, or the `&` when the reference comes after the print |
| `A value can't be printed right after '&', …` | the `&` |
| `The 'json' filter can't be used inside a JavaScript string: …` (also `The 'json' filter can't be used in CSS.`) | the printed expression |
| `Invalid JSON in '@schema': …` | the `@schema` directive |
| `The 'json' filter returns SafeHTML, which would be printed as raw attributes in a tag …` (also `The 't' filter …`) | the printed expression |
| `URL scheme 'javascript' is not allowed in 'href'. …` | the printed expression |
| `Values can't be printed in 'srcdoc'. Use rawHTML for HTML you trust.` | the printed expression |
| `Values can't be printed in 'values' of <animate>. Use rawHTML for values you trust.` (also `to`, `from`, `by` and `<set>`) | the printed expression |

```text
Unclosed <style> element: missing </style> at /theme/sections/hero.html:4:5
```

See [Error Handling](/reference/errors) for the exceptions thrown by `theme.render(...)`.
