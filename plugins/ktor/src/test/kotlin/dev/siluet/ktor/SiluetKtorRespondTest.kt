package dev.siluet.ktor

import dev.siluet.Siluet
import dev.siluet.ktor.support.InMemoryAssetLoader
import dev.siluet.security.annotation.SiluetModel
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.withCharset
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import io.ktor.server.testing.testApplication
import org.junit.jupiter.api.Test
import java.util.Locale
import kotlin.test.assertEquals

@SiluetModel
class KtorHomeModel(val name: String)

/**
 * `call.respondSiluet(template, model)` renders the template with the theme of the plugin and responds with
 * `text/html; charset=utf-8` and status 200.
 */
class SiluetKtorRespondTest {
    @Test
    fun `respondSiluet renders the template as html`() = testApplication {
        val siluet = Siluet { defaultLocale = Locale.ENGLISH }
        val theme = siluet.theme {
            assetLoader = InMemoryAssetLoader(
                mapOf(
                    "templates/home.json" to """{ "layout": "main" }""",
                    "layouts/main.html" to "<p>Hello {{ name }}</p>",
                )
            )
        }

        install(SiluetKtor) {
            engine = siluet
            this.theme = theme
        }
        routing {
            get("/") { call.respondSiluet("home", KtorHomeModel("Ann")) }
        }

        val response = client.get("/")

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals(ContentType.Text.Html.withCharset(Charsets.UTF_8), response.contentType())
        assertEquals("<p>Hello Ann</p>", response.bodyAsText())
    }
}
