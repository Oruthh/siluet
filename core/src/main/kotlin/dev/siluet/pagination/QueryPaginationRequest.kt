package dev.siluet.pagination

import dev.siluet.html.UrlEncoder

/**
 * A [PaginationRequest] that keeps the page of every pagination in the query parameter of its name, e.g. `?reviews=2`.
 *
 * Addresses contain only the query, so they lead to the page the visitor is on. They keep the other parameters, and
 * with them the pages of other paginations: for `?sort=price&reviews=2` the next page of `reviews` is
 * `?sort=price&reviews=3`.
 *
 * The Ktor plugin sets it for every call. Elsewhere pass the parameters of the request yourself:
 * ```kotlin
 * val html = theme.render("product", model) {
 *     pagination = QueryPaginationRequest(mapOf("reviews" to listOf("2"), "sort" to listOf("price")))
 * }
 * ```
 *
 * @param parameters The query parameters of the request, decoded, with all values of each of them.
 */
class QueryPaginationRequest(
    private val parameters: Map<String, List<String>>
) : PaginationRequest {
    override fun page(name: String): Int? {
        return parameters[name]?.firstOrNull()?.toIntOrNull()
    }

    override fun url(name: String, page: Int): String {
        val others = parameters.filterKeys { it != name }
            .flatMap { (key, values) -> values.map { key to it } }

        return (others + (name to page.toString())).joinToString("&", prefix = "?") { (key, value) ->
            "${UrlEncoder.component(key)}=${UrlEncoder.component(value)}"
        }
    }
}