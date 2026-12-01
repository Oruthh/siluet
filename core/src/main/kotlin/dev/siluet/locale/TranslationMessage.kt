package dev.siluet.locale

internal sealed interface TranslationMessage {
    class Pattern(val parts: List<TranslationMessagePart>): TranslationMessage
}