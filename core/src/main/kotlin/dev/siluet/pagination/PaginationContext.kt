package dev.siluet.pagination

import dev.siluet.security.annotation.SiluetModel

/**
 * Encapsulates a paginated collection of [items] alongside navigation metadata.
 *
 * The `@paginate` directive gives it to its block, and a [PaginationSource] returns it. It can also be passed in the
 * model like any other template model.
 *
 * ### Template Usage Example:
 * ```html
 * @paginate(products as page by 20, pageParamName = "products") {
 *     @for(product in page.items) {
 *         @component("productCard", item = product)
 *     }
 *
 *     @if(page.previousUrl) {
 *         <a href="{{ page.previousUrl }}">Previous</a>
 *     }
 *     <span>Page {{ page.currentPage }} of {{ page.totalPages }}</span>
 *     @if(page.nextUrl) {
 *         <a href="{{ page.nextUrl }}">Next</a>
 *     }
 * }
 * ```
 *
 * @param T The type of elements contained within this page slice.
 * @property items The subset of items belonging to the current page.
 * @property currentPage The 1-based index of the currently active page.
 * @property pageSize The maximum number of items allocated per page.
 * @property totalItems The total count of items across all pages.
 * @property totalPages The total number of pages calculated from [totalItems] and [pageSize]. Always at least 1.
 * @property hasPrevious `true` if an earlier page exists before [currentPage]; otherwise `false`.
 * @property hasNext `true` if another page exists after [currentPage]; otherwise `false`.
 * @property previousPage The 1-based index of the preceding page, or `null` if [currentPage] is the first page.
 * @property nextPage The 1-based index of the subsequent page, or `null` if [currentPage] is the last page.
 * @property previousUrl The address of the preceding page, or `null` if there is none. `@paginate` with `pageParamName`
 * sets it, [nextUrl] and [links] from the [PaginationRequest] of the render; a [PaginationSource] leaves them out.
 * @property nextUrl The address of the subsequent page, or `null` if there is none.
 * @property links Links to the first page, the last page and the pages around [currentPage], with gaps between them.
 */
@SiluetModel
data class PaginationContext<T>(
    val items: List<T>,
    val currentPage: Int,
    val pageSize: Int,
    val totalItems: Int,
    val totalPages: Int,
    val hasPrevious: Boolean,
    val hasNext: Boolean,
    val previousPage: Int?,
    val nextPage: Int?,
    val previousUrl: String? = null,
    val nextUrl: String? = null,
    val links: List<PaginationLink> = emptyList()
) {
    internal fun withUrls(url: (page: Int) -> String): PaginationContext<T> {
        return copy(
            previousUrl = previousPage?.let(url),
            nextUrl = nextPage?.let(url),
            links = PaginationLink.of(currentPage, totalPages, url)
        )
    }

    companion object {
        /**
         * Computes page boundaries and constructs a validated [PaginationContext].
         *
         * Automatically ensures:
         * - [pageSize] is at least `1`.
         * - Total pages calculation yields at least `1` page even when [totalItems] is `0`.
         * - [currentPage] is coerced within the valid range `[1, totalPages]`.
         *
         * ### Example:
         * ```kotlin
         * val page = PaginationContext.of(
         *     items = pagedProducts,
         *     currentPage = 2,
         *     pageSize = 20,
         *     totalItems = 150
         * )
         * ```
         *
         * @param T The item element type.
         * @param items The items for the current page slice.
         * @param currentPage Requested 1-based page number. Coerced into bounds if out of range.
         * @param pageSize Number of items per page. Coerced to at least 1.
         * @param totalItems Total number of items across all pages. Defaults to `items.size`, which is right only when
         * [items] holds everything: pass it whenever there are other pages, otherwise there are no links to them.
         * @return A fully populated and bounds-checked [PaginationContext].
         */
        fun <T> of(
            items: List<T>,
            currentPage: Int,
            pageSize: Int,
            totalItems: Int = items.size,
        ): PaginationContext<T> {
            val validPageSize = pageSize.coerceAtLeast(1)
            val pagesCount = if (totalItems == 0) 1 else (totalItems + validPageSize - 1) / validPageSize
            val activePage = currentPage.coerceIn(1, pagesCount)

            val hasPrevious = activePage > 1
            val hasNext = activePage < pagesCount

            val previousPage = if (hasPrevious) activePage - 1 else null
            val nextPage = if (hasNext) activePage + 1 else null

            return PaginationContext(
                items = items,
                currentPage = activePage,
                pageSize = validPageSize,
                totalItems = totalItems,
                totalPages = pagesCount,
                hasPrevious = hasPrevious,
                hasNext = hasNext,
                previousPage = previousPage,
                nextPage = nextPage,
            )
        }
    }
}
