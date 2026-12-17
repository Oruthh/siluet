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

Names that start with `$` are **global objects**: values provided by Siluet itself rather than by your model. They are available in layouts, sections and components without being passed, and they never collide with your data, because a model key cannot start with `$`.

| Global object | Description |
| :--- | :--- |
| `$localization` | The render locale, the theme's default locale and its available locales; see [Locale Information in Templates](/reference/i18n#locale-information-in-templates) |

```html
<html lang="{{ $localization.locale.tag }}" dir="{{ $localization.locale.direction }}">
```

Global objects work everywhere an expression does: in <span v-pre>`{{ }}`</span>, in directive arguments such as `@if($localization.locale.direction == "rtl")` and as filter input. They are read-only: a `$` name cannot be a loop variable or an argument name. In [strict mode](/guide/getting-started#strict-mode) an unknown name fails with `Undefined global object '$localisation'`; without it, it prints nothing. A `$` outside an expression, or inside a string such as `"costs $5"`, is plain text.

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

A single `=` names an argument, `==` compares: `excerpt(80, suffix == "…")` passes `80` and one positional `true` or `false`. Arguments are evaluated before the filter runs, in the scope where the filter is used, so they can refer to loop variables or component parameters. Among the built-in filters, [`number` and `percent`](/reference/filters#number-formatting) take their options as named arguments, e.g. `number(maxFractionDigits = 2)`; the others take positional arguments only. Named arguments are also available to [custom filters](/reference/extending#named-arguments).

See [Built-in Filters](/reference/filters) for the full list, and [Extending Siluet](/reference/extending#custom-filters) to add your own.

---

### Printing Values in Tags and Attributes {#printing-values-in-tags-and-attributes}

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
| `SafeHTML` | Printed as it is. Use it only for markup you fully trust. |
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
```

`@component` and `@sections` can only be used between tags, not inside a tag or a comment, because the view they render starts as text between tags.

### Printing Values in JavaScript and CSS {#printing-values-in-javascript-and-css}

HTML escaping does not protect a value inside JavaScript or CSS: a `\` at the end of one value escapes the quote that closes the string, `${…}` runs code inside a template literal, a value without quotes around it is code, and the browser turns `&#39;` back into `'` before it runs an event handler. Siluet follows the JavaScript and CSS around each print and encodes the value for the place it stands in:

| Where | Example | Printed as |
| :--- | :--- | :--- |
| JavaScript code: `<script>` of any `type`, JSON-LD included, `<script>` in SVG and event handler attributes (`on…`) | <span v-pre>`var id = {{ product.id }};`</span> | A JavaScript literal, the same as with the [`json`](/reference/filters#json) filter: `"text"`, `42`, `true`, `null`, `[…]`, `{…}` |
| A JavaScript string or template literal | <span v-pre>`var a = "Hello {{ name }}";`</span> | The text without quotes; quotes, `\`, `<`, `>`, `&`, `` ` ``, `$`, line breaks and other control characters are written as `\uXXXX` |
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
| In a CSS comment or a CSS URL: `url(…)`, the string of `@import` and the strings in `image-set(…)` | The browser would load a file from the printed address |
| With `json` in a JavaScript string or in CSS | `json` adds quotes of its own, which would end the string |
| In `srcdoc` | Its value is a whole HTML page; use `rawHTML` for HTML you trust |
| Next to a character reference such as `&quot;` or `&#39;` in the same event handler, `style` attribute or `<script>` and `<style>` in SVG | The browser decodes the reference before it runs the code, so Siluet cannot tell where a string starts; write the character itself, e.g. <span v-pre>`onclick="greet('{{ name }}')"`</span> |

::: warning Limits
- Siluet tells a regular expression from a division by the code before the `/`, as browsers do. A regular expression right after `)`, such as `if (ok) /x/.test(s)`, is read as a division; wrap it in braces: `if (ok) { /x/.test(s) }`.
- An address printed into JavaScript is encoded as a string, but its scheme is not checked: <span v-pre>`location.href = "{{ next }}"`</span> still follows a `javascript:` address. Don't print addresses from untrusted data into JavaScript.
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

```html
@if(product.stock > 0 && !product.archived) {
    <span class="badge">In stock</span>
}

@if(user.role == "admin" || (user.role == "editor" && page.draft)) {
    <a href="/edit">Edit</a>
}
```

Whole numbers are `Int` (or `Long` when they do not fit in `Int`) and numbers with a decimal point are `Double`, the same as in Kotlin, so <span v-pre>`{{ 3 }}`</span> prints `3` and <span v-pre>`{{ 3.0 }}`</span> prints `3.0`. Numbers are compared by value, so `1 == 1.0` is `true`. `&&` and `||` stop as soon as the result is known.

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

A directive starts with `@` followed by its name and always takes parentheses, even without arguments, e.g. `@alert()`. Block directives wrap content in `{ }` after the parentheses. Only `@else` and `@schema` take a block without parentheses:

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
| Attribute values (`"..."`, `'...'`, unquoted) | ✓ | – | copied verbatim |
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

This renders <span v-pre>`const template = "{{ name }}";`</span>. Prints inside a JavaScript comment fail when the view loads, so keep such notes outside the script.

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
| `Unclosed block of '@if': missing '}'.` (any directive with a block) | the name of the directive that opened the block; with nested blocks, the innermost unclosed one |
| <span v-pre>`Attribute values with printed values must be quoted, e.g. class="{{ value }}".`</span> | the print |
| `A value printed inside a tag must be separated from attribute names by whitespace, …` | the print |
| `Tag names cannot be printed or come from a directive. …` | the print or the `@` |
| `A block must end in the same place of the HTML where it starts, …` | the `}` that closes the block |
| `A block inside a tag cannot be followed by '='. …` | the `}` that closes the block |
| `A tag start '<' must be followed by the tag name in the same block and the same view.` | the `<`, or the `}` right after it |
| `'@component' can only be used in text between tags, not inside a tag or a comment.` (also `@sections`) | the name of the directive |
| `Invalid markup: '<!' must start a tag, a comment or <!DOCTYPE>. …` (also `<?`, `</` without a tag name and `<![CDATA[`) | the `<` |
| `HTML comments '<!--' are not allowed inside <script>: …` | the `<!--` |
| `Tags and comments are not allowed inside <style> in SVG or MathML: …` (also `<script>`, `<title>`, `<textarea>`, …) | the `<` |
| `'</svg>' is ignored by the browser while <foreignobject> is open inside it. Close that element first.` (also `</math>` and the other elements that switch back to HTML) | the `<` of the end tag |
| `<mglyph> is not supported in views.` (also `<malignmark>`) | the `<` of the tag |
| `Values can't be printed inside a JavaScript comment.` (also `… a JavaScript regular expression.` and `… a CSS comment.`) | the print |
| `Values can't be printed in CSS URLs: url(), @import or image-set().` | the print |
| `Character references such as &quot; can't be used next to printed values in JavaScript or CSS; …` | the print, or the `&` when the reference comes after the print |
| `The 'json' filter can't be used inside a JavaScript string: …` (also `The 'json' filter can't be used in CSS.`) | the printed expression |
| `Values can't be printed in 'srcdoc'. Use rawHTML for HTML you trust.` | the printed expression |

```text
Unclosed <style> element: missing </style> at /theme/sections/hero.html:4:5
```

See [Error Handling](/reference/errors) for the exceptions thrown by `theme.render(...)`.
