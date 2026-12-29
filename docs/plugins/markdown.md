# Markdown

The Markdown plugin adds the `markdown` filter, which renders Markdown to HTML. Use it for texts that people without access to the templates write, such as rental terms, product descriptions or a blog post:

```html
<div class="terms">{{ page.terms | markdown }}</div>
```

The text is not trusted. HTML in it is printed as text, links follow the [allowed schemes](/reference/syntax#allowed-schemes) of the engine, and template syntax such as <span v-pre>`{{ user.email }}`</span> or `@if(...)` in the text is never evaluated.

## Installation

The plugin is a separate artifact, `siluet-markdown`, released together with `siluet-core` under the same version. Import `siluet-bom` to keep all Siluet modules on one version:

```kotlin
// build.gradle.kts
dependencies {
    implementation(platform("dev.siluet:siluet-bom:0.0.12"))
    implementation("dev.siluet:siluet-core")
    implementation("dev.siluet:siluet-markdown")
}
```

```xml
<dependencyManagement>
    <dependencies>
        <dependency>
            <groupId>dev.siluet</groupId>
            <artifactId>siluet-bom</artifactId>
            <version>0.0.12</version>
            <type>pom</type>
            <scope>import</scope>
        </dependency>
    </dependencies>
</dependencyManagement>

<dependencies>
    <dependency>
        <groupId>dev.siluet</groupId>
        <artifactId>siluet-markdown</artifactId>
    </dependency>
</dependencies>
```

Install the plugin in the engine configuration:

```kotlin
val siluet = Siluet {
    install(MarkdownPlugin)
}
```

## Supported Syntax

The filter reads [CommonMark](https://commonmark.org/help/) and tables:

| Markdown | HTML |
| :--- | :--- |
| `# Terms` … `###### Note` | `<h1>` … `<h6>` |
| `**bold**`, `*italic*` | `<strong>`, `<em>` |
| `- item`, `1. item` | `<ul>`, `<ol>` |
| `> quote` | `<blockquote>` |
| `[Terms](/terms)`, `<https://example.com>` | `<a href="…">` |
| `` `code` ``, fenced and indented code blocks | `<code>`, `<pre><code>` |
| `![Bike](/bike.jpg)` | `<img>`, only with [`images`](#configuration) |

Tables take the alignment of a column from its separator:

```md
| Days | Price per day |
| :--- | ---: |
| 1–3 | 200 zł |
| 4 or more | 170 zł |
```

Other extensions, such as strikethrough, task lists, footnotes or math, are not supported and stay visible as text. Titles of links (`[a](/b "title")`) and languages of code blocks are ignored.

The result has no classes or `style`. Style it from the theme through the element around it:

```css
.terms h2 { font-size: 1.25rem; }
.terms table { width: 100%; }
```

`null` and an empty text print nothing. The filter takes a `String`; any other value, also HTML from another filter, fails the render, e.g. with `Filter 'markdown' failed: expected a String value, got SafeHTML`.

## Variables

Named arguments of the filter fill the `{name}` variables of the text:

```md
The deposit is **{deposit}**. [Full terms]({termsUrl})
```

```html
{{ page.terms | markdown(deposit = (rental.deposit | money), termsUrl = shop.termsUrl) }}
```

A name has letters, digits and `_`, and starts with a letter. Values are printed like in <span v-pre>`{{ }}`</span>, so [an object or a list](/reference/security#printing-values) fails the render. The author of the text can use only the variables you pass.

### Values Are Text

Variables are filled in after the text is parsed, so a value never becomes Markdown or HTML. A customer named `**Jan** [win](https://evil.example)` appears on the page under exactly that name, without bold text or a link. The exception is `SafeHTML`, which you have already marked as trusted.

### Variables in Links

A variable at the start of an address may hold a whole address, whose scheme is then checked. Anywhere else a value stays in its part of the address, like a value [printed in `href`](/reference/syntax#printing-values-in-urls): in the path everything except `/` is encoded, and after `?` or `#` everything is:

| Text | Value | Address |
| :--- | :--- | :--- |
| `[Terms]({url})` | `https://example.com/terms` | `https://example.com/terms` |
| `[Bike](/bikes/{slug})` | `honda cb500` | `/bikes/honda%20cb500` |
| `[Search](/search?q={query})` | `a&b` | `/search?q=a%26b` |

### Literal Braces

Variables are not filled in inside code. Elsewhere, put a backslash before the brace: `\{deposit}` prints `{deposit}`. Braces that don't hold a name, such as `{ }` or `{a-b}`, are ordinary text.

### Missing Variables

| Value | Result |
| :--- | :--- |
| Not passed | `{name}` stays visible; in [strict mode](/guide/getting-started#strict-mode) the render fails with `Filter 'markdown' failed: missing variable 'name'` |
| `null` | Prints nothing |
| Passed, but not used in the text | Ignored |

Use strict mode for documents where a gap or a visible `{deposit}` would be a real mistake, such as contracts.

## Security

- **HTML** in the text is escaped, and there is no option to allow it. `<b onclick="…">` appears on the page as those characters.
- **Attributes** on the page are only the ones the filter writes itself: `href`, `align` and `start` (the first number of a list), plus `src` and `alt` with images enabled.
- **Addresses** with a scheme that is not in [`allowedUrlSchemes`](/reference/syntax#allowed-schemes), such as `javascript:`, become `about:invalid#siluet`, or fail the render in strict mode.
- **Limits** on the length and nesting of the text and on the length of the result keep a hostile text from using up memory. They always apply; `renderTimeout` works in addition to them. While it reads the text, the filter also stops when the [`renderTimeout`](/guide/getting-started#render-limits) of the engine passes, though not in the middle of every step.
- **Placement.** The result is [`SafeHTML`](/reference/extending#returning-html) for **element content**, as in <span v-pre>`<div>{{ page.terms | markdown }}</div>`</span>. Don't print it directly inside a tag, between attributes (<span v-pre>`<div {{ page.terms | markdown }}>`</span>): there any `SafeHTML` is inserted as raw attributes, without the [attribute-name checks](/reference/syntax#printing-values-in-tags-and-attributes) that keep a value from becoming a handler.
- **`srcdoc`.** Don't pipe the result into an iframe's `srcdoc`, even through `rawHTML`. `srcdoc` holds a whole HTML page, so when the browser parses it, it decodes character references — `&lt;script&gt;` back to `<script>` — undoing the escaping that keeps Markdown safe in ordinary content. Render Markdown in element content instead.

The filter doesn't judge what the text says: its author can still link to any website.

::: warning Images can send variables away
With `images = true` the browser loads every image as soon as the page opens, from any server the text names. The author of the text can put your variables into that address, e.g. `![](https://example.com/?name={customer})`. Keep images off for texts that get personal data and are written by someone who must not collect it.
:::

## Configuration

```kotlin
val siluet = Siluet {
    install(MarkdownPlugin) {
        headingOffset = 1
        images = true
    }
}
```

| Option | Description | Default |
| :--- | :--- | :--- |
| `images` | Whether images are rendered. When `false`, their Markdown source is printed as text. | `false` |
| `headingOffset` | How many levels headings are moved down, from 0 to 5. With `1`, `# Terms` gives `<h2>`, which keeps the page with the single `<h1>` of its template. Headings stop at `<h6>`. | `0` |
| `maxInputLength` | The longest text, in characters. | `100_000` |
| `maxOutputLength` | The longest result, in characters, with the values of variables. | `1_000_000` |
| `maxNesting` | How deeply quotes, lists and emphasis may be nested in each other, from 1 to 128. | `32` |

An invalid option throws an `IllegalArgumentException` when the plugin is installed. Exceeding a limit fails the render:

```
Filter 'markdown' failed: text is longer than 100000 characters (maxInputLength)
Filter 'markdown' failed: output is longer than 1000000 characters (maxOutputLength)
Filter 'markdown' failed: text is nested deeper than 32 levels (maxNesting)
```

Texts written by users are best checked against the same limits when they are saved, so that their author sees the problem instead of the readers.
