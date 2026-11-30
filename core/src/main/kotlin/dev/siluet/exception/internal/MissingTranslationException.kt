package dev.siluet.exception.internal

import java.util.Locale

internal class MissingTranslationException(
    val key: String,
    val locale: Locale,
    val searched: List<Locale>,
    val origin: String? = null
) : RuntimeException("Missing translation '$key' for locale '${locale.toLanguageTag()}' (searched: ${createSearchedMessage(searched)})" + (origin?.let { " $it" } ?: "")) {
    private companion object {
        fun createSearchedMessage(searched: List<Locale>): String {
            return searched.joinToString(", ") {
                it.toLanguageTag()
            }
        }
    }
}