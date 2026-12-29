# Module core

The engine of [Siluet](https://siluet.dev/): it compiles HTML views and JSON templates into a syntax tree, caches them per theme and renders pages from them.

This is the API reference. Guides and the template syntax are described in the [documentation](https://siluet.dev/).

**Quick Start**

**1. Engine**

Create the engine once with `Siluet { }`. Everything configured here is shared by all themes:

```kotlin
import dev.siluet.Siluet
import dev.siluet.directive.DirectiveBodyUsage
import dev.siluet.loader.ResourceSiluetAssetLoader
import java.time.ZoneId
import java.util.Locale

enum class AlertType { INFO, WARNING, ERROR }

val siluet = Siluet {
    defaultLocale = Locale.ENGLISH

    // {{ title | shout(mark = "?") }}
    filter<String>("shout") {
        val mark = named("mark", default = "!")
        apply { value, _ -> value.uppercase() + args[mark] }
    }

    // @alert("warning") { ... }
    directive("alert") {
        body = DirectiveBodyUsage.REQUIRED
        val type = positional("type", default = AlertType.INFO)
        apply { body, _, out ->
            out.append("""<div class="alert alert-${args[type].name.lowercase()}">""")
            out.append(body!!())
            out.append("</div>")
        }
    }
}
```

**2. Theme**

A theme reads its templates, views and translations through an asset loader:

```kotlin
val theme = siluet.theme {
    assetLoader = ResourceSiluetAssetLoader("theme")
}
```

**3. Rendering**

```kotlin
// renders theme/templates/home.json
val html = theme.render("home", model) {
    locale = Locale.US
    zoneId = ZoneId.of("America/New_York")
}
```

The engine and its themes are thread-safe: create them once and reuse them for all renders. After an asset changes at runtime, call `theme.invalidate(SiluetAssetType.SECTION, "hero")` or `theme.clearCache()`.

**Template Models**

Templates read only classes marked as template models. Reading any other object fails the render with a `SiluetSecurityException` that points at the expression in the view:

```kotlin
@SiluetModel
data class AccountView(val login: String, @SiluetIgnore val email: String)

val siluet = Siluet {
    security {
        allow(MonetaryAmount::class) // a library type that cannot be annotated
    }
}
```

**How a Page Is Rendered**

1. The `SiluetAssetLoader` of the theme loads the JSON template, its layout and its sections.
2. Views are parsed into a syntax tree and checked: unknown filters, wrong arguments and values printed in unsafe places fail here.
3. The result is kept in the cache of the theme, limited per theme and for the whole engine (`cache { }`).
4. The tree is rendered with the model and the `RenderContext`. Every printed value is encoded for the place it stands in: HTML, JavaScript, CSS or a URL.

**Packages**

| Package | What it holds |
| :--- | :--- |
| [`dev.siluet`](dev.siluet/index.html) | The engine (`Siluet`), its configuration (`SiluetConfig`) and `SourceLocation`. |
| [`dev.siluet.theme`](dev.siluet.theme/index.html) | Themes: `SiluetTheme` and `SiluetThemeConfig`. |
| [`dev.siluet.page`](dev.siluet.page/index.html) | Page types registered with the class of their model (`SiluetPage`). |
| [`dev.siluet.loader`](dev.siluet.loader/index.html) | Asset loaders: `SiluetAssetLoader`, `ResourceSiluetAssetLoader`, `FileSystemSiluetAssetLoader`. |
| [`dev.siluet.cache`](dev.siluet.cache/index.html) | Cache limits (`CacheConfig`) and statistics (`SiluetCacheStats`). |
| [`dev.siluet.render`](dev.siluet.render/index.html) | `RenderContext` with locale and time zone, and `SiluetPrintable`. |
| [`dev.siluet.render.attribute`](dev.siluet.render.attribute/index.html) | Render attributes: settings per theme or render for filters and directives. |
| [`dev.siluet.filter`](dev.siluet.filter/index.html) | Custom filters: `SiluetFilter` and `FilterBuilder`. |
| [`dev.siluet.directive`](dev.siluet.directive/index.html) | Custom directives: `SiluetDirective` and `DirectiveBuilder`. |
| [`dev.siluet.declaration`](dev.siluet.declaration/index.html) | Parameters and signatures shared by filters and directives. |
| [`dev.siluet.locale`](dev.siluet.locale/index.html) | Translation tags: `SiluetTranslationTag` and `TranslationTagBuilder`. |
| [`dev.siluet.adapter`](dev.siluet.adapter/index.html) | Value adapters, which convert application types for filters. |
| [`dev.siluet.plugin`](dev.siluet.plugin/index.html) | `SiluetPlugin`, a reusable bundle of the above. |
| [`dev.siluet.html`](dev.siluet.html/index.html) | `HTMLEscape` and `SafeHTML` for filters and directives that write markup. |
| [`dev.siluet.security`](dev.siluet.security/index.html) | `SecurityConfig` for `security { allow(...) }`. |
| [`dev.siluet.security.annotation`](dev.siluet.security.annotation/index.html) | `@SiluetModel` and `@SiluetIgnore`. |
| [`dev.siluet.pagination`](dev.siluet.pagination/index.html) | Pages of a list for `@paginate`: `PaginationContext`, `PaginationSource` and `PaginationRequest`. |
| [`dev.siluet.exception`](dev.siluet.exception/index.html) | Exceptions thrown when a page cannot be rendered. |
