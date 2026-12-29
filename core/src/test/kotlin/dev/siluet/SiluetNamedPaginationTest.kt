package dev.siluet

import dev.siluet.exception.SiluetViewException
import dev.siluet.pagination.PaginationContext
import dev.siluet.pagination.PaginationRequest
import dev.siluet.pagination.PaginationSource
import dev.siluet.pagination.QueryPaginationRequest
import dev.siluet.support.InMemorySiluetAssetLoader
import org.junit.jupiter.api.Test
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * `@paginate(items as page by 10, pageParamName = "reviews")` takes the page number from the `PaginationRequest` of the
 * render, which also gives the addresses of other pages: `previousUrl`, `nextUrl` and `links`. Several paginations on
 * one page are told apart by their parameters.
 */
class SiluetNamedPaginationTest {

    private fun render(
        view: String,
        request: PaginationRequest?,
        model: Map<String, Any?> = emptyMap(),
        strict: Boolean = false,
        assets: Map<String, String> = emptyMap(),
    ): String =
        Siluet {
            defaultLocale = Locale.ENGLISH
            strictMode = strict
        }.theme {
            assetLoader = InMemorySiluetAssetLoader(
                mapOf("templates/home.json" to """{ "layout": "main" }""", "layouts/main.html" to view) + assets
            )
        }.render("home", mapOf("items" to (1..9).toList()) + model) {
            pagination = request
        }.replace(Regex("\\s+"), " ").trim()

    private fun query(vararg parameters: Pair<String, String>): PaginationRequest =
        QueryPaginationRequest(parameters.associate { (name, value) -> name to listOf(value) })

    private fun renderError(view: String, request: PaginationRequest?, model: Map<String, Any?> = emptyMap()): SiluetViewException =
        assertFailsWith<SiluetViewException>("No error for:\n$view") { render(view, request, model) }

    /** Links of a list of [pages] pages, e.g. `1 [2] 3 … 9`. */
    private fun links(current: Int, pages: Int): String =
        render(
            """@paginate(items as p by 1, pageParamName = "r") {
                @for(link in p.links) {
                    @if(link.gap) { … } @else { @if(link.current) { [{{ link.number }}] } @else { {{ link.number }} } }
                }
            }""",
            query("r" to "$current"),
            mapOf("items" to (1..pages).toList()),
        )

    // --- page number -----------------------------------------------------------------------------

    @Test
    fun `page number comes from the request`() {
        assertEquals(
            "2: <i>3</i><i>4</i>",
            render("""@paginate(items as p by 2, pageParamName = "r") { {{ p.currentPage }}: @for(i in p.items) {<i>{{ i }}</i>} }""", query("r" to "2"))
        )
    }

    @Test
    fun `missing, invalid and too low page numbers show the first page`() {
        val view = """@paginate(items as p by 2, pageParamName = "r") { {{ p.currentPage }} }"""

        listOf(query(), query("r" to "abc"), query("r" to "0"), query("r" to "-5")).forEach {
            assertEquals("1", render(view, it))
            assertEquals("1", render(view, it, strict = true))
        }
    }

    @Test
    fun `page after the last one has no items and links back to the page before the last`() {
        assertEquals(
            "[] 5|?r=4|",
            render(
                """@paginate(items as p by 2, pageParamName = "r") {[@for(i in p.items) {x}] {{ p.currentPage }}|{{ p.previousUrl }}|{{ p.nextUrl }} }""",
                query("r" to "99")
            )
        )
    }

    @Test
    fun `pagination source gets the page of the request and the result gets addresses`() {
        val source = object : PaginationSource<String> {
            override fun fetchPage(page: Int, pageSize: Int) =
                PaginationContext.of(listOf("page $page"), page, pageSize, totalItems = 9)
        }

        assertEquals(
            "<i>page 2</i>?r=1|?r=3",
            render(
                """@paginate(items as p by 2, pageParamName = "r") {@for(i in p.items) {<i>{{ i }}</i>}{{ p.previousUrl }}|{{ p.nextUrl }}}""",
                query("r" to "2"),
                mapOf("items" to source)
            )
        )
    }

    // --- previousUrl and nextUrl -----------------------------------------------------------------

    @Test
    fun `first page has no previous address and the last one has no next address`() {
        val view = """@paginate(items as p by 5, pageParamName = "r") {[{{ p.previousUrl }}|{{ p.nextUrl }}]}"""

        assertEquals("[|?r=2]", render(view, query(), strict = true))
        assertEquals("[?r=1|]", render(view, query("r" to "2"), strict = true))
    }

    @Test
    fun `address works in a link`() {
        assertEquals(
            """<a href="?q=a%26b%22&amp;r=2">Next</a>""",
            render("""@paginate(items as p by 5, pageParamName = "r") {<a href="{{ p.nextUrl }}">Next</a>}""", query("q" to "a&b\""))
        )
    }

