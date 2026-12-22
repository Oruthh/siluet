package dev.siluet.ktor

import dev.siluet.Siluet
import dev.siluet.ktor.support.InMemoryAssetLoader
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.routing.get
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import kotlin.test.assertEquals

/**
 * The locale of a call is resolved with `localeResolver`. By default it is the best match of the `Accept-Language`
 * header among the locales of the theme, with quality weights and language fallback (`pl-PL` matches `pl`); with no
 * header, no match or a malformed header the theme's default locale is used. The time zone is resolved with
 * `zoneIdResolver`, by default the system time zone. Values set in the `contextBuilder` of `respondSiluet` win.
 */
class SiluetKtorLocaleTest {

    private val siluet = Siluet { defaultLocale = Locale.ENGLISH }

    private val theme = siluet.theme {
        assetLoader = InMemoryAssetLoader(
            mapOf(
                "templates/home.json" to """{ "layout": "main" }""",
                "layouts/main.html" to """{{ "greeting" | t }}""",
                "templates/time.json" to """{ "layout": "time" }""",
                "layouts/time.html" to """{{ at | date("HH:mm") }}""",
                "locales/en.json" to """{ "greeting": "Hello" }""",
                "locales/pl.json" to """{ "greeting": "Cześć" }""",
                "locales/de.json" to """{ "greeting": "Hallo" }""",
            )
        )
    }

    private val noon = mapOf("at" to Instant.parse("2026-12-22T12:00:00Z"))

    private fun ApplicationTestBuilder.app(config: SiluetKtorConfig.() -> Unit = {}) {
        install(SiluetKtor) {
            engine = siluet
            theme = this@SiluetKtorLocaleTest.theme
            config()
        }
        routing {
            get("/") { call.respondSiluet("home", emptyMap<String, Any>()) }
            get("/pl") { call.respondSiluet("home", emptyMap<String, Any>()) { locale = Locale.of("pl") } }
            get("/time") { call.respondSiluet("time", noon) }
            get("/time-utc") { call.respondSiluet("time", noon) { zoneId = ZoneId.of("UTC") } }
        }
    }

    private suspend fun ApplicationTestBuilder.greeting(acceptLanguage: String?, path: String = "/"): String =
        client.get(path) {
            if (acceptLanguage != null) header(HttpHeaders.AcceptLanguage, acceptLanguage)
        }.bodyAsText()

    // --- default locale resolver -------------------------------------------------------------------

    @Test
    fun `Accept-Language selects a locale of the theme`() = testApplication {
        app()

        assertEquals("Cześć", greeting("pl"))
        assertEquals("Hallo", greeting("de"))
    }

    @Test
    fun `the first available language of the header is used`() = testApplication {
        app()

        assertEquals("Cześć", greeting("fr, pl;q=0.8, en;q=0.5"))
    }

    @Test
    fun `quality weights are respected`() = testApplication {
        app()

        assertEquals("Cześć", greeting("en;q=0.5, pl;q=0.9"))
    }

    @Test
    fun `a regional language falls back to its language`() = testApplication {
        app()

        assertEquals("Cześć", greeting("pl-PL"))
    }

    @Test
    fun `no available language falls back to the theme default`() = testApplication {
        app()

        assertEquals("Hello", greeting("fr, es"))
    }

    @Test
    fun `no header falls back to the theme default`() = testApplication {
        app()

        assertEquals("Hello", greeting(null))
    }

    @Test
    fun `malformed header falls back to the theme default`() = testApplication {
        app()

        val response = client.get("/") { header(HttpHeaders.AcceptLanguage, ";;;q=abc,,") }

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals("Hello", response.bodyAsText())
    }

    @Test
    fun `locale of the call wins over the header`() = testApplication {
        app()

        assertEquals("Cześć", greeting("de", path = "/pl"))
    }

    // --- custom locale resolver --------------------------------------------------------------------

    @Test
    fun `custom locale resolver replaces the header`() = testApplication {
        app {
            localeResolver { call, _ -> call.request.queryParameters["lang"]?.let(Locale::forLanguageTag) }
        }

        assertEquals("Hallo", greeting("pl", path = "/?lang=de"))
    }

    @Test
    fun `custom locale resolver can fall back to Accept-Language`() = testApplication {
        app {
            localeResolver { call, theme ->
                call.request.queryParameters["lang"]?.let(Locale::forLanguageTag) ?: call.acceptLanguageLocale(theme)
            }
        }

        assertEquals("Hallo", greeting("pl", path = "/?lang=de"))
        assertEquals("Cześć", greeting("pl"))
        assertEquals("Hello", greeting(null))
    }

    @Test
    fun `custom locale resolver receives the theme of the call`() = testApplication {
        var received: Set<Locale>? = null
        app {
            localeResolver { _, theme ->
                received = theme.availableLocales()
                null
            }
        }

        assertEquals("Hello", greeting("pl"))
        assertEquals(setOf(Locale.ENGLISH, Locale.of("pl"), Locale.GERMAN), received)
    }

    @Test
    fun `custom locale resolver returning null falls back to the theme default`() = testApplication {
        app { localeResolver { _, _ -> null } }

        assertEquals("Hello", greeting("pl"))
    }

    // --- time zone ---------------------------------------------------------------------------------

    @Test
    fun `zone resolver sets the time zone of the call`() = testApplication {
        app { zoneIdResolver { ZoneId.of("Asia/Tokyo") } }

        assertEquals("21:00", client.get("/time").bodyAsText())
    }

    @Test
    fun `zone resolver returning null keeps the default time zone`() = testApplication {
        app { zoneIdResolver { null } }

        val expected = Instant.parse("2026-12-22T12:00:00Z").atZone(ZoneId.systemDefault())
            .let { "%02d:%02d".format(it.hour, it.minute) }
        assertEquals(expected, client.get("/time").bodyAsText())
    }

    @Test
    fun `time zone of the call wins over the zone resolver`() = testApplication {
        app { zoneIdResolver { ZoneId.of("Asia/Tokyo") } }

        assertEquals("12:00", client.get("/time-utc").bodyAsText())
    }
}
