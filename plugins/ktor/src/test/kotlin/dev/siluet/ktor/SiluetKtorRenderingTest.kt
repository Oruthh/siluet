package dev.siluet.ktor

import dev.siluet.Siluet
import dev.siluet.ktor.support.InMemoryAssetLoader
import dev.siluet.security.annotation.SiluetModel
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.routing.get
import io.ktor.server.testing.testApplication
import org.junit.jupiter.api.Test
import java.util.Locale
import kotlin.test.assertEquals

@SiluetModel
class KtorProductPage(val name: String)

/**
 * `respondSiluet(model)` renders the page registered for the class of the model; both forms pass the status and the
 * render options of the call, e.g. the locale, and work in `StatusPages` handlers.
 */
class SiluetKtorRenderingTest {

    private val siluet = Siluet {
        defaultLocale = Locale.ENGLISH
        page<KtorProductPage>("product")
    }

    private val theme = siluet.theme {
        assetLoader = InMemoryAssetLoader(
            mapOf(
                "templates/product.json" to """{ "layout": "product" }""",
                "layouts/product.html" to """<h1>{{ "greeting" | t }}, {{ name }}</h1>""",
                "templates/greeting.json" to """{ "layout": "greeting" }""",
                "layouts/greeting.html" to """<p>{{ "greeting" | t }}</p>""",
                "templates/notFound.json" to """{ "layout": "notFound" }""",
                "layouts/notFound.html" to "<p>Not found</p>",
                "locales/en.json" to """{ "greeting": "Hello" }""",
                "locales/pl.json" to """{ "greeting": "Cześć" }""",
            )
        )
    }

    @Test
    fun `respondSiluet with a model renders the page of its class`() = testApplication {
        install(SiluetKtor) {
            engine = siluet
            theme = this@SiluetKtorRenderingTest.theme
        }
        routing {
            get("/") { call.respondSiluet(KtorProductPage("Helmet")) }
        }

        val response = client.get("/")

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals("<h1>Hello, Helmet</h1>", response.bodyAsText())
    }

    @Test
    fun `respondSiluet responds with the given status`() = testApplication {
        install(SiluetKtor) {
            engine = siluet
            theme = this@SiluetKtorRenderingTest.theme
        }
        routing {
            get("/") { call.respondSiluet("notFound", emptyMap<String, Any>(), status = HttpStatusCode.NotFound) }
        }

        val response = client.get("/")

        assertEquals(HttpStatusCode.NotFound, response.status)
        assertEquals("<p>Not found</p>", response.bodyAsText())
    }

    @Test
    fun `respondSiluet works in a StatusPages handler`() = testApplication {
        install(SiluetKtor) {
            engine = siluet
            theme = this@SiluetKtorRenderingTest.theme
        }
        install(StatusPages) {
            status(HttpStatusCode.NotFound) { call, status ->
                call.respondSiluet("notFound", emptyMap<String, Any>(), status = status)
            }
        }
        routing {
            get("/") { call.respondSiluet(KtorProductPage("Helmet")) }
        }

        val response = client.get("/missing")

        assertEquals(HttpStatusCode.NotFound, response.status)
        assertEquals("<p>Not found</p>", response.bodyAsText())
    }

    @Test
    fun `render options of the call are applied`() = testApplication {
        install(SiluetKtor) {
            engine = siluet
            theme = this@SiluetKtorRenderingTest.theme
        }
        routing {
            get("/en") { call.respondSiluet("greeting", emptyMap<String, Any>()) }
            get("/pl") { call.respondSiluet("greeting", emptyMap<String, Any>()) { locale = Locale.of("pl") } }
        }

        assertEquals("<p>Hello</p>", client.get("/en").bodyAsText())
        assertEquals("<p>Cześć</p>", client.get("/pl").bodyAsText())
    }

    @Test
    fun `render options apply to a page rendered by its model`() = testApplication {
        install(SiluetKtor) {
            engine = siluet
            theme = this@SiluetKtorRenderingTest.theme
        }
        routing {
            get("/") {
                call.respondSiluet(KtorProductPage("Helmet")) { locale = Locale.of("pl") }
            }
        }

        assertEquals("<h1>Cześć, Helmet</h1>", client.get("/").bodyAsText())
    }
}
