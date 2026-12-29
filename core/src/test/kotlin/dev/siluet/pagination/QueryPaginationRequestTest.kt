package dev.siluet.pagination

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * [QueryPaginationRequest] keeps every pagination in the query parameter of its name: it reads the page from it, and
 * its links change only that parameter. Values come from the visitor, so they are encoded, and anything that is not a
 * page number is the same as no page.
 */
class QueryPaginationRequestTest {

    private fun request(vararg parameters: Pair<String, List<String>>) = QueryPaginationRequest(linkedMapOf(*parameters))

    @Test
    fun `page is read from the parameter of the pagination`() {
        val request = request("products" to listOf("3"), "reviews" to listOf("2"))

        assertEquals(3, request.page("products"))
        assertEquals(2, request.page("reviews"))
    }

    @Test
    fun `parameter that is missing or not a number gives no page`() {
        assertNull(request().page("reviews"))

        listOf(emptyList(), listOf(""), listOf("abc"), listOf("2.5"), listOf(" 2"), listOf("99999999999")).forEach {
            assertNull(request("reviews" to it).page("reviews"), "Values: $it")
        }
    }

    @Test
    fun `first value of a repeated parameter is used`() {
        assertEquals(4, request("reviews" to listOf("4", "7")).page("reviews"))
    }

    @Test
    fun `link keeps the other parameters`() {
        val request = request("products" to listOf("3"), "color" to listOf("red", "blue"))

        assertEquals("?products=3&color=red&color=blue&reviews=2", request.url("reviews", 2))
    }

    @Test
    fun `link replaces every value of its own parameter`() {
        val request = request("reviews" to listOf("1", "9"), "sort" to listOf("price"))

        assertEquals("?sort=price&reviews=2", request.url("reviews", 2))
    }

    @Test
    fun `link without other parameters`() {
        assertEquals("?reviews=2", request().url("reviews", 2))
    }

    @Test
    fun `names and values are encoded`() {
        val request = request("q" to listOf("a&b=c #1"), "x&y" to listOf("żółw"))

        assertEquals("?q=a%26b%3Dc%20%231&x%26y=%C5%BC%C3%B3%C5%82w&my%20list=2", request.url("my list", 2))
    }

    @Test
    fun `empty value of another parameter is kept`() {
        assertEquals("?q=&reviews=2", request("q" to listOf("")).url("reviews", 2))
    }
}
