package dev.siluet.ktor

import dev.siluet.Siluet
import dev.siluet.ktor.support.CountingAssetLoader
import dev.siluet.ktor.support.InMemoryAssetLoader
import dev.siluet.theme.SiluetTheme
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.server.plugins.NotFoundException
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import org.junit.jupiter.api.Test
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertSame

/**
 * Themes are resolved per call with `themeKey` and created once per key with `themeFactory`, also when several calls
 * need a new theme at once. A failing factory is not kept, a `null` key responds with 404, at most `maxThemes` themes
 * are kept (the least recently used is dropped), and `siluetThemes` reads, clears and drops themes.
 */
class SiluetKtorThemesTest {

    private val siluet = Siluet { defaultLocale = Locale.ENGLISH }

    /** Factory calls per key. */
    private val created = ConcurrentHashMap<String, AtomicInteger>()

    private val loaders = ConcurrentHashMap<String, CountingAssetLoader>()

    private fun createdCount(key: String) = created[key]?.get() ?: 0

    private fun theme(key: String): SiluetTheme {
        created.computeIfAbsent(key) { AtomicInteger() }.incrementAndGet()
        val loader = CountingAssetLoader(
            InMemoryAssetLoader(
                mapOf(
                    "templates/home.json" to """{ "layout": "main" }""",
                    "layouts/main.html" to "<p>$key</p>",
                )
            )
        )
        loaders[key] = loader
        return siluet.theme { assetLoader = loader }
    }

    /** Installs the plugin with the tenant taken from the `tenant` query parameter, and a route rendering `home`. */
    private fun ApplicationTestBuilder.tenantApplication(
        maxThemes: Int = 1000,
        factory: suspend (String, Siluet) -> SiluetTheme = { key, _ -> theme(key) },
        routes: Route.() -> Unit = {},
    ) {
        install(SiluetKtor) {
            engine = siluet
            this.maxThemes = maxThemes
            themeKey { call -> call.request.queryParameters["tenant"] }
            themeFactory(factory)
        }
        routing {
            get("/") { call.respondSiluet("home", emptyMap<String, Any>()) }
            routes()
        }
    }

    private suspend fun ApplicationTestBuilder.page(tenant: String): String =
        client.get("/?tenant=$tenant").bodyAsText()

    // --- creating ----------------------------------------------------------------------------------

    @Test
    fun `theme of a key is created once and reused`() = testApplication {
        tenantApplication()

        assertEquals("<p>a</p>", page("a"))
        assertEquals("<p>a</p>", page("a"))
        assertEquals(1, createdCount("a"))
    }

    @Test
    fun `each key gets its own theme`() = testApplication {
        tenantApplication()

        assertEquals("<p>a</p>", page("a"))
        assertEquals("<p>b</p>", page("b"))
        assertEquals(1, createdCount("a"))
        assertEquals(1, createdCount("b"))
    }

    @Test
    fun `concurrent first calls of a key create its theme once`() = testApplication {
        tenantApplication(factory = { key, _ ->
            delay(200)
            theme(key)
        })

        val pages = coroutineScope {
            List(10) { async { page("a") } }.awaitAll()
        }

        assertEquals(List(10) { "<p>a</p>" }, pages)
        assertEquals(1, createdCount("a"))
    }

    @Test
    fun `factory receives the key and the engine`() = testApplication {
        var received: Pair<String, Siluet>? = null
        tenantApplication(factory = { key, engine ->
            received = key to engine
            theme(key)
        })

        page("shop-42")

        assertEquals("shop-42", received?.first)
        assertSame(siluet, received?.second)
    }

    // --- failures ----------------------------------------------------------------------------------

    @Test
    fun `null key responds with 404 without calling the factory`() = testApplication {
        tenantApplication()

        val response = client.get("/")

        assertEquals(HttpStatusCode.NotFound, response.status)
        assertEquals(emptyMap<String, AtomicInteger>(), created.toMap())
    }

