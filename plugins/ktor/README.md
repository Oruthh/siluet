# Module siluet-ktor

[Ktor](https://ktor.io/) integration for [Siluet](https://siluet.dev/).

Installs the `SiluetKtor` plugin, which finds the theme of every call and renders templates with `call.respondSiluet`.
Themes are created once per key, e.g. per tenant, and kept until the application drops them.

```kotlin
install(SiluetKtor) {
    engine = siluet
    themeKey { call -> tenants.idForHost(call.request.host()) }
    themeFactory { key, siluet ->
        siluet.theme { assetLoader = DatabaseAssetLoader(repository, key) }
    }
}

routing {
    get("/") { call.respondSiluet(HomePage(products)) }
    get("/about") { call.respondSiluet("about", AboutModel()) }
}
```
