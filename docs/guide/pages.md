# Pages

A theme renders a page by the name of its template: `theme.render("product", model)`. Nothing in that call says which model the template expects. **Page types** connect the two: the engine registers each template together with the class of its model, so the application has one place that lists its pages and what data they receive.

---

## Registering Pages

Page types are registered only in the engine. Themes never declare pages, they only provide templates:

```kotlin
val siluet = Siluet {
    defaultLocale = Locale.ENGLISH

    page<HomeDto>("home")
    page<ProductDto>("product")
    page<ContentPageDto>("pages/content")
}
```

* A page type maps to `templates/<templateName>.json` in every theme. The name follows the rules of [asset names](/reference/template-configuration#asset-names).
* Each template name and each model class can be registered only once. A second registration fails at once with an `IllegalArgumentException` that names who registered it first, the application or a [plugin](/reference/extending#plugins), e.g. `Page 'product' is already registered by ShopPlugin.`
* The model must be a class, not an interface, and templates must be able to [read it](/reference/security): annotated with `@SiluetModel` or allowed with `allow(...)`. A model that templates cannot read fails when the engine is built, not at the first render of the page.

Plugins register pages in `install()` with `builder.page<T>(...)`, in the same way as filters and directives.

The registered pages can be read from the engine, e.g. by tools that list the pages of an application and their models:

```kotlin
siluet.pages.forEach { page ->
    println("${page.templateName}: ${page.modelClass.simpleName}")
}
```

## Rendering

`render(model)` finds the page by the class of the model and renders its template:

```kotlin
val html = theme.render(ProductDto(product)) {
    locale = Locale.ENGLISH
}
```

The page is found by the class of the model or, when that class is not registered, by its nearest registered superclass. A proxy created by a framework (e.g. a Spring or Hibernate subclass of `ProductDto`) therefore renders the page of `ProductDto`. Interfaces are not searched. A model of a class with no registered page is a mistake in the application and fails with an `IllegalArgumentException`, never with a "not found" exception:

```text
No page is registered for CartDto. Register it with page<CartDto>("name").
```

`render(templateName, model)` works as before, for registered and unregistered templates alike. When the template is registered as a page, the model must be an instance of its model class (a subclass is fine):

```kotlin
theme.render("product", ProductDto(product))      // renders the page
theme.render("landing", mapOf("campaign" to "x")) // not registered: any model, no checks
theme.render("product", HomeDto(shop))            // IllegalArgumentException
```

```text
Page 'product' expects ProductDto, but got HomeDto.
```

The model is checked before the template is loaded.

## Missing Templates

Themes are **not** checked against the registered pages when they are created. When the engine registers a new page type, existing themes keep working: the theme decides what it links to in its navigation, so nobody reaches the new page until the theme adds its template.

Rendering a page whose template the theme does not have fails with `SiluetTemplateNotFoundException`, a `SiluetAssetNotFoundException` that carries the `templateName`. It is thrown only when the template being rendered is missing, by `render(model)` and by `render(templateName, model)`, and also for a template name that is not a [valid asset name](/reference/template-configuration#asset-names), e.g. `../admin`. A missing layout, section or component of an existing template is a broken theme, not a missing page, and fails with `SiluetBlueprintException` or `SiluetViewException`. The application can therefore turn `SiluetTemplateNotFoundException` into a 404 page:

```kotlin
try {
    call.respondText(theme.render(slug, model), ContentType.Text.Html)
} catch (e: SiluetTemplateNotFoundException) {
    call.respond(HttpStatusCode.NotFound)
}
```

There is no fallback to another template or another theme. A page rendered with the wrong template would look broken without any error, which is harder to notice than a 404. If your themes should share templates, give them an [asset loader](/reference/extending#custom-asset-loaders) that falls back to a base theme.

### Links Built by the Application

Links in a theme point only at pages the theme has. Links your application builds itself do not go through the theme: sitemaps, e-mails, redirects. Check them with `hasPage`:

```kotlin
if(theme.hasPage<ProductDto>()) {
    sitemap.add(productUrl(product))
}

theme.hasPage("pages/content") // also for templates that are not registered as pages
```

* `hasPage(templateName)` returns `false` for a missing template and for a name that is not a valid asset name.
* `hasPage<T>()` and `hasPage(modelClass)` find the page like `render(model)`, and fail with `IllegalArgumentException` for a class without a registered page.
* A template that exists but is invalid fails with `SiluetBlueprintException`: a broken page is not a page the theme supports.

A template found once stays in the theme's cache. A missing template is asked for again on every call, so a template added to the theme later is found without [invalidating](/guide/themes#picking-up-changes) the cache.

`missingPages()` lists the registered pages whose template a theme does not have, in registration order, e.g. to show a merchant in a theme editor which pages their theme still lacks:

```kotlin
theme.missingPages().forEach { page ->
    println("Missing template: templates/${page.templateName}.json")
}
```
