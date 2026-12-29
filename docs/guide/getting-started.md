# Getting Started with Siluet

Siluet is a component and section-driven templating engine for Kotlin. It separates structural layouts, dynamic sections, and reusable components using simple JSON orchestration and HTML templates.

### Project Structure Overview

Siluet resolves templates using an asset loader. Two loaders are built in: one reads a theme from your project resources (e.g., `src/main/resources/theme/`), the other from a [directory on disk](/reference/extending#themes-on-disk). To read themes from anywhere else, such as a database or a network API, implement a [custom loader](/reference/extending#custom-asset-loaders).

Here is an example of a simple storefront setup using the resource loader:

```text
resources/theme/
├── locales/
│   └── en.json                  # Translation dictionaries
├── layouts/
│   └── shop.html                # Base HTML skeleton & mount points
├── templates/
│   └── home.json                # Template configuration & section mapping
├── sections/
│   ├── featuresGrid.html        # Uses section properties and nested blocks
│   ├── featuredProducts.html    # Loop logic & component calls
│   ├── newsletter.html          # Newsletter signup section
│   ├── copyright.html           # Footer legal & copyright info
│   └── groups/
│       └── footer.json          # Composed section groups
└── components/
    └── productCard.html         # Atomic, reusable UI snippets
```

## 1. Quick Start

### Step 1: Add Dependencies

Add the `siluet-core` artifact from Maven Central to your build tool.

#### Gradle (Kotlin DSL)

```kotlin
repositories {
    mavenCentral()
}

dependencies {
    implementation("dev.siluet:siluet-core:0.0.12")
}
```

#### Gradle (Groovy)

```groovy
repositories {
    mavenCentral()
}

dependencies {
    implementation 'dev.siluet:siluet-core:0.0.12'
}
```

#### Maven

```xml
<dependency>
    <groupId>dev.siluet</groupId>
    <artifactId>siluet-core</artifactId>
    <version>0.0.12</version>
</dependency>
```

### Step 2: Define the Data Model

Create Kotlin data classes representing the view model and annotate them with `@SiluetModel`: templates may read only classes marked as template models. In this case, we are building a simple storefront:

```kotlin
package dev.siluet.quickstart

import dev.siluet.security.annotation.SiluetModel
import java.time.LocalDateTime

@SiluetModel
data class Product(
    val id: String,
    val name: String,
    val price: Double
)

@SiluetModel
data class StorefrontModel(
    val storeName: String,
    val activeUser: String?,
    val generatedAt: LocalDateTime,
    val featuredProducts: List<Product>
)
```

Computed properties work too, e.g. `val isOnSale: Boolean get() = discount > 0` can be used in a template as `@if(product.isOnSale)`.

::: tip
Pass a dedicated view model like this one rather than your domain or database entities. A class without `@SiluetModel` fails the render when a template reads it, and `@SiluetIgnore` hides single properties. See [Security](/reference/security).
:::

### Step 3: Configure the Engine & Render

Create the `Siluet` engine, create a theme with an asset loader, populate your model with real data, and render the target template:

```kotlin
package dev.siluet.quickstart

import dev.siluet.Siluet
import dev.siluet.loader.ResourceSiluetAssetLoader
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale

fun main() {
    // 1. Create the engine. Everything shared by all themes is configured here:
    //    filters, directives, plugins, security settings and render limits.
    //    Templates read only classes annotated with @SiluetModel (see Product and StorefrontModel).
    //    The default locale is used by every theme that does not set its own: for renders
    //    without a locale and for translations missing from the requested locale's files.
    val siluet = Siluet {
        defaultLocale = Locale.ENGLISH
    }

    // 2. Create a theme pointing to the resources directory.
    //    A theme owns its templates, views and translations together with their caches,
    //    so create it once and reuse it for every render.
    //    (You can replace the loader with your own implementation, e.g. a database-backed one.)
    val theme = siluet.theme {
        assetLoader = ResourceSiluetAssetLoader("theme")
    }

    // 3. Prepare the model data
    val model = StorefrontModel(
        storeName = "Siluet Tech Store",
        activeUser = "Jane Doe",
        generatedAt = LocalDateTime.now(),
        featuredProducts = listOf(
            Product("p_101", "Mechanical Keyboard", 129.99),
            Product("p_102", "Wireless Mouse", 59.99),
            Product("p_103", "USB-C Hub", 34.50)
        )
    )

    // 4. Render the "home" template configuration
    // The locale determines which translation file (e.g., en.json) is loaded.
    val rendered = theme.render("home", model) {
        locale = Locale.ENGLISH
        zoneId = ZoneId.of("Europe/London")
    }

    println(rendered)
}
```

::: tip Pages with their models
Register the pages of your application with the class of their model, `page<StorefrontModel>("home")` in `Siluet { }`, and render them with `theme.render(model)`: the engine picks the template and checks that every page gets the model it expects. See [Pages](/guide/pages).
:::

### Step 4 (Optional): Tune the Engine

The `Siluet { }` block accepts additional settings. Apart from `defaultLocale`, which every theme needs (here or in its own `theme { }` block), all of them have sensible defaults and apply to every theme created from the engine:

```kotlin
val siluet = Siluet {
    // Default locale of themes that do not set their own (required here or in theme { })
    defaultLocale = Locale.ENGLISH

    // Maximum number of iterations allowed in a single @for loop (default: 1000)
    maxLoopIterations = 5_000

    // Maximum nesting depth of components and sections, guards against infinite recursion (default: 32)
    maxRenderDepth = 64

    // Limits of a whole render, see Render Limits below
    maxRenderedNodes = 2_000_000          // nodes and loop iterations (default: 1_000_000)
    maxOutputSize = 20_000_000            // characters of output (default: 10_000_000)
    renderTimeout = 2.seconds             // time of one render (default: null, no timeout)

    // Fail on undefined variables, properties and translation keys instead of printing nothing (default: false)
    strictMode = true

    // Schemes allowed in printed URLs, e.g. in href and src (default: http, https, mailto, tel, sms)
    allowedUrlSchemes = setOf("http", "https", "mailto", "tel", "sms", "whatsapp")

    // Limits of the theme caches; least recently used entries are evicted first
    cache {
        maxEntriesPerTheme = 1_000        // compiled views, templates, section groups and translations per theme (default: 500)
        maxTotalEntries = 100_000         // entries across all themes (default: 50_000)
        evictIdleThemesAfter = 1.hours    // release the cache of a theme that has not rendered (default: 30 minutes)
    }

    // Types of other libraries that templates may read without @SiluetModel
    security {
        allow(MonetaryAmount::class)
    }
}
```

#### Render Limits {#render-limits}

A theme written by someone else, e.g. bought in a theme store or edited by a merchant, can describe a page that takes too long or uses too much memory: three nested loops over 1,000 items render a billion times, and a component that includes another component twice, 25 levels deep, renders 33 million views. Siluet stops such renders with five limits:

| Setting | Limits | Default |
| :--- | :--- | :--- |
| `maxRenderedNodes` | Nodes rendered in one render: every piece of text, print, directive, component and section call, and every loop iteration | `1_000_000` |
| `maxOutputSize` | Characters of output of one render | `10_000_000` |
| `renderTimeout` | Time of one render | `null` (none) |
| `maxLoopIterations` | Iterations of one `@for` loop | `1000` |
| `maxRenderDepth` | Nesting of components and sections, at most `128` | `32` |

The first three apply to the whole render: components, sections and the blocks of [custom directives](/reference/extending#custom-directives) count towards the limits of the render they are part of. A block of a custom directive gets what is left of `maxOutputSize`, so all the output held in memory at once never exceeds the limit. The defaults leave plenty of room for real pages: a category page with 1,000 products of a hundred nodes each uses a tenth of `maxRenderedNodes`.

A render that exceeds a limit fails with `SiluetLimitExceededException`, a `SiluetViewException` that points at the place where the limit was reached and tells which limit it was:

```kotlin
try {
    theme.render("collection", model)
} catch (e: SiluetLimitExceededException) {
    when (e.limitType) {
        LimitType.RENDER_TIMEOUT -> log.warn("Slow page: ${e.message}")
        else -> log.error("Theme exceeded a limit: ${e.message}")
    }
}
```

```text
Render limit exceeded: more than 1000000 rendered nodes (maxRenderedNodes). at /theme/sections/products.html:4:9
```

`renderTimeout` is checked before every node and every loop iteration. Siluet cannot stop code in the middle: a single slow property of your model, filter or directive is not interrupted, and the render stops at the next node after it. A filter or directive that may work for long can [check the timeout itself](/reference/extending#long-running-code). The same check stops a render whose thread was interrupted, e.g. when a request is cancelled: it fails with a `SiluetViewException` (`Render interrupted.`) and the thread stays interrupted.

Three more limits are fixed, so that no template can end the render with a `StackOverflowError`:

| What | Limit | Error |
| :--- | :--- | :--- |
| Nesting of one [expression](/reference/syntax#expressions) | 64 levels | `SiluetViewException` when the view loads |
| Nesting of directive blocks, counting the blocks of every view of the render | 128 levels | `SiluetViewException` when the view loads, or during the render when views nested in each other go deeper together |
| JSON in templates, section groups and locale files | as deep as `kotlinx-serialization` can read | `SiluetBlueprintException` or `SiluetLocaleException` |

Together with `maxRenderDepth` they keep the deepest possible page within a 512 KB thread stack; the JVM gives a thread 1 MB by default.

#### Strict Mode

By default, an expression that points at data that is not there renders as empty, and a missing translation prints its key. A typo such as <span v-pre>`{{ prodcut.name }}`</span> then silently leaves a gap in the page. With `strictMode = true`, the render fails instead, with a `SiluetViewException` that points at the expression:

```text
Undefined variable 'prodcut' at /theme/sections/hero.html:3:12
Undefined property 'prise' of 'product' at /theme/components/productCard.html:4:22
Cannot read property 'city' of null 'user.address' at /theme/sections/account.html:7:30
Filter 't' failed: missing translation 'store.actions.addToCrat' for locale 'en' (searched: en) at /theme/components/productCard.html:9:47
```

A variable or property that exists but holds `null` is allowed: it prints nothing and the `default` filter replaces it. Reading a property **of** `null` is an error, so guard optional data with `@if`, which treats `null` as false:

```html
@if(user.address) {
    <p>{{ user.address.city }}</p>
}
```

A translation key is reported only when no locale file of the [fallback chain](/reference/i18n#fallback-chain) defines it, including the default locale's. A key missing only from, say, `pt-BR.json` is taken from `pt.json` or `en.json` without an error. See [Missing Keys in Strict Mode](/reference/i18n#missing-keys-in-strict-mode).

Strict mode also fails on values that are otherwise left out or replaced: a [translation parameter](/reference/i18n#parameters) that is not passed, an address with a scheme that is [not allowed](/reference/syntax#allowed-schemes) and an [invalid attribute name](/reference/syntax#printing-values-in-tags-and-attributes) printed inside a tag.

The `default` filter does not hide a variable that does not exist, because that is usually a typo. Components see only the arguments passed to them, so in strict mode every argument a component uses must be passed, e.g. `@component("productCard", item = product, showBadge = false)`.

A `Siluet` instance and its themes are thread-safe. Create them once (e.g., at application startup) and share them across requests, so that compiled templates are reused from the cache. See [Themes & Caching](/guide/themes) for serving several themes from one engine and for picking up changed files at runtime.

## 2. Template Architecture

### A. Template Configuration (`templates/home.json`)

In Siluet, JSON files act as an **orchestration map**. The configuration tells the engine how to assemble your layouts and sections, what order to put them in, and what static data (properties and blocks) to pass down.

Here we configure a "Features Grid" section with custom `properties` (a numeric value for styling) and nested `blocks` representing individual feature cards (like shipping or support info):

```json
{
  "layout": "shop",
  "sectionsOrder": ["features", "productsGrid"],
  "sections": {
    "features": {
      "name": "featuresGrid",
      "properties": {
        "columns": 3
      },
      "blocksOrder": ["shipping", "support", "warranty"],
      "blocks": {
        "shipping": {
          "name": "featureCard",
          "properties": { "icon": "truck", "title": "Free Shipping", "text": "On all orders over $50" }
        },
        "support": {
          "name": "featureCard",
          "properties": { "icon": "headphones", "title": "24/7 Support", "text": "We are always here to help" }
        },
        "warranty": {
          "name": "featureCard",
          "properties": { "icon": "shield", "title": "1-Year Warranty", "text": "Guaranteed quality" }
        }
      }
    },
    "productsGrid": {
      "name": "featuredProducts"
    }
  }
}
```

For all options, see [Template Configuration](/reference/template-configuration).

### B. Layout Skeleton (`layouts/shop.html`)

Defines the top-level HTML document and mounts configured sections via `@sections()`:

```html
<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>{{ storeName }}</title>
</head>
<body>
    <header class="navbar">
        <h1>{{ storeName }}</h1>
        <div class="user-profile">
            Welcome, {{ activeUser | default("Guest") }}!
        </div>
    </header>

    <!-- Mounts all default sections configured in templates/home.json -->
    <main class="container">
        @sections()
    </main>

    <!-- Mounts section groups defined under sections/groups/footer.json -->
    <footer class="site-footer">
        @sections("footer")
    </footer>
</body>
</html>
```

::: tip Writing plain HTML
Views are regular HTML. Inline `<style>` and `<script>`, JSON-LD and attribute values such as `href="mailto:hello@shop.com"` work as they are, because Siluet only looks for template syntax where it belongs. The one thing to remember: in text between tags, write `\@` for a literal `@` (e.g. `hello\@shop.com`). See [Template Syntax](/reference/syntax).
:::

### C. Sections, Properties, and Blocks

Sections contain dynamic markup, data iteration, and component composition.

When a section is rendered, Siluet exposes a `section` object containing the data defined in your JSON configuration. You can access its properties via `section.properties` and iterate over its nested elements via `section.blocks`.

**Example 1: Consuming JSON Data (`sections/featuresGrid.html`)**

This section uses the properties and blocks we defined dynamically in `home.json`:

```html
<!-- Read a numeric property to dynamically set the CSS grid columns -->
<section class="features-wrapper" style="grid-template-columns: repeat({{ section.properties.columns }}, 1fr);">
    
    <!-- Translate text for the render locale with the t filter -->
    <h2 class="section-title">{{ "store.whyChooseUs" | t }}</h2>
    
    <div class="features-list">
        <!-- Iterate over the blocks array defined in JSON -->
        @for(block in section.blocks) {
            
            <div class="feature-card">
                <!-- Access specific properties of the current block -->
                <i class="icon-{{ block.properties.icon }}"></i>
                <h3>{{ block.properties.title }}</h3>
                <p>{{ block.properties.text }}</p>
            </div>
            
        }
    </div>
</section>
```

**Example 2: Using Global Model Data (`sections/featuredProducts.html`)**

Sections also have direct access to your Kotlin data model (like `featuredProducts`).

```html
<section class="featured-products">
    <h2>Trending Now</h2>
    
    <div class="product-grid">
        @for(product in featuredProducts) {
            @component("productCard", item = product)
        }
    </div>
</section>
```

### D. Section Groups (`sections/groups/footer.json`)

Compose multiple reusable sections under a single named mount slot. This is perfect for complex footers or sidebars.

```json
{
  "sectionsOrder": ["newsletterForm", "legalInfo"],
  "sections": {
    "newsletterForm": {
      "name": "newsletter"
    },
    "legalInfo": {
      "name": "copyright"
    }
  }
}
```

#### Group Section: Newsletter (`sections/newsletter.html`)

```html
<section class="newsletter">
    <h3>Stay Updated</h3>
    <form class="newsletter-form">
        <input type="email" placeholder="Enter your email" required>
        <button type="submit" class="btn-secondary">
            {{ "store.actions.subscribe" | t }}
        </button>
    </form>
</section>
```

#### Group Section: Copyright (`sections/copyright.html`)

```html
<div class="legal-info">
    <p>&copy; {{ storeName }}. All rights reserved.</p>
</div>
```

### E. Translations & Localization (`locales/en.json`)

Siluet supports localization out of the box using JSON dictionaries placed in the `/locales` directory. The structure of the JSON file is flattened during loading, allowing you to access nested keys using dot notation via the `t` filter.

For example, your `en.json` file:

```json
{
  "store": {
    "welcomeMessage": "Welcome to Siluet Tech Store!",
    "whyChooseUs": "Why Shop With Us?",
    "actions": {
      "addToCart": "Add to Cart",
      "subscribe": "Subscribe Now"
    }
  }
}
```

### F. Atomic Components (`components/productCard.html`)

Encapsulated UI fragments accepting local arguments passed from parent sections. In this example, we use the `t` filter to fetch the localized button text defined in our JSON dictionary:

```html
<article class="card">
    <div class="card-body">
        <h3 class="product-title">{{ item.name }}</h3>
        <p class="product-price">$ {{ item.price }}</p>
    </div>
    <div class="card-footer">
        <button onclick="addToCart('{{ item.id }}')" class="btn-primary">
            {{ "store.actions.addToCart" | t }}
        </button>
    </div>
</article>
```

## 3. Next Steps

- [Pages](/guide/pages): register each page with the class of its model.
- [Themes & Caching](/guide/themes): one engine for many themes, cache limits and reloading changed assets.
- [Template Syntax](/reference/syntax): expressions, escaping and where template syntax is active.
- [Directives](/reference/directives) and [Built-in Filters](/reference/filters): everything you can use in views.
- [Template Configuration](/reference/template-configuration): templates, sections, blocks and section groups in JSON.
- [Localization](/reference/i18n): translations and locale files.
- [Data Model](/reference/data-model): how templates read your model.
- [Security](/reference/security): which objects templates may read, `@SiluetModel` and `@SiluetIgnore`.
- [XSS Protection](/reference/xss): what Siluet does with values typed by users, and where authors of views have to be careful.
- [Extending Siluet](/reference/extending): custom filters, directives, plugins and asset loaders.
- [Error Handling](/reference/errors): exceptions and error messages.
- Official plugins: [Money](/plugins/money), [Markdown](/plugins/markdown) and [Ktor](/plugins/ktor).
