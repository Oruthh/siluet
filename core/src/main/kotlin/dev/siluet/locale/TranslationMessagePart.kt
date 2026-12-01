package dev.siluet.locale

internal sealed interface TranslationMessagePart {
    class Text(val text: String) : TranslationMessagePart
    class Placeholder(val name: String) : TranslationMessagePart
}