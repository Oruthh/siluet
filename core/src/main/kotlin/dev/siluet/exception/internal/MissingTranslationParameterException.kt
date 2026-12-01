package dev.siluet.exception.internal

import java.util.Locale

internal class MissingTranslationParameterException(
    val key: String,
    val parameter: String,
    val locale: Locale,
    val origin: String? = null,
) : RuntimeException(
    "Missing parameter '$parameter' for translation '$key' in locale '${locale.toLanguageTag()}'" +
            (origin?.let { " $it" } ?: "")
)