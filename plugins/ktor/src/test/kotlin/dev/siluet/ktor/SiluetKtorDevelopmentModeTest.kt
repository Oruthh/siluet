package dev.siluet.ktor

import dev.siluet.Siluet
import dev.siluet.exception.SiluetException
import dev.siluet.ktor.support.InMemoryAssetLoader
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import org.junit.jupiter.api.Test
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * In development mode (`developmentMode = true`, or Ktor's development mode when it is not set) the caches of the
 * theme are cleared before every render, so edited templates show on the next call, and a Siluet error responds with
 * an HTML page showing the message and its location, escaped. Outside development mode templates stay cached and
 * errors are thrown, so `StatusPages` can handle them.
 */
class SiluetKtorDevelopmentModeTest {

    private val assets = mutableMapOf(
        "templates/home.json" to """{ "layout": "main" }""",
        "layouts/main.html" to "<p>first</p>",
        "templates/broken.json" to """{ "layout": "broken" }""",
        "layouts/broken.html" to "<p>{{ name | boom }}</p>",
    )

    private val siluet = Siluet {
        defaultLocale = Locale.ENGLISH
        filter<String>("boom") {
            apply { _, _ -> error("<script>alert(1)</script>") }
        }
    }

    private val theme = siluet.theme { assetLoader = InMemoryAssetLoader(assets) }

    private fun ApplicationTestBuilder.app(development: Boolean) {
        install(SiluetKtor) {
            engine = siluet
            theme = this@SiluetKtorDevelopmentModeTest.theme
            developmentMode = development
        }
        install(StatusPages) {
            exception<SiluetException> { call, cause ->
                call.respondText("handled: ${cause::class.simpleName}", status = HttpStatusCode.InternalServerError)
            }
        }
        routing {
            get("/") { call.respondSiluet("home", emptyMap<String, Any>()) }
            get("/broken") { call.respondSiluet("broken", mapOf("name" to "Ann")) }
        }
    }

    // --- caching -----------------------------------------------------------------------------------

    @Test
    fun `edited template shows on the next call in development mode`() = testApplication {
        app(development = true)

        assertEquals("<p>first</p>", client.get("/").bodyAsText())
        assets["layouts/main.html"] = "<p>second</p>"

        assertEquals("<p>second</p>", client.get("/").bodyAsText())
    }

    @Test
    fun `templates stay cached outside development mode`() = testApplication {
        app(development = false)

        assertEquals("<p>first</p>", client.get("/").bodyAsText())
        assets["layouts/main.html"] = "<p>second</p>"

        assertEquals("<p>first</p>", client.get("/").bodyAsText())
    }

    // --- errors ------------------------------------------------------------------------------------

    @Test
    fun `error responds with an error page in development mode`() = testApplication {
        app(development = true)

        val response = client.get("/broken")
        val body = response.bodyAsText()

        assertEquals(HttpStatusCode.InternalServerError, response.status)
        assertEquals(ContentType.Text.Html, response.contentType()?.withoutParameters())
        assertTrue(body.contains("Filter 'boom' failed"), "Missing message in: $body")
        assertTrue(body.contains("memory:layouts/broken.html:1:"), "Missing location in: $body")
    }

    @Test
    fun `error page escapes the message`() = testApplication {
        app(development = true)

        val body = client.get("/broken").bodyAsText()

        assertTrue(body.contains("&lt;script&gt;alert(1)&lt;/script&gt;"), "Message not escaped in: $body")
        assertFalse(body.contains("<script>alert(1)</script>"), "Raw script in: $body")
    }

    @Test
    fun `error is thrown to StatusPages outside development mode`() = testApplication {
        app(development = false)

        val response = client.get("/broken")

        assertEquals(HttpStatusCode.InternalServerError, response.status)
        assertEquals("handled: SiluetViewException", response.bodyAsText())
    }
}
