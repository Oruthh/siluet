package dev.siluet.ktor

import dev.siluet.Siluet
import dev.siluet.ktor.support.InMemoryAssetLoader
import dev.siluet.pagination.PaginationRequest
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.server.routing.get
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import org.junit.jupiter.api.Test
import java.util.Locale
import kotlin.test.assertEquals

/**
 * `pageParamName` works without any configuration: the page comes from the query parameter of the call with that name,
 * and links keep the other parameters. A `PaginationRequest` set in a `contextBuilder` wins.
 */
class SiluetKtorPaginationTest {

    private val siluet = Siluet { defaultLocale = Locale.ENGLISH }

    private val theme = siluet.theme {
        assetLoader = InMemoryAssetLoader(
            mapOf(
                "templates/list.json" to """{ "layout": "list" }""",
                "layouts/list.html" to
                    """@paginate(items as p by 1, pageParamName = "reviews") {<a href="{{ p.nextUrl }}">{{ p.currentPage }}</a>}""",
            )
        )
    }

    private val model = mapOf("items" to (1..9).toList())

    private val pathRequest = object : PaginationRequest {
        override fun page(name: String): Int = 5
        override fun url(name: String, page: Int): String = "/$name/$page"
    }

    private fun ApplicationTestBuilder.app(config: SiluetKtorConfig.() -> Unit = {}) {
        install(SiluetKtor) {
            engine = siluet
            theme = this@SiluetKtorPaginationTest.theme
            config()
        }
        routing {
            get("/list") { call.respondSiluet("list", model) }
            get("/custom") { call.respondSiluet("list", model) { pagination = pathRequest } }
        }
    }

    @Test
    fun `page is read from the query of the call`() = testApplication {
        app()

        assertEquals("""<a href="?reviews=3">2</a>""", client.get("/list?reviews=2").bodyAsText())
    }

    @Test
    fun `call without the parameter shows the first page`() = testApplication {
        app()

        assertEquals("""<a href="?reviews=2">1</a>""", client.get("/list").bodyAsText())
        assertEquals("""<a href="?reviews=2">1</a>""", client.get("/list?reviews=abc").bodyAsText())
    }

    @Test
    fun `links keep and encode the other parameters of the call`() = testApplication {
        app()

        assertEquals(
            """<a href="?q=a%26b&amp;color=red&amp;color=blue&amp;reviews=3">2</a>""",
            client.get("/list?q=a%26b&reviews=2&color=red&color=blue").bodyAsText()
        )
    }

    @Test
    fun `pagination of the hook replaces the query`() = testApplication {
        app { contextBuilder { pagination = pathRequest } }

        assertEquals("""<a href="/reviews/6">5</a>""", client.get("/list?reviews=2").bodyAsText())
    }

    @Test
    fun `pagination of the call replaces the query`() = testApplication {
        app()

        assertEquals("""<a href="/reviews/6">5</a>""", client.get("/custom?reviews=2").bodyAsText())
    }
}
