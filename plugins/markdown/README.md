# Module siluet-markdown

Markdown plugin for [Siluet](https://siluet.dev/).

Installs the `markdown` filter, which renders CommonMark and tables to HTML. The text is not trusted: HTML in it is
printed as text and links follow the allowed URL schemes of the engine. Named arguments fill the `{name}` variables of
the text.

```kotlin
val siluet = Siluet {
    install(MarkdownPlugin)
}
```

```html
{{ page.terms | markdown }}
{{ page.terms | markdown(deposit = (rental.deposit | money)) }} <!-- fills {deposit} in the text -->
```

Full documentation: [siluet.dev/plugins/markdown](https://siluet.dev/plugins/markdown.html).
