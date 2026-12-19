package dev.siluet.filter

import dev.siluet.filter.date.DateFilter
import dev.siluet.filter.json.JsonFilter
import dev.siluet.filter.number.NumberFilter
import dev.siluet.filter.number.PercentFilter
import dev.siluet.filter.string.CapitalizeFilter
import dev.siluet.filter.string.DefaultFilter
import dev.siluet.filter.string.LowerCaseFilter
import dev.siluet.filter.string.RawHTMLFilter
import dev.siluet.filter.string.TranslationFilter
import dev.siluet.filter.string.TruncateFilter
import dev.siluet.filter.string.UpperCaseFilter
import dev.siluet.filter.url.UrlComponentFilter
import dev.siluet.filter.url.UrlFilter

internal enum class BuiltInFilter(val filterName: String, private val create: () -> SiluetFilter<*>) {
    RAW_HTML("rawHTML", { RawHTMLFilter() }),
    DEFAULT("default", { DefaultFilter() }),
    LOWERCASE("lowercase", { LowerCaseFilter() }),
    UPPERCASE("uppercase", { UpperCaseFilter() }),
    CAPITALIZE("capitalize", { CapitalizeFilter() }),
    TRUNCATE("truncate", { TruncateFilter() }),
    TRANSLATE("t", { TranslationFilter() }),
    DATE("date", { DateFilter() }),
    NUMBER("number", { NumberFilter() }),
    PERCENT("percent", { PercentFilter() }),
    JSON("json", { JsonFilter() }),
    URL("url", { UrlFilter() }),
    URL_COMPONENT("urlComponent", { UrlComponentFilter() });

    companion object {
        /** Owner of built-in filters in their signatures. */
        const val OWNER = "Siluet"

        val names: Set<String> = entries.map { it.filterName }.toSet()

        fun createAll(): Map<String, DeclaredFilter> =
            entries.associate { it.filterName to DeclaredFilter(it.filterName, it.create(), OWNER) }
    }
}