    @Test
    fun `failing factory is not kept and the next call tries again`() = testApplication {
        val attempts = AtomicInteger()
        tenantApplication(factory = { key, _ ->
            if (attempts.incrementAndGet() == 1) throw NotFoundException("No shop '$key'")
            theme(key)
        })

        assertEquals(HttpStatusCode.NotFound, client.get("/?tenant=a").status)
        assertEquals("<p>a</p>", page("a"))
        assertEquals(2, attempts.get())
    }

    // --- one theme per call ------------------------------------------------------------------------

    @Test
    fun `theme key is resolved once per call`() = testApplication {
        val keyCalls = AtomicInteger()
        install(SiluetKtor) {
            engine = siluet
            themeKey { keyCalls.incrementAndGet(); "a" }
            themeFactory { key, _ -> theme(key) }
        }
        routing {
            get("/") {
                val first = call.siluetTheme()
                val second = call.siluetTheme()
                assertSame(first, second)
                call.respondSiluet("home", emptyMap<String, Any>())
            }
        }

        assertEquals("<p>a</p>", client.get("/").bodyAsText())
        assertEquals(1, keyCalls.get())
    }

    // --- siluetThemes ------------------------------------------------------------------------------

    @Test
    fun `get returns a created theme and never creates one`() = testApplication {
        tenantApplication(routes = {
            get("/peek") { call.respondText((call.application.siluetThemes["a"] != null).toString()) }
        })

        assertEquals("false", client.get("/peek").bodyAsText())
        assertEquals(0, createdCount("a"))

        page("a")

        assertEquals("true", client.get("/peek").bodyAsText())
    }

    @Test
    fun `invalidate clears the caches of a theme and keeps it`() = testApplication {
        install(SiluetKtor) {
            engine = siluet
            developmentMode = false
            themeKey { call -> call.request.queryParameters["tenant"] }
            themeFactory { key, _ -> theme(key) }
        }
        routing {
            get("/") { call.respondSiluet("home", emptyMap<String, Any>()) }
            get("/invalidate") {
                call.application.siluetThemes.invalidate("a")
                call.respondText("ok")
            }
        }

        page("a")
        page("a")
        assertEquals(1, loaders.getValue("a").layoutLoads.get())

        client.get("/invalidate")
        page("a")

        assertEquals(2, loaders.getValue("a").layoutLoads.get())
        assertEquals(1, createdCount("a"))
    }

    @Test
    fun `remove drops a theme and the next call creates it again`() = testApplication {
        val themes = mutableListOf<SiluetTheme>()
        tenantApplication(
            factory = { key, _ -> theme(key).also { themes += it } },
            routes = {
                get("/remove") {
                    call.application.siluetThemes.remove("a")
                    call.respondText("ok")
                }
            },
        )

        page("a")
        client.get("/remove")
        page("a")

        assertEquals(2, createdCount("a"))
        assertNotSame(themes[0], themes[1])
    }

    @Test
    fun `clear drops all themes`() = testApplication {
        tenantApplication(routes = {
            get("/clear") {
                call.application.siluetThemes.clear()
                call.respondText("ok")
            }
        })

        page("a")
        page("b")
        client.get("/clear")
        page("a")
        page("b")

        assertEquals(2, createdCount("a"))
        assertEquals(2, createdCount("b"))
    }

    @Test
    fun `at most maxThemes themes are kept and the least recently used is dropped`() = testApplication {
        tenantApplication(maxThemes = 2)

        page("a")
        page("b")
        page("a") // "a" is now used more recently than "b"
        page("c") // drops "b"

        page("a")
        assertEquals(1, createdCount("a"))

        page("b")
        assertEquals(2, createdCount("b"))
    }

    @Test
    fun `single theme is used for every call`() = testApplication {
        val single = theme("single")
        install(SiluetKtor) {
            engine = siluet
            theme = single
        }
        routing {
            get("/") {
                assertSame(single, call.siluetTheme())
                call.respondSiluet("home", emptyMap<String, Any>())
            }
        }

        assertEquals("<p>single</p>", client.get("/").bodyAsText())
        assertEquals("<p>single</p>", client.get("/").bodyAsText())
        assertEquals(1, createdCount("single"))
    }
}
