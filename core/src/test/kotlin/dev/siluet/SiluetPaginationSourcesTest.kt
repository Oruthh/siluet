package dev.siluet

import dev.siluet.exception.SiluetViewException
import dev.siluet.pagination.PaginationContext
import dev.siluet.pagination.PaginationSource
import dev.siluet.support.InMemorySiluetAssetLoader
import org.junit.jupiter.api.Test
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * `@paginate` needs the number of all items for its page links. Everything with a known size works like a list; a value
 * whose items can't be counted without reading all of them, or that has no items at all, fails instead of showing a
 * wrong or an empty page.
 */
class SiluetPaginationSourcesTest {

    private fun paginate(items: Any?, page: Any? = 2): String =
        Siluet { defaultLocale = Locale.ENGLISH }.theme {
            assetLoader = InMemorySiluetAssetLoader(
                mapOf(
                    "templates/home.json" to """{ "layout": "main" }""",
                    "layouts/main.html" to "@paginate(items as p by 2, page = page) {" +
                        " @for(i in p.items) { [{{ i }}] } {{ p.currentPage }}/{{ p.totalPages }} of {{ p.totalItems }} }",
                )
            )
        }.render("home", mapOf("items" to items, "page" to page)).replace(Regex("\\s+"), " ").replace("] [", "][").trim()

    @Test
    fun `lists, other collections and arrays give the same page`() {
        listOf(listOf(1, 2, 3, 4, 5), linkedSetOf(1, 2, 3, 4, 5), ArrayDeque(listOf(1, 2, 3, 4, 5)), arrayOf(1, 2, 3, 4, 5)).forEach {
            assertEquals("[3][4] 2/3 of 5", paginate(it), "Items: ${it.javaClass.name}")
        }
    }

    @Test
    fun `null gives an empty page`() {
        assertEquals("1/1 of 0", paginate(null))
    }

    @Test
    fun `pagination source loads the page itself`() {
        val source = object : PaginationSource<String> {
            override fun fetchPage(page: Int, pageSize: Int) =
                PaginationContext.of(listOf("page $page"), page, pageSize, totalItems = 9)
        }

        assertEquals("[page 2] 2/5 of 9", paginate(source))
    }

    @Test
    fun `values that can't be counted fail the render`() {
        val iterable = Iterable { listOf(1, 2, 3).iterator() }

        listOf(sequenceOf(1, 2, 3), generateSequence(1) { it + 1 }, iterable, 5, "text").forEach {
            assertFailsWith<SiluetViewException>("Items: ${it.javaClass.name}") { paginate(it) }
        }
    }

    @Test
    fun `page number that is not a number fails the render`() {
        listOf("2", null, true).forEach {
            val exception = assertFailsWith<SiluetViewException>("Page: $it") { paginate(listOf(1, 2, 3), page = it) }
            assertTrue(exception.message.orEmpty().contains("Page must be an integer"), "Unexpected message: ${exception.message}")
        }
    }
}
