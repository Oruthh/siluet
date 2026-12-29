# XSS Protection

Cross-site scripting (XSS) happens when a value somebody typed, such as a product name, a review or a color in a theme editor, runs as code in the page of another visitor. Siluet encodes every value printed with <span v-pre>`{{ }}`</span> for the place it stands in, so in an ordinary view you print values without thinking about it.

Siluet can't protect a value it no longer controls: one you print with `rawHTML`, or one your own JavaScript turns back into HTML. This page is for authors of views. It shows what Siluet does for you, and the few places where you have to be careful.

---

## In Short

1. Print values with plain <span v-pre>`{{ value }}`</span>.
2. Use `rawHTML` only for content that you or your application control, never for text typed by users.
3. In your own JavaScript, put values into the page with `textContent`, not `innerHTML`.
4. Print an address in JavaScript with the `url` filter: <span v-pre>`location.href = "{{ next | url }}"`</span>.
5. Load scripts, styles and iframes only from addresses you chose yourself.

---

## What Siluet Does for You

| Where you print | Example | What a malicious value does |
| :--- | :--- | :--- |
| Text | <span v-pre>`<h1>{{ title }}</h1>`</span> | Shows up as text; tags in it are not tags |
| Quoted attribute | <span v-pre>`alt="{{ title }}"`</span> | Stays inside the attribute |
| Address | <span v-pre>`href="{{ link }}"`</span>, `src`, `action`, … | `javascript:` and other schemes that are not [allowed](/reference/syntax#allowed-schemes) become `about:invalid#siluet`, or fail the render in [strict mode](/guide/getting-started#strict-mode) |
| Part of an address | <span v-pre>`href="/search?q={{ query }}"`</span> | Can't add parameters or start another part of the address |
| JavaScript | <span v-pre>`var name = {{ name }};`</span>, <span v-pre>`"Hello {{ name }}"`</span> | Stays a string, number, list or object |
| Event handler | <span v-pre>`onclick="add('{{ id }}')"`</span> | Stays inside the string |
| CSS | <span v-pre>`style="color: {{ color }}"`</span> | Fails the render unless it is a color, a number, a name or another [plain CSS value](/reference/syntax#printing-values-in-javascript-and-css) |

This also covers values from a theme editor, such as colors, texts and links in the properties of sections and blocks, and the parameters of [translations](/reference/i18n#escaping).

Where Siluet can't tell how a browser will read a value, the view **fails to load** with the line and column of the print, instead of printing something that may be unsafe. Examples are an attribute value without quotes and a print inside a JavaScript comment. Fix the view as the message says; don't work around it with `rawHTML`.

The exact rules for each place are in [Template Syntax](/reference/syntax#printing-values-in-tags-and-attributes).

---

## Where You Have to Be Careful

### `rawHTML`

`rawHTML` turns the protection off, everywhere: in text, attributes, addresses, JavaScript and CSS.

```html
<!-- unsafe: anyone who writes a review can run code -->
<div>{{ review.text | rawHTML }}</div>
<!-- safe -->
<div>{{ review.text }}</div>
<!-- safe, with formatting -->
<div>{{ review.text | markdown }}</div>
```

Text that users format themselves can go through the [Markdown plugin](/plugins/markdown). HTML from a rich text editor must be cleaned by your application with an HTML sanitizer before it reaches the template.

### Values Your JavaScript Puts into the Page

A printed value is safe inside the script. What the script does with it later is up to the script:

```html
<script>
    // unsafe: the browser reads the name as HTML
    box.innerHTML = "{{ name }}";
    // safe
    box.textContent = "{{ name }}";
</script>
```

The same goes for a value read from an attribute, e.g. <span v-pre>`data-title="{{ title }}"`</span> followed by `box.innerHTML = box.dataset.title`, for `insertAdjacentHTML`, `outerHTML` and `document.write`, and for the `.html()` method of jQuery.

### Addresses in JavaScript

Siluet checks addresses in attributes such as `href`. In JavaScript, and in attributes that only your script reads, it can't tell that a text is an address. Say so with the [`url`](/reference/filters#url) filter:

```html
<!-- unsafe: next can be javascript:… -->
<script>location.href = "{{ next }}";</script>
<!-- safe -->
<script>location.href = "{{ next | url }}";</script>
<!-- safe -->
<button data-href="{{ link | url }}">Open</button>
```

### Code Inside Text and Attributes

Some attributes hold code that a library runs, e.g. `x-data` and `x-on:click` of Alpine.js or `hx-on` of htmx. To Siluet they are ordinary text. Print the whole value with [`json`](/reference/filters#json), without quotes of your own:

```html
<!-- unsafe: a quote in the name ends the string -->
<div x-data="{ name: '{{ name }}' }">
<!-- safe -->
<div x-data="{ name: {{ name | json }} }">
```

Code in a JavaScript string is the same problem. Pass a function instead:

```html
<script>
    // unsafe
    setTimeout("greet('{{ name }}')", 100);
    // safe
    setTimeout(() => greet("{{ name }}"), 100);
</script>
```

### Event Handlers

Printing in `onclick` and other `on*` attributes is safe. Still, prefer to keep the value in a `data-*` attribute and the code in a `<script>`:

```html
<!-- safe -->
<button onclick="add('{{ product.id }}')">Add</button>

<!-- better -->
<button class="add" data-id="{{ product.id }}">Add</button>

<script>
    document.querySelectorAll(".add").forEach(button =>
        button.addEventListener("click", () => add(button.dataset.id))
    );
</script>
```

The value is then plain text in a plain attribute, the code is written once for all buttons, and the page can use a strict [Content Security Policy](https://developer.mozilla.org/en-US/docs/Web/HTTP/Guides/CSP), which blocks `on*` attributes but allows scripts with a `nonce`.

### Scripts, Styles and Frames from an Address

In `<script src>`, `<link href>`, `<iframe src>`, `<object data>`, `<embed src>` and `<base href>` Siluet checks only the scheme. An `https://` address of somebody else is allowed and loads their code or page into yours. Write these addresses in the view, or print them from the configuration of the application, not from data typed by users.

### The Host of an Address

Siluet does not decide which websites a link may lead to. In <span v-pre>`href="{{ link }}"`</span> any `https://` address is allowed, and a value printed in the host can change it: <span v-pre>`https://{{ shop }}.example.com/`</span> with `evil.example/` leads to `evil.example`. Print hosts only from your configuration, and put a `/` before a path: <span v-pre>`https://example.com/{{ path }}`</span>, not <span v-pre>`https://example.com{{ path }}`</span>.

### Whole Pages in `srcdoc`

`srcdoc` of an `<iframe>` accepts only `rawHTML`, and its value is a page of its own. Even text that is safe elsewhere, such as the result of `markdown`, is not safe there. See [Template Syntax](/reference/syntax#printing-values-in-javascript-and-css).

---

## What Siluet Does Not Protect Against

- **The author of the view.** Views may contain any `<script>`, so whoever edits the HTML of a theme can run any code in its pages. Siluet keeps [objects you did not share](/reference/security) and files of other themes away from views, but it does not limit what their scripts do in the browser. Let only people you trust edit views.
- **Code of the application.** A [custom filter, directive or translation tag](/reference/extending#returning-html) that returns `SafeHTML` or writes HTML must escape its values itself.
- **Other kinds of attacks**, such as CSRF, phishing links or open redirects.

People who only change **values** in a theme editor, such as colors, texts, images and links, are not authors of views. Their values are encoded like any other data.

::: tip A second line of defense
For anything sensitive, also send a [Content Security Policy](https://developer.mozilla.org/en-US/docs/Web/HTTP/Guides/CSP) header from your application. If themes are written by people outside your team, serve every shop from its own host, and keep the admin panel and pages that collect sensitive data on another domain, outside of the theme.
:::

If a value gets out of its place in a view that follows this page, that is a bug in Siluet. Please [report it privately](https://github.com/Oruthh/siluet/security/advisories/new).
