package dev.siluet.pagination

import dev.siluet.security.annotation.SiluetModel

/**
 * One item of a list of page numbers such as `1 … 4 5 6 7 8 … 20`: a link to a page, or a gap where pages are left out.
 *
 * `@paginate` with `pageParamName` gives them to its block as [PaginationContext.links]:
 * ```html
 * @for(link in page.links) {
 *     @if(link.gap) {
 *         <span>…</span>
 *     } @else {
 *         <a href="{{ link.url }}">{{ link.number }}</a>
 *     }
 * }
 * ```
 *
 * @property number The 1-based page number, or `null` for a gap.
 * @property url The address of the page, or `null` for a gap.
 * @property current `true` if this is the page being shown; otherwise `false`.
 */
@SiluetModel
data class PaginationLink(
    val number: Int?,
    val url: String?,
    val current: Boolean,
) {
    /** `true` if pages are left out here; [number] and [url] are `null` then. A gap stands for at least two pages. */
    val gap: Boolean
        get() = number == null

    internal companion object {
        private const val PAGES_AROUND_CURRENT = 2

        fun of(currentPage: Int, totalPages: Int, url: (page: Int) -> String): List<PaginationLink> {
            val around = (currentPage - PAGES_AROUND_CURRENT)..(currentPage + PAGES_AROUND_CURRENT)
            val pages = (listOf(1, totalPages) + around)
                .filter { it in 1..totalPages }
                .distinct()
                .sorted()

            return buildList {
                var previous = 0
                for(page in pages) {
                    when(page - previous) {
                        1 -> {}
                        2 -> add(PaginationLink(page - 1, url(page - 1), current = false))
                        else -> add(PaginationLink(number = null, url = null, current = false))
                    }
                    add(PaginationLink(page, url(page), current = page == currentPage))
                    previous = page
                }
            }
        }
    }
}