package dev.siluet.ktor

import dev.siluet.Siluet
import dev.siluet.ktor.support.InMemoryAssetLoader
import dev.siluet.security.annotation.SiluetModel
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.withCharset
import io.ktor.server.response.respond
import io.ktor.server.routing.get
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import org.junit.jupiter.api.Test
import java.util.Locale
import kotlin.test.assertEquals

@SiluetModel
class KtorContentPage(val name: String)

/**
 * `call.respond(SiluetContent(...))` renders like `respondSiluet`, following the convention of Ktor's other template
 * plugins: with a template name or by the page of the model's class, with the status given to `respond` and its own
 * render options. The response is always `text/html; charset=utf-8`.
 */
class SiluetContentTest {

    private val siluet = Siluet {
        defaultLocale = Locale.ENGLISH
        page<KtorContentPage>("page")
    }

    private val theme = siluet.theme {
        assetLoader = InMemoryAssetLoader(
            mapOf(
                "templates/home.json" to """{ "layout": "main" }""",
                "layouts/main.html" to """<p>{{ "greeting" | t }}, {{ name }}</p>""",
                "templates/page.json" to """{ "layout": "main" }""",
                "locales/en.json" to """{ "greeting": "Hello" }""",
                "locales/pl.json" to """{ "greeting": "Cześć" }""",
            )
        )
    }

    private val html = ContentType.Text.Html.withCharset(Charsets.UTF_8)

    private fun ApplicationTestBuilder.app() {
        install(SiluetKtor) {
            engine = siluet
            theme = this@SiluetContentTest.theme
        }
    }

    @Test
    fun `content with a template renders it as html`() = testApplication {
        app()
        routing {
            get("/") { call.respond(SiluetContent("home", mapOf("name" to "Ann"))) }
        }

        val response = client.get("/")

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals(html, response.contentType())
        assertEquals("<p>Hello, Ann</p>", response.bodyAsText())
    }

    @Test
    fun `content renders the same as respondSiluet`() = testApplication {
        app()
        routing {
            get("/content") { call.respond(SiluetContent("home", mapOf("name" to "Ann"))) }
            get("/respond") { call.respondSiluet("home", mapOf("name" to "Ann")) }
        }

        assertEquals(client.get("/respond").bodyAsText(), client.get("/content").bodyAsText())
    }

    @Test
    fun `content with a model renders the page of its class`() = testApplication {
        app()
        routing {
            get("/") { call.respond(SiluetContent(KtorContentPage("Ann"))) }
        }

        assertEquals("<p>Hello, Ann</p>", client.get("/").bodyAsText())
    }

    @Test
    fun `content takes the status given to respond`() = testApplication {
        app()
        routing {
            get("/") { call.respond(HttpStatusCode.NotFound, SiluetContent("home", mapOf("name" to "Ann"))) }
        }

        val response = client.get("/")

        assertEquals(HttpStatusCode.NotFound, response.status)
        assertEquals("<p>Hello, Ann</p>", response.bodyAsText())
    }

    @Test
    fun `content uses the locale of the call and its own render options`() = testApplication {
        app()
        routing {
            get("/header") { call.respond(SiluetContent("home", mapOf("name" to "Ann"))) }
            get("/own") {
                call.respond(SiluetContent("home", mapOf("name" to "Ann")) { locale = Locale.ENGLISH })
            }
        }

        assertEquals("<p>Cześć, Ann</p>", client.get("/header") { header(HttpHeaders.AcceptLanguage, "pl") }.bodyAsText())
        assertEquals("<p>Hello, Ann</p>", client.get("/own") { header(HttpHeaders.AcceptLanguage, "pl") }.bodyAsText())
    }
}
