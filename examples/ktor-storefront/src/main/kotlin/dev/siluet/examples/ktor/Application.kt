package dev.siluet.examples.ktor

import dev.siluet.Siluet
import dev.siluet.exception.SiluetException
import dev.siluet.ktor.SiluetKtor
import dev.siluet.ktor.acceptLanguageLocale
import dev.siluet.ktor.respondSiluet
import dev.siluet.loader.FileSystemSiluetAssetLoader
import dev.siluet.loader.ResourceSiluetAssetLoader
import dev.siluet.money.MoneyPlugin
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.install
import io.ktor.server.application.log
import io.ktor.server.engine.embeddedServer
import io.ktor.server.http.content.staticFiles
import io.ktor.server.http.content.staticResources
import io.ktor.server.netty.Netty
import io.ktor.server.plugins.NotFoundException
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.request.host
import io.ktor.server.request.path
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import java.nio.file.Path
import java.util.Locale

fun main() {
    embeddedServer(Netty, port = 8080, module = Application::storefront).start(wait = true)
}

fun Application.storefront() {
    val shops = ShopDirectory()

    // In development, `./gradlew run` passes the directory of the theme sources: templates, translations and CSS are
    // then read from disk, so an edit shows on the next request. Otherwise they come from the classpath.
    val themeSources: Path? = System.getProperty("storefront.themes")
        ?.takeIf { developmentMode }
        ?.let { Path.of(it) }

    // 1. The engine: created once, shared by all shops.
    //    Filters, plugins and the pages with their models are registered here.
    val siluet = Siluet {
        defaultLocale = Locale.ENGLISH
        install(MoneyPlugin)

        page<HomePage>("home")
        page<ProductPage>("product")
        page<NotFoundPage>("notFound")
    }

    // 2. The plugin: one theme per shop, created on the first call to that shop and kept.
    install(SiluetKtor) {
        engine = siluet

        // The key comes from our own lookup of the host, never straight from the request.
        themeKey { call -> shops.findByHost(call.request.host())?.id }

        themeFactory { shopId, siluet ->
            val shop = shops.get(shopId)
            siluet.theme {
                // Each shop has its own templates, translations and CSS in resources/themes/<id>.
                // A real platform would load them from a database or object storage instead.
                assetLoader = if (themeSources != null) {
                    // Errors show the full path of the file, so the IDE can open it.
                    FileSystemSiluetAssetLoader(themeSources.resolve(shop.id), absoluteSourceNames = true)
                } else {
                    ResourceSiluetAssetLoader("themes/${shop.id}")
                }
                defaultLocale = shop.defaultLocale
                global("shop", ShopView(shop))
            }
        }

        // `?lang=pl` wins; otherwise the browser's Accept-Language; otherwise the shop's default language.
        localeResolver { call, theme ->
            call.request.queryParameters["lang"]
                ?.let(Locale::forLanguageTag)
                ?.takeIf { it in theme.availableLocales() }
                ?: call.acceptLanguageLocale(theme)
        }

        // Available in every template as `$path`, e.g. for the language switcher.
        contextBuilder { call ->
            global("path", call.request.path())
        }
    }

    install(StatusPages) {
        exception<NotFoundException> { call, _ -> respondNotFound(call, shops) }
        status(HttpStatusCode.NotFound) { call, _ -> respondNotFound(call, shops) }

        // Outside development mode, rendering errors end up here.
        exception<SiluetException> { call, cause ->
            call.application.log.error("Rendering ${call.request.path()} failed", cause)
            call.respondText("Something went wrong.", status = HttpStatusCode.InternalServerError)
        }
    }

    // 3. Routes: each page is rendered from its model; the plugin finds the template, theme and locale.
    routing {
        // Static files of each theme, e.g. /assets/aurora/style.css from resources/themes/aurora/assets.
        shops.all.forEach { shop ->
            if (themeSources != null) {
                staticFiles("/assets/${shop.id}", themeSources.resolve("${shop.id}/assets").toFile())
            } else {
                staticResources("/assets/${shop.id}", "themes/${shop.id}/assets")
            }
        }

        get("/") {
            val shop = call.shop(shops)
            call.respondSiluet(HomePage(shops.products(shop).map(::ProductCard)))
        }

        get("/products/{slug}") {
            val shop = call.shop(shops)
            val product = shops.product(shop, call.parameters["slug"].orEmpty()) ?: throw NotFoundException()
            call.respondSiluet(ProductPage(ProductDetail(product)))
        }
    }
}

private fun ApplicationCall.shop(shops: ShopDirectory): Shop =
    shops.findByHost(request.host()) ?: throw NotFoundException()

private suspend fun respondNotFound(call: ApplicationCall, shops: ShopDirectory) {
    if (shops.findByHost(call.request.host()) == null) {
        // Not one of our shops: there is no theme to render a page with.
        call.respondText(
            "No shop here. Try http://aurora.localhost:8080 or http://nord.localhost:8080",
            status = HttpStatusCode.NotFound,
        )
    } else {
        call.respondSiluet(NotFoundPage(call.request.path()), status = HttpStatusCode.NotFound)
    }
}