    @Test
    fun `two paginations keep the page of each other`() {
        assertEquals(
            "products 3 ?reviews=2&amp;products=4;reviews 2 ?products=3&amp;reviews=3;",
            render(
                """@paginate(items as p by 1, pageParamName = "products") {products {{ p.currentPage }} {{ p.nextUrl }};}""" +
                    """@paginate(items as p by 1, pageParamName = "reviews") {reviews {{ p.currentPage }} {{ p.nextUrl }};}""",
                query("products" to "3", "reviews" to "2")
            )
        )
    }

    @Test
    fun `application can give addresses of its own shape`() {
        val request = object : PaginationRequest {
            override fun page(name: String): Int = 2
            override fun url(name: String, page: Int): String = "/shop/$name/page/$page"
        }

        assertEquals(
            """<a href="/shop/products/page/1">1</a><a href="/shop/products/page/3">3</a>""",
            render(
                """@paginate(items as p by 1, pageParamName = "products") {<a href="{{ p.previousUrl }}">1</a><a href="{{ p.nextUrl }}">3</a>}""",
                request
            )
        )
    }

    // --- links -----------------------------------------------------------------------------------

    @Test
    fun `links hold every page of a short list`() {
        assertEquals("[1]", links(current = 1, pages = 1))
        assertEquals("1 [2] 3", links(current = 2, pages = 3))
        assertEquals("1 2 3 [4] 5 6 7", links(current = 4, pages = 7))
    }

    @Test
    fun `links hold the first and the last page and two pages around the current one`() {
        assertEquals("[1] 2 3 … 20", links(current = 1, pages = 20))
        assertEquals("1 … 8 9 [10] 11 12 … 20", links(current = 10, pages = 20))
        assertEquals("1 … 18 19 [20]", links(current = 20, pages = 20))
    }

    @Test
    fun `gap never stands for a single page`() {
        assertEquals("1 2 3 4 [5] 6 7 … 20", links(current = 5, pages = 20))
        assertEquals("1 … 4 5 [6] 7 8 … 20", links(current = 6, pages = 20))
        assertEquals("1 … 14 15 [16] 17 18 19 20", links(current = 16, pages = 20))
    }

    @Test
    fun `every link has an address and a gap has none`() {
        assertEquals(
            "1=?q=x&amp;r=1; 2=?q=x&amp;r=2; 3=?q=x&amp;r=3; =; 9=?q=x&amp;r=9;",
            render(
                """@paginate(items as p by 1, pageParamName = "r") { @for(link in p.links) { {{ link.number }}={{ link.url }}; } }""",
                query("q" to "x"),
                strict = true
            )
        )
    }

    // --- without a parameter ---------------------------------------------------------------------

    @Test
    fun `pagination with a page number has no addresses`() {
        val view = "@paginate(items as p by 2, page = 2) { {{ p.previousPage }}[{{ p.previousUrl }}{{ p.nextUrl }}@for(l in p.links) {x}] }"

        assertEquals("1[]", render(view, request = null, strict = true))
        assertEquals("1[]", render(view, query("r" to "3"), strict = true))
    }

    // --- pageParamName ---------------------------------------------------------------------------

    @Test
    fun `parameter can come from data, so a section used twice has two paginations`() {
        assertEquals(
            "a2 b1",
            render(
                "@sections()",
                query("first" to "2"),
                assets = mapOf(
                    "templates/home.json" to """{
                        "layout": "main",
                        "sections": {
                            "a": { "name": "list", "properties": { "key": "first", "label": "a" } },
                            "b": { "name": "list", "properties": { "key": "second", "label": "b" } }
                        }
                    }""",
                    "sections/list.html" to
                        "@paginate(items as p by 2, pageParamName = section.properties.key) { {{ section.properties.label }}{{ p.currentPage }} }",
                )
            )
        )
    }

    @Test
    fun `parameter that is not a text fails at its value`() {
        listOf(null, "", " ", 5).forEach {
            val exception = renderError("@paginate(items as p by 2, pageParamName = key) {x}", query(), mapOf("key" to it))

            assertTrue(exception.message.orEmpty().contains("'pageParamName' must be a non-empty text"), "Unexpected message: ${exception.message}")
            assertEquals(1 to 44, exception.sourceLocation.line to exception.sourceLocation.column)
        }
    }

    @Test
    fun `parameter without a request of the render fails at the directive`() {
        val exception = renderError("""@paginate(items as p by 2, pageParamName = "reviews") {x}""", request = null)

        assertTrue(
            exception.message.orEmpty().contains("'pageParamName' needs a PaginationRequest"),
            "Unexpected message: ${exception.message}"
        )
        assertEquals(1 to 2, exception.sourceLocation.line to exception.sourceLocation.column)
    }

    @Test
    fun `unknown filter in the parameter fails when the view is loaded`() {
        val exception = renderError("""@if(false) {@paginate(items as p by 2, pageParamName = ("a" | nope)) {x}}""", query())

        assertTrue(exception.message.orEmpty().contains("nope"), "Unexpected message: ${exception.message}")
    }
}
