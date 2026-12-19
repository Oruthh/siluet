package dev.siluet.locale

internal sealed interface TranslationMessagePart {
    class Text(val text: String) : TranslationMessagePart
    class Placeholder(val name: String) : TranslationMessagePart
    class Tag(
        val tagName: String,
        val parameter: String?,
        val parts: List<TranslationMessagePart>
    ) : TranslationMessagePart
}
