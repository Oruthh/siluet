package dev.siluet.locale

import dev.siluet.locale.plural.PluralCategory
import java.math.BigInteger

internal sealed interface TranslationMessage {
    class Pattern(val parts: List<TranslationMessagePart>): TranslationMessage

    class Plural(
        val parameter: String,
        val exact: Map<BigInteger, TranslationMessage>,
        val categories: Map<PluralCategory, TranslationMessage>,
        val other: TranslationMessage,
    ) : TranslationMessage

    class Select(
        val parameter: String,
        val branches: Map<String, TranslationMessage>,
        val other: TranslationMessage
    ) : TranslationMessage
}