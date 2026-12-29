# Error Handling

When a page cannot be rendered, `theme.render(...)` throws an exception and returns no partial HTML. This page lists the exceptions, what each one tells you, and how asset loaders decide the file names shown in error messages.

---

## Exception Hierarchy

All rendering errors share the base class `SiluetException`, so a single `catch` handles every failure. Each subclass carries the most precise location Siluet has for that kind of error:

```text
SiluetException
├── SiluetViewException                  sourceLocation   HTML views: layouts, sections, components
│   └── SiluetLimitExceededException     limitType        a render limit was exceeded
├── SiluetBlueprintException             sourceName       JSON blueprints: templates, section groups
├── SiluetLocaleException                sourceName, key  locale files with translations
├── SiluetSecurityException              sourceLocation   a template reads or prints an object it may not
└── SiluetAssetNotFoundException         assetType, name  an asset requested by your application does not exist
    ├── SiluetTemplateNotFoundException  templateName     the template being rendered does not exist
    └── SiluetLocaleNotFoundException    locale           no locale file for the requested locale
```

| Exception | Thrown when | Location |
| :--- | :--- | :--- |
| `SiluetViewException` | An error at a position in an HTML view, see [Errors in Views](#errors-in-views) | `sourceLocation`: file, line and column in the HTML view |
| `SiluetLimitExceededException` | A [render limit](/guide/getting-started#render-limits) was exceeded: `maxRenderedNodes`, `maxOutputSize`, `renderTimeout`, `maxLoopIterations` or `maxRenderDepth`. It is a `SiluetViewException`, so a `catch` of that class handles it too | `sourceLocation` like `SiluetViewException`; `limitType`: which limit |
| `SiluetBlueprintException` | An invalid template or section group, e.g. JSON that cannot be read or is nested too deeply, a typo or duplicate in `sectionsOrder` / `blocksOrder`, a [property key starting with `$`](/reference/template-configuration#reserved-keys), an [invalid layout or section name](/reference/template-configuration#asset-names), or a layout that does not exist | `sourceName`: the JSON file. JSON errors have no line and column. |
| `SiluetLocaleException` | An invalid [locale file](/reference/i18n#valid-locale-files): JSON that cannot be read or is nested too deeply, not a JSON object, a `null` or array value, keys that collide after flattening, a key segment starting with `$`, invalid parameter syntax in a translation, an unknown, unclosed or wrongly nested [translation tag](/reference/i18n#translation-tags), or an invalid plural or select object | `sourceName`: the locale file; `key`: the flattened key, or `null` when the whole file is invalid |
| `SiluetSecurityException` | A template reads a property of a class that is not a [template model](/reference/security), or a property such a class adds to a model, e.g. a getter of an unannotated subclass; or it prints a value that is not [meant to be printed](/reference/security#printing-values), such as an object, a list or a map; or a map printed inside a tag holds an event handler, `style`, `srcdoc`, URL or SVG animation attribute | `sourceLocation`: file, line and column of the property in the HTML view |
| `SiluetTemplateNotFoundException` | The template being rendered, by name or as the [page](/guide/pages) of the model, does not exist, or its name is not a [valid name](/reference/template-configuration#asset-names), e.g. `../admin`. Only the rendered template: a missing layout, section or component is one of the errors above, so this one can become a [404 page](/guide/pages#missing-templates) | `templateName`; `assetType` is `template`, `name` the template, e.g. `homee` |
| `SiluetLocaleNotFoundException` | No locale file exists for the locale of the render, and a translation is needed | `assetType` is `locale`, `name` the language tag, e.g. `pt-BR`; `locale`: the requested `Locale` |

```kotlin
try {
    theme.render("product", model)
} catch (e: SiluetViewException) {
    log.error("Template error at ${e.sourceLocation}: ${e.message}")
} catch (e: SiluetBlueprintException) {
    log.error("Invalid page configuration in ${e.sourceName}: ${e.message}")
} catch (e: SiluetException) {
    log.error("Rendering failed: ${e.message}")
}
```

Example messages:

```text
Filter 'date' failed: cannot read 'soon' (String) as a date or time; expected a java.time value, epoch seconds/millis, an ISO-8601 string or a value with an adapter to a java.time type at /theme/layouts/main.html:8:19
Unclosed <style> element: missing </style> at /theme/sections/hero.html:4:5
Undefined variable 'prodcut' at /theme/sections/hero.html:3:12
'heroo' listed in sectionsOrder is not defined. Defined: 'hero', 'promo'. in /theme/templates/home.json
Translation 'nav.home' must be text or a nested object, but was null in /theme/locales/en.json
Translation 'cart.greeting' has invalid syntax: unclosed '{' at position 7 in /theme/locales/en.json
Attribute values with printed values must be quoted, e.g. class="{{ value }}". at /theme/sections/hero.html:5:14
A block must end in the same place of the HTML where it starts, e.g. inside the same tag or between tags. Write whole tags in each block. at /theme/sections/hero.html:9:27
Class 'com.example.Customer' is not readable in templates. Annotate it with @SiluetModel or register it with allow(...). at /theme/sections/account.html:4:18
Value of class 'dev.siluet.money.Money' cannot be printed in templates. Format it with the filter 'money', print one of its properties or implement SiluetPrintable. at /theme/sections/product.html:7:14
Could not find template 'homee'
Could not find view for layout 'shopp' in /theme/templates/home.json
Invalid component name '../admin/secret': use letters, digits, '_' and '-', with '/' between folders. at /theme/sections/hero.html:6:5
Could not find locale 'pt-BR'
```

### Errors in Views {#errors-in-views}

`SiluetViewException` covers everything that can go wrong at a position in a layout, section or component:

- **Syntax:** errors in expressions and directives, HTML that is never closed, [blocks](/reference/syntax#printing-values-in-tags-and-attributes) that end in another place of the HTML than they start, invalid JSON in `@schema`, directives glued to attribute names, tag names that are printed, and [markup a browser could read differently](/reference/syntax#syntax-errors), such as `<![CDATA[` or `<!--` inside `<script>`. The full list is in [Syntax Errors](/reference/syntax#syntax-errors).
- **Prints in unsafe places:** in [tags and attributes](/reference/syntax#printing-values-in-tags-and-attributes), e.g. an attribute value without quotes, `json` or `t` directly inside a tag, or `srcdoc`; in [JavaScript and CSS](/reference/syntax#printing-values-in-javascript-and-css), e.g. a comment, a regular expression, after an ambiguous `/`, right after `&` in an event handler, or `json` in a string; in [URLs](/reference/syntax#printing-values-in-urls), e.g. after a scheme that is not allowed; and `rawHTML` after `t` with parameters.
- **Values that don't fit their place:** a value in CSS that is not a [CSS value](/reference/syntax#printing-values-in-javascript-and-css), `NaN` or infinity in JavaScript, a value other than text, a map or `SafeHTML` inside a tag, and a value that [`@for`](/reference/directives#for) cannot iterate or [`@paginate`](/reference/directives#paginate) cannot split into pages.
- **Filters, directives, translation tags and global objects:** unknown names, wrong arguments and exceptions they throw, including a plural or select argument of `t` of the wrong type.
- **Missing or invalid views:** a component or section view that does not exist, an unknown section group, and an [invalid name](/reference/template-configuration#asset-names) in `@component` or `@sections`, also one that comes from data.
- **[Strict mode](/guide/getting-started#strict-mode):** undefined variables, properties, translation keys and parameters, an address with a scheme that is not allowed, an invalid `srcset` candidate, and an invalid attribute name inside a tag.
- **Nesting and interruption:** [expressions or blocks nested too deeply](/guide/getting-started#render-limits) and an interrupted render thread.

Errors raised by a filter, built-in or custom, always start with `Filter '<name>' failed:`, where `<name>` is the name used in the template, followed by the reason:

```text
Filter 'uppercase' failed: expected a String value, got Int at /theme/sections/hero.html:3:22
Filter 'truncate' failed: length must be an Int, got String at /theme/sections/hero.html:5:18
Filter 'date' failed: invalid date pattern 'jj-yy': Unknown pattern letter: j at /theme/layouts/main.html:8:19
```

Calls of all filters, built-in and [custom](/reference/extending#custom-filters), are also checked when a view is loaded, before anything is rendered: an unknown filter, an unknown argument (with a hint when a declared name is close), a missing required argument or too many positional arguments fail with `Filter '<name>':` and the reason, even in parts of the view that the current render skips:

```text
Filter 'money': unknown argument 'dispaly', did you mean 'display'? at /theme/sections/cart.html:12:31
Filter 'truncate': missing argument 'length' at /theme/sections/hero.html:5:18
Filter 'frobnicate' is not registered at /theme/layouts/main.html:8:19
```

Errors raised by a custom directive start with `Directive '<name>' failed:` in the same way, including a wrong argument. An error inside the directive's block is reported where it happened, not as an error of the directive:

```text
Directive 'alert' failed: theme has no alert styles at /theme/sections/hero.html:12:4
Directive 'alert' failed: type must be "info", "warning" or "error", got 'danger' at /theme/sections/hero.html:12:4
```

Calls of [custom directives](/reference/extending#custom-directives) are checked when a view is loaded in the same way as calls of filters, together with the block: an unknown directive, an unknown, missing or surplus argument, a missing block or a block the directive doesn't take fail with `Directive '<name>':` and the reason:

```text
Directive 'alert': unknown argument 'dismisible', did you mean 'dismissible'? at /theme/sections/hero.html:12:4
Directive 'alert': requires a block at /theme/sections/hero.html:12:4
Directive 'alret' is not registered at /theme/sections/hero.html:12:4
```

Mistakes of the application itself are not template errors and fail with `IllegalArgumentException`: an invalid configuration of the engine or a theme, `theme.render(model)` with a model whose class has no [registered page](/guide/pages), and a registered page rendered with a model of another class:

```text
No page is registered for CartDto. Register it with page<CartDto>("name").
Page 'product' expects ProductDto, but got HomeDto.
```

---

## Source Names

The file names in error messages, `sourceLocation.filePath` and `sourceName`, come from your `SiluetAssetLoader`: every loaded asset is returned as a `SiluetAsset` with a `sourceName` chosen by the loader.

`ResourceSiluetAssetLoader` reports the classpath path including its prefix:

```kotlin
val loader = ResourceSiluetAssetLoader("theme")
loader.loadLayout("main")?.sourceName // "/theme/layouts/main.html"
```

A custom loader reports wherever the asset really comes from:

```kotlin
class DatabaseAssetLoader(private val repository: ThemeRepository) : SiluetAssetLoader {
    override fun loadSection(name: String): SiluetAsset? =
        repository.findSection(name)?.let { row ->
            SiluetAsset(sourceName = "db:theme_sections#${row.id}", content = row.html)
        }

    // ... other methods
}
```

::: warning Source names must be unique
Siluet also uses `sourceName` to tell views apart when it detects infinite recursion (see `maxRenderDepth`). Two different assets returned with the same `sourceName` are treated as the same view, so a component that includes another one could be reported as recursion. Use an identifier that is unique per asset: a path, a URL (`s3://shop-themes/acme/sections/hero.html`) or a record id (`db:theme_sections#42`).
:::
