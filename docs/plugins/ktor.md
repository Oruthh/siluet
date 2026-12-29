# Ktor

The Ktor plugin renders Siluet pages from [Ktor](https://ktor.io/) routes. It finds the theme of every call, picks the reader's locale from `Accept-Language`, renders on a dispatcher meant for blocking work, and responds with `text/html; charset=utf-8`.

```kotlin
install(SiluetKtor) {
    engine = siluet
    theme = siluet.theme { assetLoader = ResourceSiluetAssetLoader("theme") }
}

routing {
    get("/") { call.respondSiluet(HomePage(products)) }
    get("/about") { call.respondSiluet("about", AboutModel()) }
}
```

A complete application, two shops with their own themes, languages and currencies, is in [`examples/ktor-storefront`](https://github.com/Oruthh/siluet/tree/master/examples/ktor-storefront).

## Installation

The plugin is a separate artifact, `siluet-ktor`, released together with `siluet-core` under the same version. It needs Ktor 3 and brings `ktor-server-core` with it. Import `siluet-bom` to keep all Siluet modules on one version:

```kotlin
// build.gradle.kts
dependencies {
    implementation(platform("dev.siluet:siluet-bom:0.0.12"))
    implementation("dev.siluet:siluet-core")
    implementation("dev.siluet:siluet-ktor")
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
        <artifactId>siluet-ktor</artifactId>
    </dependency>
</dependencies>
```

Create the engine once and install the plugin in your application module:

```kotlin
fun Application.module() {
    val siluet = Siluet {
        defaultLocale = Locale.ENGLISH
        page<HomePage>("home")
    }

    install(SiluetKtor) {
        engine = siluet
        theme = siluet.theme { assetLoader = ResourceSiluetAssetLoader("theme") }
    }
}
```

The plugin checks its configuration when the application starts. A missing `engine`, a missing theme, `theme` set together with `themeKey`, or `themeKey` without `themeFactory` fails the start with an `IllegalArgumentException`:

```
SiluetKtor: set 'theme', or 'themeKey' together with 'themeFactory'.
```

## Responding

`respondSiluet` has the same two forms as [`SiluetTheme.render`](/guide/pages): with a template name, or with a model whose class selects its [page](/guide/pages):

```kotlin
get("/products/{id}") {
    val product = products.find(call.parameters["id"]) ?: throw NotFoundException()
    call.respondSiluet(ProductPage(product))
}

get("/about") {
    call.respondSiluet("about", AboutModel())
}
```

Pass `status` for anything other than 200, and `contextBuilder` for the render options of this call, the same block as in `theme.render`:

```kotlin
call.respondSiluet("notFound", NotFoundModel(path), status = HttpStatusCode.NotFound)

call.respondSiluet(ProductPage(product)) {
    locale = Locale.forLanguageTag(user.language)
    global("cart", cart)
}
```

Like Ktor's other template plugins, the page can also be a response body. `call.respond(SiluetContent(...))` renders exactly like `respondSiluet`, with the status given to `respond`:

```kotlin
call.respond(HttpStatusCode.NotFound, SiluetContent("notFound", NotFoundModel(path)))
```

The response is always `text/html; charset=utf-8`.

## One Theme per Tenant

When every shop has its own theme, replace `theme` with `themeKey` and `themeFactory`. `themeKey` tells the plugin which theme a call needs, and `themeFactory` creates the theme of a key the first time a call needs it:

```kotlin
install(SiluetKtor) {
    engine = siluet
    themeKey { call -> shops.findByHost(call.request.host())?.id?.toString() }
    themeFactory { key, siluet ->
        val shop = shops.get(key.toLong())
        siluet.theme {
            assetLoader = DatabaseAssetLoader(repository, shop.themeId)
            defaultLocale = Locale.forLanguageTag(shop.defaultLanguage)
        }
    }
}
```

The plugin keeps the themes it created, so every theme is created once and parses its views once, as described in [Themes & Caching](/guide/themes#one-theme-per-tenant):

- `themeKey` runs once per call. Later calls of `call.siluetTheme()` in the same call, e.g. in a `StatusPages` handler, return the same theme.
- When `themeKey` returns `null`, the call responds with 404 and no theme is created.
- When several calls need a new theme at the same time, the factory runs once and all of them wait for that theme.
- A factory that throws is not kept, so the next call tries again. Throw `NotFoundException` for a key that has no theme to respond with 404.
- At most `maxThemes` themes are kept (1000 by default). When a new theme goes over the limit, the least recently used one is dropped, and created again by the next call that needs it.

::: warning Trust the key
The key decides whose templates are rendered. Take it from your own data, such as your lookup of the host name or the signed-in user, not straight from a header or parameter that a client can set to any value.
:::

### Changing Themes

`application.siluetThemes` reads and drops the kept themes, e.g. after a shop edited its theme in your admin panel:

```kotlin
// the shop edited its templates: parse them again on the next render, keep the theme
application.siluetThemes.invalidate(shopId)

// the shop changed settings that its theme was created with, or was deleted
application.siluetThemes.remove(shopId)

// drop all themes
application.siluetThemes.clear()
```

| Function | Description |
| :--- | :--- |
| `siluetThemes[key]` | The theme of a key, or `null` if it is not created yet. Never creates a theme. |
| `invalidate(key)` | Clears the caches of the theme and keeps it. |
| `remove(key)` | Drops the theme; the next call that needs it creates it again with the factory. |
| `clear()` | Drops all themes. |

`call.siluetTheme()` returns the theme of the current call, e.g. to read `theme.availableLocales()` for a language switcher.

## Locale and Time Zone

By default the locale of a call is the best match of its `Accept-Language` header among the locales the theme has translations for, with quality weights and language fallback: `pl-PL` matches `pl`, and `fr, pl;q=0.8` picks `pl` when the theme has no French. Without the header, without a match, or with a malformed header, the theme's `defaultLocale` is used.

Replace the default with `localeResolver`, e.g. to take the language from the user's profile or from the URL. It also gets the theme of the call; return `null` for the theme's default. `call.acceptLanguageLocale(theme)` is the default resolver, so your own can fall back to the header:

```kotlin
install(SiluetKtor) {
    // ...
    localeResolver { call, theme ->
        call.sessions.get<UserSession>()?.language?.let(Locale::forLanguageTag)
            ?: call.acceptLanguageLocale(theme)
    }
    zoneIdResolver { call ->
        call.sessions.get<UserSession>()?.timeZone?.let(ZoneId::of)
    }
}
```

`zoneIdResolver` sets the time zone of [date filters](/reference/filters); without it, or when it returns `null`, the system time zone is used.

## Pagination

[`@paginate`](/reference/directives#paginate) with `pageParamName` works without any setup. The plugin gives every render the query parameters of the call, so the page number is read from the address and links to other pages keep the other parameters:

```html
@paginate(products as page by 12, pageParamName = "products") {
    ...
    @if(page.nextUrl) {
        <a href="{{ page.nextUrl }}">Next</a>
    }
}
```

On `/bikes?color=red&products=2` the link is `?color=red&products=3`.

For addresses of another shape, set your own [`PaginationRequest`](/reference/directives#page-numbers-from-the-request) as `pagination`, for every call or for a single one:

```kotlin
get("/bikes/page/{page}") {
    call.respondSiluet(BikesPage(bikes)) {
        pagination = PathPaginationRequest("/bikes", call.parameters["page"]?.toIntOrNull())
    }
}
```

## Options for Every Call

`contextBuilder` in the plugin configuration sets render options for every call, e.g. [global objects](/reference/extending#global-objects) that every layout needs:

```kotlin
install(SiluetKtor) {
    // ...
    contextBuilder { call ->
        global("currentPath", call.request.path())
        global("user", call.sessions.get<UserSession>()?.let(::UserView))
    }
}
```

```html
<nav data-path="{{ $currentPath }}">
    @if($user) {
        <a href="/account">{{ $user.firstName }}</a>
    }
</nav>
```

The render options of a call are applied in this order, so each step can change what the previous one set:

1. `localeResolver`, `zoneIdResolver` and the query parameters for [pagination](#pagination);
2. `contextBuilder` from the plugin configuration;
3. `contextBuilder` of `respondSiluet` or `SiluetContent`.

A global object registered both in the plugin's `contextBuilder` and in the call fails the render like any other [duplicate](/reference/extending#global-objects).

## Errors

Rendering errors are thrown from `respondSiluet`, so you handle them with [`StatusPages`](https://ktor.io/docs/server-status-pages.html) like any other exception. `respondSiluet` works inside its handlers too, so error pages can be Siluet templates of the same theme:

```kotlin
install(StatusPages) {
    exception<SiluetException> { call, cause ->
        call.application.log.error("Render failed", cause)
        call.respondSiluet("error", ErrorModel(), status = HttpStatusCode.InternalServerError)
    }
    status(HttpStatusCode.NotFound) { call, status ->
        call.respondSiluet("notFound", NotFoundModel(call.request.path()), status = status)
    }
}
```

See [Error Handling](/reference/errors) for the exceptions Siluet throws.

## Development Mode

In development mode the plugin helps while you write templates:

- The caches of the theme are cleared before every render, so an edited template shows on the next call without restarting the application.
- A `SiluetException` responds with an HTML page that shows its message and the location in the template, with status 500, instead of being thrown.

```
Siluet error

Filter 'boom' failed: <script>alert(1)</script> at memory:layouts/broken.html:1:14
```

The message is escaped on the page, so values from the model shown in an error can't run as HTML.

The plugin follows Ktor's [development mode](https://ktor.io/docs/server-development-mode.html) unless you set `developmentMode` yourself. Keep it off in production: parsing every view on every call is slow, and the error page shows the details of your templates.

::: tip Tests
Ktor's `testApplication` runs in development mode, so tests that count how often views are loaded, or that expect errors in `StatusPages`, set `developmentMode = false`.
:::

## Configuration

```kotlin
install(SiluetKtor) {
    engine = siluet
    theme = siluet.theme { assetLoader = ResourceSiluetAssetLoader("theme") }
    dispatcher = Dispatchers.IO
    developmentMode = false
}
```

| Option | Description | Default |
| :--- | :--- | :--- |
| `engine` | The engine the themes are created from. | required |
| `theme` | The single theme used for every call. Set either this or `themeKey` with `themeFactory`. | – |
| `themeKey { call -> }` | The theme key of a call; `null` responds with 404. | – |
| `themeFactory { key, siluet -> }` | Creates the theme of a key the first time a call needs it. | – |
| `maxThemes` | How many themes created by `themeFactory` are kept. | `1000` |
| `localeResolver { call, theme -> }` | The locale of a call; `null` uses the theme's `defaultLocale`. | `Accept-Language` |
| `zoneIdResolver { call -> }` | The time zone of a call; `null` uses the system time zone. | system time zone |
| `contextBuilder { call -> }` | Render options for every call, e.g. global objects. | – |
| `dispatcher` | The dispatcher themes are created and templates rendered on. Asset loaders often read files or databases blocking, so the render doesn't run on Ktor's request threads. | `Dispatchers.IO` |
| `developmentMode` | Clear caches before every render and show errors as a page. | Ktor's `developmentMode` |
