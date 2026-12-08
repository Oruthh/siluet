# Module core

Core execution engine and foundational abstractions for the **Siluet** templating system.

The `:core` module provides compilation, AST parsing, runtime evaluation, security sandboxing, and caching primitives for dynamic HTML rendering.

**Key Features**

- **Orchestrated Templates:** Render composite pages configured via JSON definitions (`templates/<name>.json`), binding layouts, dynamic sections, and section groups.

- **Template Model Security:** Templates read only classes annotated with `@SiluetModel`, types allowed with `security { allow(...) }` and safe value types; `@SiluetIgnore` hides single properties.

- **Extensible Architecture:** First-class support for custom pipe filters (`Filter`), tag/block directives (`Directive`), value adapters that map application types to the types filters understand (`ValueAdapter`), and modular extensions (`SiluetPlugin`).

- **Themes & Caching:** One engine serves one or many themes (`SiluetTheme`), e.g. one per tenant. Each theme has its own asset loader, translations and a bounded, thread-safe cache of compiled views, templates and section groups, with per-theme and engine-wide limits, LRU and idle eviction (`CacheConfig`).

- **Pluggable Asset Loading:** Storage-agnostic asset resolution (`SiluetAssetLoader`) supporting classpath resources (`ResourceSiluetAssetLoader`), local filesystems, or remote stores.

- **Pagination & Context Primitives:** Native data structures (`PaginationContext`, `PaginationSource`) and execution state (`RenderContext`) with locale and timezone awareness and typed render attributes (`RenderAttributeKey`, `RenderAttributes`) for per-theme and per-request settings of filters, directives and plugins.

**Quick Start**

**1. Engine Initialization**

Configure an engine instance using the `Siluet` companion factory. Everything configured here is shared by all themes:

```kotlin
import dev.siluet.Siluet
import dev.siluet.loader.ResourceSiluetAssetLoader
import java.time.ZoneId
import java.util.Locale
import kotlin.time.Duration.Companion.minutes

val siluet = Siluet {
    // Guard against runaway iterations
    maxLoopIterations = 1_000

    // Limit the theme caches
    cache {
        maxEntriesPerTheme = 500
        maxTotalEntries = 50_000
        evictIdleThemesAfter = 30.minutes
    }

    // Register custom filters
    filter<String>("shout") {
        val mark = named("mark", default = "!")
        apply { value, _ -> value.uppercase() + args[mark] }
    }

    // Register custom directives
    directive("alert") { args, namedArgs, body, _, out ->
        val level = args.firstOrNull() ?: "info"
        val content = body?.invoke() ?: ""
        out.append("""<div class="alert alert-$level">$content</div>""")
    }
}
```

**2. Theme**

```kotlin
// Specify where templates, layouts, components and translations are loaded from
val theme = siluet.theme {
    assetLoader = ResourceSiluetAssetLoader(prefix = "theme")
}
```

**3. Rendering**

```kotlin
// Render an orchestrated template defined in theme/templates/home.json
val pageHtml = theme.render("home", viewModel) {
    locale = Locale.US
    zoneId = ZoneId.of("America/New_York")
}
```

A `Siluet` instance and its themes are thread-safe and are meant to be shared: create them once and reuse them for all renders. After an asset changes at runtime, call `theme.invalidate(SiluetAssetType.SECTION, "hero")` or `theme.clearCache()`.

**Architecture & Concepts**

**Compilation & Caching**

1. **Source Loading:** The theme's `SiluetAssetLoader` locates the raw markup or JSON definition.
2. **Lexing & Parsing:** The raw source is transformed into an abstract syntax tree.
3. **Caching:** The compiled view is stored in the theme's bounded cache (LRU eviction, per-theme and engine-wide limits set via `cache { }`) to eliminate parsing overhead on subsequent renders. Parsed JSON templates, section groups and translations are cached the same way. An evicted entry is compiled again on next use.
4. **Evaluation:** `RenderContext` and the reflection-based property accessor bind model data to the AST, outputting the final string.

```text
Template Source ──▶ Lexer & Parser ──▶ Compiled view (AST) ──▶ Theme cache
                                             │
Model Data + RenderContext ──────────────────┴─────────────▶ Rendered Output
```

**Template Model Security**

Template expressions read properties via getters, and templates may read only classes marked as template models. Reading any other object throws a `SiluetSecurityException` that points at the expression in the view:

```kotlin
@SiluetModel
data class AccountView(val login: String, @SiluetIgnore val email: String)

val engine = Siluet {
    security {
        allow(MonetaryAmount::class) // a library type that cannot be annotated
    }
}
```

**Package Overview**

| Package | Primary Role |
| :--- | :--- |
| [`dev.siluet`](dev.siluet/index.html) | Root entry point (`Siluet`, `SiluetConfig`) and source locations. |
| [`dev.siluet.theme`](dev.siluet.theme/index.html) | Themes (`SiluetTheme`) and their configuration (`SiluetThemeConfig`): rendering, cache invalidation and statistics. |
| [`dev.siluet.cache`](dev.siluet.cache/index.html) | Cache limits (`CacheConfig`) and cache statistics (`SiluetCacheStats`). |
| [`dev.siluet.filter`](dev.siluet.filter/index.html) | Expression pipe transformation contract (`Filter`). |
| [`dev.siluet.directive`](dev.siluet.directive/index.html) | Statement/block directive contract (`Directive`). |
| [`dev.siluet.render`](dev.siluet.render/index.html) | Render context (`RenderContext`) with locale and time zone. |
| [`dev.siluet.reflect`](dev.siluet.reflect/index.html) | Property resolution (`PropertyAccessor`, `PropertyLookup`). |
| [`dev.siluet.security`](dev.siluet.security/index.html) | Which objects templates may read: `SecurityConfig` for `Siluet { security { allow(...) } }`. |
| [`dev.siluet.security.annotation`](dev.siluet.security.annotation/index.html) | Template model annotations: `@SiluetModel`, `@SiluetIgnore`. |
| [`dev.siluet.loader`](dev.siluet.loader/index.html) | Asset discovery contracts (`SiluetAssetLoader`), classpath loader (`ResourceSiluetAssetLoader`) and asset kinds (`SiluetAssetType`). |
| [`dev.siluet.pagination`](dev.siluet.pagination/index.html) | Paginated data wrappers (`PaginationContext`) and page fetching abstractions (`PaginationSource`). |
| [`dev.siluet.plugin`](dev.siluet.plugin/index.html) | Modular plugin contract (`SiluetPlugin`) for bundling filters, directives, and configuration. |