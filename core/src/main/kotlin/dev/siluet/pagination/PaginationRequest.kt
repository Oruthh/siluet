package dev.siluet.pagination

/**
 * Tells `@paginate` which page the visitor asked for and what the addresses of other pages are.
 *
 * Views name a pagination with `pageParamName`, e.g. `@paginate(reviews as page by 10, pageParamName = "reviews")`, and
 * the application passes the request to the render:
 * ```kotlin
 * val html = theme.render("product", model) {
 *     pagination = QueryPaginationRequest(queryParameters)
 * }
 * ```
 *
 * [QueryPaginationRequest] keeps page numbers in query parameters. Implement this interface for addresses of another
 * shape:
 * ```kotlin
 * // /bikes/page/2
 * class PathPaginationRequest(private val path: String, private val page: Int?) : PaginationRequest {
 *     override fun page(name: String): Int? = page
 *
 *     override fun url(name: String, page: Int): String = "$path/page/$page"
 * }
 * ```
 *
 * @see dev.siluet.render.RenderContext.Builder.pagination
 */
interface PaginationRequest {
    /**
     * Returns the 1-based page the visitor asked for.
     *
     * The number comes from the visitor, so don't throw when it is wrong: `null` and numbers below 1 show the first
     * page.
     *
     * @param name The value of `pageParamName` in the view.
     * @return The page number, or `null` when there is none or it is not a number.
     */
    fun page(name: String): Int?

    /**
     * Returns the address of a page, used for [PaginationContext.previousUrl], [PaginationContext.nextUrl] and
     * [PaginationContext.links].
     *
     * Return it encoded as a URL, but not escaped for HTML: views escape it when they print it.
     *
     * @param name The value of `pageParamName` in the view.
     * @param page The 1-based page number to link to.
     */
    fun url(name: String, page: Int): String
}