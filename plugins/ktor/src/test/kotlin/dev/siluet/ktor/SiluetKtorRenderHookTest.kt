package dev.siluet.ktor

import dev.siluet.Siluet
import dev.siluet.ktor.support.InMemoryAssetLoader
import dev.siluet.render.RenderContext
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.request.uri
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import org.junit.jupiter.api.Test
import java.util.Locale
import kotlin.test.assertEquals

/**
 * `contextBuilder { call -> ... }` sets render options for every call, e.g. render-level global objects from the
 * session. It runs after the locale and time zone resolvers and before the `contextBuilder` of `respondSiluet`, so
 * the call can still change what the hook set; a global object registered by both fails like any duplicate.
 */
class SiluetKtorRenderHookTest {

    private val siluet = Siluet { defaultLocale = Locale.ENGLISH }

    private val theme = siluet.theme {
        assetLoader = InMemoryAssetLoader(
            mapOf(
                "templates/home.json" to """{ "layout": "main" }""",
                "layouts/main.html" to """<p>{{ ${'$'}path }}</p>@component("badge")""",
                "components/badge.html" to "<b>{{ \$path }}</b>",
                "templates/greeting.json" to """{ "layout": "greeting" }""",
                "layouts/greeting.html" to """{{ "greeting" | t }}""",
                "locales/en.json" to """{ "greeting": "Hello" }""",
                "locales/pl.json" to """{ "greeting": "Cześć" }""",
            )
        )
    }

    private fun ApplicationTestBuilder.app(hook: RenderContext.Builder.(call: ApplicationCall) -> Unit) {
        install(SiluetKtor) {
            engine = siluet
            theme = this@SiluetKtorRenderHookTest.theme
            contextBuilder(hook)
        }
        install(StatusPages) {
            exception<IllegalArgumentException> { call, cause ->
                call.respondText(cause.message.orEmpty(), status = HttpStatusCode.InternalServerError)
            }
        }
        routing {
            get("/home") { call.respondSiluet("home", emptyMap<String, Any>()) }
            get("/duplicate") { call.respondSiluet("home", emptyMap<String, Any>()) { global("path", "route") } }
            get("/greeting") { call.respondSiluet("greeting", emptyMap<String, Any>()) }
            get("/greeting-en") { call.respondSiluet("greeting", emptyMap<String, Any>()) { locale = Locale.ENGLISH } }
        }
    }

    @Test
    fun `global objects set by the hook are readable in layouts and components`() = testApplication {
        app { call -> global("path", call.request.uri) }

        assertEquals("<p>/home</p><b>/home</b>", client.get("/home").bodyAsText())
    }

    @Test
    fun `hook runs for every call`() = testApplication {
        var calls = 0
        app { call ->
            calls++
            global("path", call.request.uri)
        }

        client.get("/home")
        client.get("/home")

        assertEquals(2, calls)
    }

    @Test
    fun `global object set by both the hook and the call fails`() = testApplication {
        app { global("path", "hook") }

        val response = client.get("/duplicate")

        assertEquals(HttpStatusCode.InternalServerError, response.status)
        assertEquals("Global object 'path' is already registered in this render.", response.bodyAsText())
    }

    @Test
    fun `hook locale wins over the locale resolver`() = testApplication {
        app { locale = Locale.of("pl") }

        assertEquals("Cześć", client.get("/greeting") { header(HttpHeaders.AcceptLanguage, "en") }.bodyAsText())
    }

    @Test
    fun `locale of the call wins over the hook`() = testApplication {
        app { locale = Locale.of("pl") }

        assertEquals("Hello", client.get("/greeting-en").bodyAsText())
    }
}
