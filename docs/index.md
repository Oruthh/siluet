---
layout: home

hero:
  name: Siluet
  text: Templates for modular storefronts
  tagline: An AST-based templating engine for Kotlin. Compose pages from sections in JSON, write views in plain HTML.
  image:
    src: /images/logo.svg
    alt: Siluet
  actions:
    - theme: brand
      text: Get started
      link: /guide/getting-started
    - theme: alt
      text: Template syntax
      link: /reference/syntax
    - theme: alt
      text: View on GitHub
      link: https://github.com/Oruthh/siluet

features:
  - icon: 🧩
    title: Pages composed in JSON
    details: Templates list the sections of a page, their order, properties and blocks. Rearrange a page without touching HTML.
    link: /reference/template-configuration
    linkText: Template configuration
  - icon: 📄
    title: Views in plain HTML
    details: Inline CSS, JavaScript, JSON-LD and attributes work as written. Template syntax is only active where it belongs.
    link: /reference/syntax
    linkText: Template syntax
  - icon: 🛡️
    title: Safe by default
    details: Every printed value is encoded for where it is printed, HTML, JavaScript, CSS or URLs, objects are never printed through toString(), and templates can only read classes you mark with @SiluetModel.
    link: /reference/xss
    linkText: XSS protection
  - icon: 🌍
    title: Built-in localization
    details: JSON dictionaries per locale with parameters, plurals and a fallback chain, printed with the t filter.
    link: /reference/i18n
    linkText: Localization
  - icon: 🛠️
    title: Extensible
    details: Add your own filters, directives and plugins, and load themes from files, a database or any other store.
    link: /reference/extending
    linkText: Extending Siluet
  - icon: 🏬
    title: Many themes, one engine
    details: Serve a theme per tenant from one engine. Each theme has its own files, translations and bounded cache.
    link: /guide/themes
    linkText: Themes & Caching
  - icon: 🎨
    title: Built for theme editors
    details: Designed as the engine behind visual, no-code theme builders where merchants arrange sections themselves.
---

::: warning Work in progress
Siluet is in early development and is **not yet production-ready**. APIs, template syntax and internal architecture may change between releases.
:::

## At a Glance

A template lists the sections of a page in JSON:

```json
{
  "layout": "shop",
  "sections": {
    "hero": { "name": "banner", "properties": { "color": "#3b5bdb" } },
    "products": { "name": "featuredProducts" }
  }
}
```

Each section is plain HTML with directives and print expressions:

```html
<section class="hero">
    <style>
        .hero { background: {{ section.properties.color }}; }
        @media (max-width: 600px) { .hero { padding: 1rem; } }
    </style>
    <h1>{{ "home.hero.title" | t }}</h1>
</section>
```

```html
<section class="products">
    @for(product in featuredProducts) {
        @component("productCard", item = product)
    }
</section>
```

Render it from Kotlin:

```kotlin
@SiluetModel
data class HomePage(val featuredProducts: List<ProductCard>)

val siluet = Siluet {
    defaultLocale = Locale.ENGLISH
    page<HomePage>("home")
}

val theme = siluet.theme {
    assetLoader = ResourceSiluetAssetLoader("theme")
}

// renders templates/home.json, the page registered for HomePage
val html = theme.render(HomePage(featuredProducts)) {
    locale = Locale.ENGLISH
}
```

Continue with [Getting Started](/guide/getting-started) to build a complete storefront page.
