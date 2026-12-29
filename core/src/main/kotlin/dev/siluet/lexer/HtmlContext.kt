package dev.siluet.lexer

import dev.siluet.html.AttributeRules

internal sealed interface HtmlContext {
    val directives: Boolean
    val prints: Boolean
    val embedded: EmbeddedPosition get() = EmbeddedPosition.NONE

    val isScript: Boolean
        get() = when (this) {
            is RawText -> tagName.asciiLowercase() == "script"
            is ForeignText -> tagName.asciiLowercase() == "script"
            is AttributeValue -> AttributeRules.isEventHandler(attributeName)
            else -> false
        }

    val isCss: Boolean
        get() = when (this) {
            is RawText -> tagName.asciiLowercase() == "style"
            is ForeignText -> tagName.asciiLowercase() == "style"
            is AttributeValue -> attributeName.asciiLowercase() == "style"
            else -> false
        }

    val isUrl: Boolean
        get() = when (this) {
            is AttributeValue -> attributeName.asciiLowercase() !in URL_LIST_ATTRIBUTES && AttributeRules.isUrl(attributeName)
            else -> false
        }

    val isUrlList: Boolean
        get() = when (this) {
            is AttributeValue -> attributeName.asciiLowercase() in URL_LIST_ATTRIBUTES
            else -> false
        }

    data object Content : HtmlContext {
        override val directives: Boolean = true
        override val prints: Boolean = true
    }

    data object Comment : HtmlContext {
        override val directives: Boolean = true
        override val prints: Boolean = true
    }

    data class Tag(
        val tagName: String,
        val isEndTag: Boolean
    ) : HtmlContext {
        override val directives: Boolean = true
        override val prints: Boolean = true
    }

    data class AttributeValue(
        val tagName: String,
        val attributeName: String,
        val quote: Char?,
        override val embedded: EmbeddedPosition = EmbeddedPosition.NONE,
        val urlScheme: String? = null
    ) : HtmlContext {
        override val directives: Boolean = false
        override val prints: Boolean = true

        override val isScript: Boolean = AttributeRules.isEventHandler(attributeName)
        override val isCss: Boolean = attributeName.asciiLowercase() == "style"
    }

    data class RawText(
        val tagName: String,
        override val embedded: EmbeddedPosition = EmbeddedPosition.NONE,
    ) : HtmlContext {
        override val directives: Boolean = false
        override val prints: Boolean = true
    }

    data class ForeignText(
        val tagName: String,
        override val embedded: EmbeddedPosition = EmbeddedPosition.NONE,
    ) : HtmlContext {
        override val directives: Boolean = tagName.asciiLowercase() != "style" && tagName.asciiLowercase() != "script"
        override val prints: Boolean = true
    }

    data class TextOnly(
        val tagName: String,
    ) : HtmlContext {
        override val directives: Boolean = true
        override val prints: Boolean = true
    }

    companion object {
        private val URL_LIST_ATTRIBUTES = setOf("srcset", "imagesrcset", "ping")
    }
}
